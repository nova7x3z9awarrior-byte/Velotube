package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.ui.theme.YouTubeRed

@Composable
fun YouTubeTopBar(
  authState: AuthState,
  unreadNotifications: Int,
  onOpenSearch: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenAccountSheet: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(color = MaterialTheme.colorScheme.background, modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier =
            Modifier.size(width = 32.dp, height = 22.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(YouTubeRed),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "VeloTube emblem",
            tint = Color.White,
            modifier = Modifier.size(16.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "VeloTube",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.ExtraBold,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onOpenNotifications,
          modifier = Modifier.testTag("top_notifications_button"),
        ) {
          BadgedBox(
            badge = {
              if (unreadNotifications > 0) {
                Badge(containerColor = YouTubeRed) {
                  Text(
                    text = if (unreadNotifications > 9) "9+" else unreadNotifications.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                  )
                }
              }
            }
          ) {
            Icon(
              imageVector =
                if (unreadNotifications > 0) Icons.Filled.Notifications
                else Icons.Outlined.Notifications,
              contentDescription = "Notifications",
            )
          }
        }

        IconButton(
          onClick = onOpenSearch,
          modifier = Modifier.testTag("top_search_button"),
        ) {
          Icon(imageVector = Icons.Filled.Search, contentDescription = "Search")
        }

        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("top_settings_button"),
        ) {
          Icon(imageVector = Icons.Filled.Settings, contentDescription = "Settings")
        }

        when (authState) {
          is AuthState.AuthorizationSuccessful -> {
            Box(
              modifier =
                Modifier.size(48.dp)
                  .clip(CircleShape)
                  .clickable(onClick = onOpenAccountSheet)
                  .testTag("top_account_avatar"),
              contentAlignment = Alignment.Center,
            ) {
              if (authState.account.avatarUrl.isNotBlank()) {
                AsyncImage(
                  model = authState.account.avatarUrl,
                  contentDescription = "Signed in as ${authState.account.title}",
                  modifier = Modifier.size(30.dp).clip(CircleShape),
                  contentScale = ContentScale.Crop,
                )
              } else {
                Box(
                  modifier =
                    Modifier.size(30.dp)
                      .clip(CircleShape)
                      .background(YouTubeRed),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = authState.account.title.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
          else -> {
            IconButton(
              onClick = onOpenAccountSheet,
              modifier = Modifier.testTag("top_sign_in_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = "Sign in",
                tint = MaterialTheme.colorScheme.onBackground,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun CategoryFilterChipsRow(
  categories: List<String>,
  selectedCategory: String,
  onSelectCategory: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyRow(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(items = categories, key = { it }) { category ->
      val selected = category == selectedCategory
      Surface(
        shape = RoundedCornerShape(8.dp),
        color =
          if (selected) MaterialTheme.colorScheme.onBackground
          else MaterialTheme.colorScheme.surfaceVariant,
        modifier =
          Modifier.clip(RoundedCornerShape(8.dp))
            .clickable { onSelectCategory(category) }
            .testTag("chip_$category"),
      ) {
        Text(
          text = category,
          style = MaterialTheme.typography.labelLarge,
          color =
            if (selected) MaterialTheme.colorScheme.background
            else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
fun YouTubeVideoCard(
  video: VideoItem,
  onClick: () -> Unit,
  onDownloadClick: () -> Unit,
  onDownloadFlacClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(bottom = 16.dp)
        .testTag("video_card_${video.id}")
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(16f / 9f)
          .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
      AsyncImage(
        model = video.thumbnailUrl,
        contentDescription = video.title,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
      )
      if (video.durationText.isNotBlank()) {
        Surface(
          color = Color.Black.copy(alpha = 0.82f),
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
        ) {
          Text(
            text = video.durationText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      if (video.channelAvatarUrl.isNotBlank()) {
        AsyncImage(
          model = video.channelAvatarUrl,
          contentDescription = video.channelTitle,
          modifier = Modifier.size(36.dp).clip(CircleShape),
          contentScale = ContentScale.Crop,
        )
      } else {
        Box(
          modifier =
            Modifier.size(36.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.surfaceContainerHigh),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = video.channelTitle.take(1).uppercase().ifEmpty { "V" },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = video.title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text =
            listOf(video.channelTitle, video.viewCountText, video.publishedAtText)
              .filter { it.isNotBlank() }
              .joinToString(" • "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box {
        IconButton(onClick = { menuExpanded = true }) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = "More options for ${video.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          DropdownMenuItem(
            text = { Text("Download video (360p – 4K)") },
            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onDownloadClick()
            },
          )
          DropdownMenuItem(
            text = { Text("Download Audio (FLAC Lossless)") },
            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onDownloadFlacClick()
            },
          )
        }
      }
    }
  }
}

@Composable
fun ApiConfigurationEmptyState(
  title: String,
  message: String,
  isSignedIn: Boolean,
  onSignInClick: () -> Unit,
  onRetryClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          if (!isSignedIn) {
            Button(
              onClick = onSignInClick,
              colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
              modifier = Modifier.testTag("empty_state_sign_in_button"),
            ) {
              Text("Sign in with Device Code", color = Color.White)
            }
          }
          Button(
            onClick = onRetryClick,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          ) {
            Text("Retry")
          }
        }
      }
    }
  }
}
