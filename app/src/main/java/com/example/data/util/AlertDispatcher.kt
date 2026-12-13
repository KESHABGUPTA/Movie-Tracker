package com.example.data.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

/**
 * Dispatches local Android alerts when the user has granted POST_NOTIFICATIONS
 * and enabled the corresponding alert category in their synced profile preferences.
 */
class AlertDispatcher(
    private val context: Context
) {
    companion object {
        private const val TAG = "AlertDispatcher"
        private const val CHANNEL_ID = "cinepulse_radar_alerts"
        private const val CHANNEL_NAME = "Sequel Radar & OTT Drops"
    }

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts for new sequels, release-date shifts, and theatrical-to-OTT drops."
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun dispatchLocalAlert(
        notificationId: Int,
        title: String,
        body: String,
        enabledInPrefs: Boolean
    ) {
        if (!enabledInPrefs || !hasNotificationPermission()) return
        try {
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title.take(120))
                .setContentText(body.take(300))
                .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(500)))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)

            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission missing at dispatch time: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to dispatch local notification: ${e.message}")
        }
    }
}
