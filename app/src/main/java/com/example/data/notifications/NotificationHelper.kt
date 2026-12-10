package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {

  fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val videoChannel =
        NotificationChannel(
            CHANNEL_NEW_VIDEOS,
            context.getString(R.string.notifications_channel_videos_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply {
            description = context.getString(R.string.notifications_channel_videos_desc)
          }
      val downloadChannel =
        NotificationChannel(
            CHANNEL_DOWNLOADS,
            context.getString(R.string.notifications_channel_downloads_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = context.getString(R.string.notifications_channel_downloads_desc)
          }
      manager.createNotificationChannel(videoChannel)
      manager.createNotificationChannel(downloadChannel)
    }
  }

  fun hasNotificationPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }

  fun showNewVideoNotification(channelName: String, videoTitle: String, videoId: String) {
    if (!hasNotificationPermission()) return
    ensureChannels()

    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra("videoId", videoId)
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        videoId.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_NEW_VIDEOS)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("$channelName uploaded a new video")
        .setContentText(videoTitle)
        .setStyle(NotificationCompat.BigTextStyle().bigText(videoTitle))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    NotificationManagerCompat.from(context).notify(videoId.hashCode(), notification)
  }

  fun showDownloadCompleted(title: String, savedLocation: String) {
    if (!hasNotificationPermission()) return
    ensureChannels()
    val notification =
      NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("Saved to File Manager")
        .setContentText("$title • $savedLocation")
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setAutoCancel(true)
        .build()
    NotificationManagerCompat.from(context).notify(title.hashCode(), notification)
  }

  companion object {
    const val CHANNEL_NEW_VIDEOS = "velotube_new_videos"
    const val CHANNEL_DOWNLOADS = "velotube_downloads"
  }
}
