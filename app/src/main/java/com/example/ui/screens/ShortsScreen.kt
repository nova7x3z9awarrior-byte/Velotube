package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.ui.FeedUiState
import com.example.ui.components.ApiConfigurationEmptyState
import com.example.ui.player.YouTubeEmbedPlayerView
import com.example.ui.theme.YouTubeRed

@Composable
fun ShortsScreen(
  state: FeedUiState,
  authState: AuthState,
  isScreenActive: Boolean,
  likedVideoIds: Set<String>,
  dislikedVideoIds: Set<String>,
  subscribedChannelIds: Set<String>,
  onRefresh: () -> Unit,
  onLike: (String) -> Unit,
  onDislike: (String) -> Unit,
  onSubscribe: (String) -> Unit,
  onOpenComments: (VideoItem) -> Unit,
  onDownloadShort: (VideoItem) -> Unit,
  onOpenSignIn: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  when {
    state.isLoading && state.videos.isEmpty() -> {
      Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = YouTubeRed)
      }
    }
    state.configMessage != null && state.videos.isEmpty() -> {
      Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ApiConfigurationEmptyState(
          title = "YouTube Shorts",
          message = state.configMessage,
          isSignedIn = authState is AuthState.AuthorizationSuccessful,
          onSignInClick = onOpenSignIn,
          onRetryClick = onRefresh,
        )
      }
    }
    state.errorMessage != null && state.videos.isEmpty() -> {
      Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ApiConfigurationEmptyState(
          title = "Unable to Load Shorts",
          message = state.errorMessage,
          isSignedIn = authState is AuthState.AuthorizationSuccessful,
          onSignInClick = onOpenSignIn,
          onRetryClick = onRefresh,
        )
      }
    }
    state.videos.isEmpty() -> {
      Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("No Shorts available right now.")
      }
    }
    else -> {
      val pagerState = rememberPagerState(pageCount = { state.videos.size })
      VerticalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = modifier.fillMaxSize().background(Color.Black).testTag("shorts_vertical_pager"),
      ) { page ->
        val video = state.videos[page]
        val isCurrentPage = isScreenActive && pagerState.currentPage == page
        val isLiked = video.id in likedVideoIds
        val isDisliked = video.id in dislikedVideoIds
        val isSubscribed = video.channelId in subscribedChannelIds

        Box(modifier = Modifier.fillMaxSize()) {
          if (isCurrentPage) {
            YouTubeEmbedPlayerView(
              videoId = video.id,
              autoplay = true,
              isMuted = false,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            AsyncImage(
              model = video.thumbnailUrl,
              contentDescription = video.title,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
            )
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = null,
              tint = Color.White.copy(alpha = 0.7f),
              modifier = Modifier.size(64.dp).align(Alignment.Center),
            )
          }

          // Bottom gradient scrim for legible metadata
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                  )
                )
          )

          // Right action rail (Like, Dislike, Comment, Share, Download)
          Column(
            modifier =
              Modifier.align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            ShortActionItem(
              icon = Icons.Filled.ThumbUp,
              label = video.likeCountText.ifBlank { "Like" },
              tint = if (isLiked) YouTubeRed else Color.White,
              onClick = { onLike(video.id) },
              testTag = "short_like_${video.id}",
            )
            ShortActionItem(
              icon = Icons.Filled.ThumbDown,
              label = "Dislike",
              tint = if (isDisliked) YouTubeRed else Color.White,
              onClick = { onDislike(video.id) },
              testTag = "short_dislike_${video.id}",
            )
            ShortActionItem(
              icon = Icons.AutoMirrored.Filled.Comment,
              label = video.commentCountText.ifBlank { "0" },
              tint = Color.White,
              onClick = { onOpenComments(video) },
              testTag = "short_comments_${video.id}",
            )
            ShortActionItem(
              icon = Icons.Filled.Download,
              label = "Download",
              tint = Color.White,
              onClick = { onDownloadShort(video) },
              testTag = "short_download_${video.id}",
            )
            ShortActionItem(
              icon = Icons.Filled.Share,
              label = "Share",
              tint = Color.White,
              onClick = {
                val shareIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                      Intent.EXTRA_TEXT,
                      "${video.title}\nhttps://youtube.com/shorts/${video.id}",
                    )
                  }
                context.startActivity(Intent.createChooser(shareIntent, "Share Short"))
              },
              testTag = "short_share_${video.id}",
            )
          }

          // Bottom left channel + title info
          Column(
            modifier =
              Modifier.align(Alignment.BottomStart)
                .fillMaxWidth(0.76f)
                .padding(start = 16.dp, bottom = 24.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(YouTubeRed),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = video.channelTitle.take(1).uppercase().ifEmpty { "S" },
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "@${video.channelTitle}",
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Button(
                onClick = { onSubscribe(video.channelId) },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = if (isSubscribed) Color.White.copy(alpha = 0.25f) else Color.White,
                    contentColor = if (isSubscribed) Color.White else Color.Black,
                  ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.height(34.dp),
              ) {
                Text(
                  text = if (isSubscribed) "Subscribed" else "Subscribe",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = video.title,
              color = Color.White,
              style = MaterialTheme.typography.bodyLarge,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ShortActionItem(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.clickable(onClick = onClick).testTag(testTag),
  ) {
    Surface(
      shape = CircleShape,
      color = Color.Black.copy(alpha = 0.45f),
      modifier = Modifier.size(48.dp),
    ) {
      IconButton(onClick = onClick) {
        Icon(imageVector = icon, contentDescription = label, tint = tint)
      }
    }
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = label,
      color = Color.White,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
    )
  }
}
