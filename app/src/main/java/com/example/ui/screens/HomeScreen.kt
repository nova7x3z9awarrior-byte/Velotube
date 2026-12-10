package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.ui.FeedUiState
import com.example.ui.components.ApiConfigurationEmptyState
import com.example.ui.components.CategoryFilterChipsRow
import com.example.ui.components.YouTubeVideoCard
import com.example.ui.theme.YouTubeRed

private val HOME_CATEGORIES =
  listOf("All", "New to you", "Music", "Gaming", "Tech", "Sports", "News")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  state: FeedUiState,
  authState: AuthState,
  onSelectCategory: (String) -> Unit,
  onRefresh: () -> Unit,
  onVideoClick: (VideoItem) -> Unit,
  onDownloadClick: (VideoItem) -> Unit,
  onDownloadFlacClick: (VideoItem) -> Unit,
  onOpenSignIn: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()

  Column(modifier = modifier.fillMaxSize()) {
    CategoryFilterChipsRow(
      categories = HOME_CATEGORIES,
      selectedCategory = state.selectedCategory,
      onSelectCategory = onSelectCategory,
    )

    PullToRefreshBox(
      isRefreshing = state.isLoading && state.videos.isNotEmpty(),
      onRefresh = onRefresh,
      modifier = Modifier.fillMaxSize(),
    ) {
      when {
        state.isLoading && state.videos.isEmpty() -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = YouTubeRed)
          }
        }
        state.configMessage != null && state.videos.isEmpty() -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ApiConfigurationEmptyState(
              title = "Connect Your YouTube Feed",
              message = state.configMessage,
              isSignedIn = authState is AuthState.AuthorizationSuccessful,
              onSignInClick = onOpenSignIn,
              onRetryClick = onRefresh,
            )
          }
        }
        state.errorMessage != null && state.videos.isEmpty() -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ApiConfigurationEmptyState(
              title = "Unable to Load Feed",
              message = state.errorMessage,
              isSignedIn = authState is AuthState.AuthorizationSuccessful,
              onSignInClick = onOpenSignIn,
              onRetryClick = onRefresh,
            )
          }
        }
        state.videos.isEmpty() -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
              text = "No videos found for ${state.selectedCategory}. Pull to refresh.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(24.dp),
            )
          }
        }
        else -> {
          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize().testTag("home_feed_list"),
          ) {
            items(
              items = state.videos,
              key = { it.id },
              contentType = { "video_card" },
            ) { video ->
              YouTubeVideoCard(
                video = video,
                onClick = { onVideoClick(video) },
                onDownloadClick = { onDownloadClick(video) },
                onDownloadFlacClick = { onDownloadFlacClick(video) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }
    }
  }
}
