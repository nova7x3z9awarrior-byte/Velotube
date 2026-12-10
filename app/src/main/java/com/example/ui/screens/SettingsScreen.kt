package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.auth.AuthState
import com.example.data.auth.OAuthClientConfig
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.VideoQuality
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.YouTubeRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  preferences: UserPreferences,
  authState: AuthState,
  onSetDarkTheme: (Boolean) -> Unit,
  onSetAutoplayNext: (Boolean) -> Unit,
  onSetDoubleTapSeek: (Int) -> Unit,
  onSetRememberDownloadQuality: (Boolean) -> Unit,
  onSetDefaultQuality: (VideoQuality) -> Unit,
  onSetWifiOnlyDownloads: (Boolean) -> Unit,
  onSetNotificationsEnabled: (Boolean) -> Unit,
  onCheckNewVideosNow: () -> Unit,
  onOpenAccountSheet: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val clientConfigured = OAuthClientConfig.fromBuildConfig().isConfigured

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Settings", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
      )
    },
    modifier = modifier.fillMaxSize(),
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      item { SettingsSectionHeader("General & Playback") }
      item {
        SettingsSwitchRow(
          icon = Icons.Filled.DarkMode,
          title = "Dark theme",
          subtitle = "YouTube OLED dark appearance",
          checked = preferences.darkThemeEnabled,
          onCheckedChange = onSetDarkTheme,
        )
      }
      item {
        SettingsSwitchRow(
          icon = Icons.Filled.PlayCircle,
          title = "Autoplay next video",
          subtitle = "Automatically queue and play recommended video",
          checked = preferences.autoplayNext,
          onCheckedChange = onSetAutoplayNext,
        )
      }
      item {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
          Text(
            text = "Double-tap to seek",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30).forEach { sec ->
              FilterChip(
                selected = preferences.doubleTapSeekSeconds == sec,
                onClick = { onSetDoubleTapSeek(sec) },
                label = { Text("${sec}s") },
              )
            }
          }
        }
      }

      item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
      item { SettingsSectionHeader("Downloads & File Manager") }
      item {
        SettingsSwitchRow(
          icon = Icons.Filled.Download,
          title = "Remember download quality",
          subtitle = "Automatically reuse ${preferences.defaultVideoQuality.label}",
          checked = preferences.rememberDownloadQuality,
          onCheckedChange = onSetRememberDownloadQuality,
        )
      }
      item {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
          Text(
            text = "Default Video Quality (360p – 4K)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(VideoQuality.entries) { q ->
              FilterChip(
                selected = preferences.defaultVideoQuality == q,
                onClick = { onSetDefaultQuality(q) },
                label = { Text(q.badge) },
              )
            }
          }
        }
      }
      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.HighQuality,
            contentDescription = null,
            tint = EmeraldSuccess,
          )
          Spacer(modifier = Modifier.width(16.dp))
          Column {
            Text(
              text = "Audio Download Format: FLAC Lossless",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Uncompressed lossless .flac saved to Downloads/VeloTube/Music",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      item {
        SettingsSwitchRow(
          icon = Icons.Filled.Wifi,
          title = "Download over Wi-Fi only",
          subtitle = "Pause mobile-data downloads automatically",
          checked = preferences.wifiOnlyDownloads,
          onCheckedChange = onSetWifiOnlyDownloads,
        )
      }

      item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
      item { SettingsSectionHeader("Notifications") }
      item {
        SettingsSwitchRow(
          icon = Icons.Filled.NotificationsActive,
          title = "New video alerts",
          subtitle = "Notify when subscribed channels upload new videos",
          checked = preferences.newVideoNotificationsEnabled,
          onCheckedChange = onSetNotificationsEnabled,
        )
      }
      item {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
          Button(
            onClick = onCheckNewVideosNow,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          ) {
            Text("Check Subscriptions Now", color = MaterialTheme.colorScheme.onSurface)
          }
        }
      }

      item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
      item { SettingsSectionHeader("YouTube Account & OAuth Security") }
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 8.dp)
              .clickable(onClick = onOpenAccountSheet),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Filled.AccountCircle, contentDescription = null)
              Spacer(modifier = Modifier.width(10.dp))
              val label =
                when (authState) {
                  is AuthState.AuthorizationSuccessful ->
                    "Signed in as ${authState.account.title} (${authState.account.handle})"
                  else -> "Signed Out — Tap to sign in via Device Code"
                }
              Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = if (clientConfigured) EmeraldSuccess else YouTubeRed,
                modifier = Modifier.padding(end = 8.dp),
              )
              Text(
                text =
                  if (clientConfigured)
                    "TV & Limited-Input OAuth Client configured • Android Keystore AES-256 token encryption active"
                  else
                    "OAuth Client ID not configured in AI Studio Secrets (YOUTUBE_OAUTH_CLIENT_ID)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(48.dp))
      }
    }
  }
}

@Composable
private fun SettingsSectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge,
    color = YouTubeRed,
    fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
  )
}

@Composable
private fun SettingsSwitchRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(imageVector = icon, contentDescription = null)
    Spacer(modifier = Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
