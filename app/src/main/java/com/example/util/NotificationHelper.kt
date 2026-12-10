package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object NotificationHelper {
    const val CHANNEL_TRANSFERS = "black_hole_transfers"
    const val CHANNEL_BACKUP = "black_hole_backup"
    const val CHANNEL_MEDIA = "black_hole_media"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val transfers = NotificationChannel(
                CHANNEL_TRANSFERS,
                context.getString(R.string.notif_channel_transfers),
                NotificationManager.IMPORTANCE_LOW
            )
            val backup = NotificationChannel(
                CHANNEL_BACKUP,
                context.getString(R.string.notif_channel_backup),
                NotificationManager.IMPORTANCE_LOW
            )
            val media = NotificationChannel(
                CHANNEL_MEDIA,
                context.getString(R.string.notif_channel_media),
                NotificationManager.IMPORTANCE_LOW
            )
            mgr.createNotificationChannels(listOf(transfers, backup, media))
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postTransferNotification(
        context: Context,
        id: Int,
        title: String,
        body: String,
        progress: Int? = null,
        channelId: String = CHANNEL_TRANSFERS
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_brand_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setOnlyAlertOnce(true)
            .setAutoCancel(progress == null)

        if (progress != null) {
            builder.setProgress(100, progress.coerceIn(0, 100), false)
        }
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }
}
