package com.example.data.remote

import android.util.Log
import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Spoiler-Safe 3-Bullet Episode Recap engine backed by Firebase AI Logic (Gemini).
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic transient failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) and strict structured JSON Schema output.
 */
class EpisodeRecapEngine {

    companion object {
        private const val TAG = "EpisodeRecapEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val recapSchema = Schema.obj(
        properties = mapOf(
            "bullets" to Schema.array(
                items = Schema.string(description = "One concise spoiler-safe recap bullet point"),
                description = "Exactly 3 concise recap bullet points strictly up to the user's logged episode"
            ),
            "spoilerGuardLabel" to Schema.string(
                description = "Short confirmation label such as 'Spoiler-safe through S02E08'"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are CinePulse's strict spoiler-safe episode recap assistant. " +
                "Generate EXACTLY 3 concise, informative bullet points recapping the story ONLY up to " +
                "and including the user's specified season and episode. " +
                "NEVER reveal, hint at, or foreshadow any plot twist, character fate, or event from any later episode or season. " +
                "If the user is at episode 0 (has not started yet), summarize the spoiler-free premise and core setup in 3 short bullets."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recapSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary recap model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary recap model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateSpoilerSafeRecap(
        media: MediaItemEntity,
        season: Int,
        episode: Int
    ): EpisodeRecapResult {
        val progressDescription = when {
            media.mediaType == MediaType.MOVIE && episode <= 0 -> "before watching the movie (premise only)"
            media.mediaType == MediaType.MOVIE -> "having completed the movie"
            episode <= 0 -> "before starting Season $season Episode 1 (spoiler-free premise only)"
            else -> "strictly up to Season $season, Episode $episode (DO NOT include anything from Episode ${episode + 1} onward)"
        }

        val prompt = buildString {
            appendLine("Title: ${media.title}")
            appendLine("Media Type: ${media.mediaType.label}")
            appendLine("Release Info: ${media.yearsText} · ${media.subtitleInfo}")
            if (media.synopsis.isNotBlank()) {
                appendLine("Known Synopsis: ${media.synopsis.take(500)}")
            }
            appendLine("User Logged Progress: $progressDescription")
            appendLine("Return 3 concise spoiler-safe recap bullets and a short spoilerGuardLabel.")
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Recap model returned an empty response.")
        }

        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("bullets")
        val bullets = mutableListOf<String>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val b = arr.optString(i).trim()
                if (b.isNotBlank()) bullets.add(b.take(360))
            }
        }
        if (bullets.isEmpty()) {
            throw IllegalStateException("Recap response did not include bullet points.")
        }

        val defaultGuard = if (episode > 0) {
            "Spoiler-safe through S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
        } else {
            "Spoiler-free premise"
        }
        val guardLabel = obj.optString("spoilerGuardLabel").trim().ifBlank { defaultGuard }.take(80)

        return EpisodeRecapResult(
            mediaId = media.id,
            season = season,
            episode = episode,
            bullets = bullets.take(3),
            fromCache = false,
            spoilerGuardLabel = guardLabel
        )
    }
}
