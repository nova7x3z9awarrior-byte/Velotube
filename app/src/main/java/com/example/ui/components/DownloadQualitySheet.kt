package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.api.VideoItem
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.VideoQuality
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.YouTubeRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadQualitySheet(
  video: VideoItem,
  preferences: UserPreferences,
  onDownloadVideo: (VideoQuality, rememberChoice: Boolean) -> Unit,
  onDownloadFlacAudio: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedQuality by remember { mutableStateOf(preferences.defaultVideoQuality) }
  var rememberChoice by remember { mutableStateOf(preferences.rememberDownloadQuality) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).padding(bottom = 24.dp)
    ) {
      Text(
        text = "Download to File Manager",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = video.title,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(modifier = Modifier.height(12.dp))

      VideoQuality.entries.forEach { quality ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable { selectedQuality = quality }
              .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          RadioButton(selected = selectedQuality == quality, onClick = { selectedQuality = quality })
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = quality.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = quality.badge,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable { rememberChoice = !rememberChoice }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Remember my download quality",
          style = MaterialTheme.typography.bodyMedium,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = {
            onDismiss()
            onDownloadFlacAudio()
          },
          modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_download_flac"),
        ) {
          Icon(Icons.Filled.AudioFile, contentDescription = null, tint = EmeraldSuccess)
          Spacer(modifier = Modifier.width(6.dp))
          Text("FLAC Audio", maxLines = 1)
        }

        Button(
          onClick = {
            onDismiss()
            onDownloadVideo(selectedQuality, rememberChoice)
          },
          colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
          modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_download_video"),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, tint = Color.White)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Download ${selectedQuality.badge}", color = Color.White, maxLines = 1)
        }
      }
    }
  }
}
