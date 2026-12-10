package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.api.SubscriptionChannel
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.ui.SubscriptionsUiState
import com.example.ui.components.ApiConfigurationEmptyState
import com.example.ui.components.YouTubeVideoCard
import com.example.ui.theme.YouTubeRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
  state: SubscriptionsUiState,
  authState: AuthState,
  onSelectChannel: (String?) -> Unit,
  onRefresh: () -> Unit,
  onVideoClick: (VideoItem) -> Unit,
  onDownloadClick: (VideoItem) -> Unit,
  onDownloadFlacClick: (VideoItem) -> Unit,
  onOpenSignIn: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val filteredVideos by
    remember(state.videos, state.selectedChannelId) {
      derivedStateOf {
        val chId = state.selectedChannelId
        if (chId == null) state.videos else state.videos.filter { it.channelId == chId }
      }
    }

  PullToRefreshBox(
    isRefreshing = state.isLoading && state.videos.isNotEmpty(),
    onRefresh = onRefresh,
    modifier = modifier.fillMaxSize(),
  ) {
    when {
      state.isLoading && state.channels.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = YouTubeRed)
        }
      }
      state.configMessage != null -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          ApiConfigurationEmptyState(
            title = "Your Subscriptions",
            message = state.configMessage,
            isSignedIn = authState is AuthState.AuthorizationSuccessful,
            onSignInClick = onOpenSignIn,
            onRetryClick = onRefresh,
          )
        }
      }
      state.errorMessage != null && state.channels.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          ApiConfigurationEmptyState(
            title = "Subscriptions Unavailable",
            message = state.errorMessage,
            isSignedIn = authState is AuthState.AuthorizationSuccessful,
            onSignInClick = onOpenSignIn,
            onRetryClick = onRefresh,
          )
        }
      }
      else -> {
        Column(modifier = Modifier.fillMaxSize()) {
          if (state.channels.isNotEmpty()) {
            SubscriptionsChannelStrip(
              channels = state.channels,
              selectedChannelId = state.selectedChannelId,
              onSelectChannel = onSelectChannel,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          }

          if (filteredVideos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Text(
                text = "No recent uploads found for the selected channel.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
              )
            }
          } else {
            LazyColumn(
              contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
              modifier = Modifier.fillMaxSize().testTag("subscriptions_feed_list"),
            ) {
              items(items = filteredVideos, key = { it.id }, contentType = { "video_card" }) { video ->
                YouTubeVideoCard(
                  video = video,
                  onClick = { onVideoClick(video) },
                  onDownloadClick = { onDownloadClick(video) },
                  onDownloadFlacClick = { onDownloadFlacClick(video) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SubscriptionsChannelStrip(
  channels: List<SubscriptionChannel>,
  selectedChannelId: String?,
  onSelectChannel: (String?) -> Unit,
) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    item(key = "all_channels") {
      val selected = selectedChannelId == null
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier.width(60.dp)
            .clickable { onSelectChannel(null) }
            .testTag("sub_channel_all"),
      ) {
        Box(
          modifier =
            Modifier.size(52.dp)
              .clip(CircleShape)
              .background(
                if (selected) YouTubeRed else MaterialTheme.colorScheme.surfaceVariant
              ),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "All",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color =
              if (selected) androidx.compose.ui.graphics.Color.White
              else MaterialTheme.colorScheme.onSurface,
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "All",
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    items(items = channels, key = { it.channelId }) { channel ->
      val selected = selectedChannelId == channel.channelId
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier.width(64.dp)
            .clickable { onSelectChannel(if (selected) null else channel.channelId) }
            .testTag("sub_channel_${channel.channelId}"),
      ) {
        AsyncImage(
          model = channel.avatarUrl,
          contentDescription = channel.title,
          modifier =
            Modifier.size(52.dp)
              .clip(CircleShape)
              .then(
                if (selected) Modifier.border(2.dp, YouTubeRed, CircleShape)
                else Modifier
              ),
          contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = channel.title,
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color =
            if (selected) MaterialTheme.colorScheme.onBackground
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
