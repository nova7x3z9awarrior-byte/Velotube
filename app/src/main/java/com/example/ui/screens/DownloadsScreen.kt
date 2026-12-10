package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.data.download.DownloadStatus
import com.example.data.local.DownloadedMediaEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.VideoQuality
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.YouTubeRed

@Composable
fun DownloadsScreen(
  authState: AuthState,
  downloads: List<DownloadedMediaEntity>,
  watchHistory: List<WatchHistoryEntity>,
  preferences: UserPreferences,
  onOpenAccountSheet: () -> Unit,
  onPlayDownloaded: (DownloadedMediaEntity) -> Unit,
  onPlayHistoryVideo: (VideoItem) -> Unit,
  onCancelDownload: (String) -> Unit,
  onDeleteDownload: (String) -> Unit,
  onStartDirectUrlDownload: (title: String, url: String, quality: VideoQuality, asFlac: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var showDirectDownloadDialog by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(bottom = 96.dp),
    modifier = modifier.fillMaxSize().testTag("downloads_library_list"),
  ) {
    // Account summary card
    item(key = "account_card") {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clickable(onClick = onOpenAccountSheet),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          when (authState) {
            is AuthState.AuthorizationSuccessful -> {
              if (authState.account.avatarUrl.isNotBlank()) {
                AsyncImage(
                  model = authState.account.avatarUrl,
                  contentDescription = authState.account.title,
                  modifier = Modifier.size(48.dp).clip(CircleShape),
                  contentScale = ContentScale.Crop,
                )
              } else {
                Box(
                  modifier = Modifier.size(48.dp).clip(CircleShape).background(YouTubeRed),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    authState.account.title.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = authState.account.title,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "${authState.account.handle} • Signed In",
                  style = MaterialTheme.typography.bodySmall,
                  color = EmeraldSuccess,
                )
              }
              OutlinedButton(onClick = onOpenAccountSheet) { Text("Account") }
            }
            else -> {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "YouTube Account",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "Sign in via Device Code to sync subscriptions & comments",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Button(
                onClick = onOpenAccountSheet,
                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
              ) {
                Text("Sign In", color = Color.White)
              }
            }
          }
        }
      }
    }

    // Watch History horizontal strip
    if (watchHistory.isNotEmpty()) {
      item(key = "history_header") {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.History,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "History",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      item(key = "history_row") {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(items = watchHistory, key = { it.videoId }) { h ->
            Column(
              modifier =
                Modifier.width(156.dp).clickable {
                  onPlayHistoryVideo(
                    VideoItem(
                      id = h.videoId,
                      title = h.title,
                      channelId = "",
                      channelTitle = h.channelName,
                      channelAvatarUrl = "",
                      thumbnailUrl = h.thumbnailUrl,
                      durationText = h.durationText,
                      durationSeconds = 0,
                      viewCountText = "",
                      publishedAtText = "",
                      description = "",
                      likeCountText = "",
                      commentCountText = "",
                    )
                  )
                }
            ) {
              AsyncImage(
                model = h.thumbnailUrl,
                contentDescription = h.title,
                modifier =
                  Modifier.fillMaxWidth()
                    .height(88.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = h.title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = h.channelName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    // Downloads & File Manager section
    item(key = "downloads_header") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Downloads • File Manager",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Saved to Downloads/VeloTube • Default: ${preferences.defaultVideoQuality.badge} / FLAC",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = { showDirectDownloadDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.testTag("add_direct_download_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("URL", color = MaterialTheme.colorScheme.onSurface)
        }
      }
    }

    if (downloads.isEmpty()) {
      item(key = "downloads_empty") {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = Icons.Filled.FolderOpen,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "No offline files yet",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                "Downloaded videos (360p–4K MP4) and FLAC Lossless audio are saved to your device File Manager (Downloads/VeloTube) and playable right here.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      items(items = downloads, key = { it.id }) { item ->
        DownloadMediaRow(
          item = item,
          onPlay = { onPlayDownloaded(item) },
          onOpenInFileManager = {
            if (item.mediaUri.isNotBlank()) {
              runCatching {
                val intent =
                  Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(
                      Uri.parse(item.mediaUri),
                      if (item.isAudioOnly) "audio/flac" else "video/mp4",
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                  }
                context.startActivity(Intent.createChooser(intent, "Open from File Manager"))
              }
            }
          },
          onCancel = { onCancelDownload(item.id) },
          onDelete = { onDeleteDownload(item.id) },
        )
      }
    }
  }

  if (showDirectDownloadDialog) {
    DirectMediaDownloadDialog(
      defaultQuality = preferences.defaultVideoQuality,
      onDismiss = { showDirectDownloadDialog = false },
      onConfirm = { title, url, quality, asFlac ->
        showDirectDownloadDialog = false
        onStartDirectUrlDownload(title, url, quality, asFlac)
      },
    )
  }
}

@Composable
private fun DownloadMediaRow(
  item: DownloadedMediaEntity,
  onPlay: () -> Unit,
  onOpenInFileManager: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .clickable(enabled = item.status == DownloadStatus.COMPLETED, onClick = onPlay),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier =
            Modifier.size(width = 88.dp, height = 56.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center,
        ) {
          if (item.thumbnailUrl.isNotBlank()) {
            AsyncImage(
              model = item.thumbnailUrl,
              contentDescription = item.title,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
            )
          } else {
            Icon(
              imageVector =
                if (item.isAudioOnly) Icons.Filled.AudioFile else Icons.Filled.VideoFile,
              contentDescription = null,
              tint = YouTubeRed,
            )
          }
          if (item.status == DownloadStatus.COMPLETED) {
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = "Play",
              tint = Color.White,
              modifier =
                Modifier.size(28.dp)
                  .clip(CircleShape)
                  .background(Color.Black.copy(alpha = 0.6f))
                  .padding(4.dp),
            )
          }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${item.formatLabel} • ${item.relativeFolder}/${item.fileName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          val statusLabel =
            when (item.status) {
              DownloadStatus.DOWNLOADING ->
                "${item.progressPercent}% • ${formatSpeed(item.speedBytesPerSec)}"
              DownloadStatus.MERGING ->
                if (item.isAudioOnly) "Encoding FLAC Lossless..." else "Fast MediaMuxer merging..."
              DownloadStatus.COMPLETED ->
                "Saved (${formatFileSize(item.fileSizeBytes)})"
              DownloadStatus.FAILED -> item.errorMessage ?: "Failed"
              DownloadStatus.CANCELLED -> "Cancelled"
              else -> "Queued..."
            }
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color =
              when (item.status) {
                DownloadStatus.COMPLETED -> EmeraldSuccess
                DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.tertiary
              },
            maxLines = 2,
          )
        }

        if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.MERGING) {
          IconButton(onClick = onCancel) {
            Icon(Icons.Filled.Close, contentDescription = "Cancel download")
          }
        } else {
          if (item.status == DownloadStatus.COMPLETED) {
            IconButton(onClick = onOpenInFileManager) {
              Icon(Icons.Filled.FolderOpen, contentDescription = "Open in File Manager")
            }
          }
          IconButton(onClick = onDelete) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete download")
          }
        }
      }

      if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.MERGING) {
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
          color = YouTubeRed,
        )
      }
    }
  }
}

@Composable
private fun DirectMediaDownloadDialog(
  defaultQuality: VideoQuality,
  onDismiss: () -> Unit,
  onConfirm: (title: String, url: String, quality: VideoQuality, asFlac: Boolean) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var url by remember { mutableStateOf("") }
  var selectedQuality by remember { mutableStateOf(defaultQuality) }
  var asFlac by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Save Media to File Manager") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("Direct MP4 / Audio Stream URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = !asFlac,
            onClick = { asFlac = false },
            label = { Text("Video (${selectedQuality.badge})") },
          )
          FilterChip(
            selected = asFlac,
            onClick = { asFlac = true },
            label = { Text("FLAC Lossless") },
          )
        }
        if (!asFlac) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(VideoQuality.entries) { q ->
              FilterChip(
                selected = selectedQuality == q,
                onClick = { selectedQuality = q },
                label = { Text(q.badge) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(title, url, selectedQuality, asFlac) },
        colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
      ) {
        Text("Download", color = Color.White)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

private fun formatSpeed(bytesPerSec: Long): String {
  if (bytesPerSec <= 0L) return "0 KB/s"
  val mb = bytesPerSec / (1024.0 * 1024.0)
  return if (mb >= 1.0) String.format("%.1f MB/s", mb)
  else "${bytesPerSec / 1024L} KB/s"
}

private fun formatFileSize(bytes: Long): String {
  if (bytes <= 0L) return "0 KB"
  val mb = bytes / (1024.0 * 1024.0)
  return if (mb >= 1.0) String.format("%.1f MB", mb)
  else "${bytes / 1024L} KB"
}
