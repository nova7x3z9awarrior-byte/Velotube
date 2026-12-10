package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.ui.MainViewModel
import com.example.ui.components.DownloadQualitySheet
import com.example.ui.components.YouTubeTopBar
import com.example.ui.player.CommentsBottomSheet
import com.example.ui.player.YouTubeMiniPlayerBar
import com.example.ui.player.YouTubeWatchOverlay
import com.example.ui.screens.AuthDeviceSignInSheet
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MusicScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShortsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

private enum class MainTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  Home("Home", Icons.Filled.Home, Icons.Outlined.Home),
  Shorts("Shorts", Icons.Filled.SlowMotionVideo, Icons.Outlined.SlowMotionVideo),
  Music("Music", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
  Subscriptions("Subs", Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions),
  Downloads("Downloads", Icons.Filled.Download, Icons.Outlined.Download),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: MainViewModel = viewModel(factory = MainViewModel.factory(application))
      val preferences by viewModel.preferences.collectAsStateWithLifecycle()
      val playerState by viewModel.playerState.collectAsStateWithLifecycle()

      LaunchedEffect(playerState.isFullscreen) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (playerState.isFullscreen) {
          controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
          controller.show(WindowInsetsCompat.Type.systemBars())
        }
      }

      MyApplicationTheme(darkTheme = preferences.darkThemeEnabled) {
        VeloTubeRoot(viewModel = viewModel)
      }
    }
  }
}

@Composable
private fun VeloTubeRoot(viewModel: MainViewModel) {
  val authState by viewModel.authState.collectAsStateWithLifecycle()
  val preferences by viewModel.preferences.collectAsStateWithLifecycle()
  val homeState by viewModel.homeState.collectAsStateWithLifecycle()
  val subsState by viewModel.subsState.collectAsStateWithLifecycle()
  val shortsState by viewModel.shortsState.collectAsStateWithLifecycle()
  val musicState by viewModel.musicState.collectAsStateWithLifecycle()
  val searchState by viewModel.searchState.collectAsStateWithLifecycle()
  val playerState by viewModel.playerState.collectAsStateWithLifecycle()
  val downloads by viewModel.downloads.collectAsStateWithLifecycle()
  val notifications by viewModel.notifications.collectAsStateWithLifecycle()
  val unreadNotifications by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
  val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
  val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val pagerState = rememberPagerState(initialPage = 0, pageCount = { MainTab.entries.size })

  var showAuthSheet by remember { mutableStateOf(false) }
  var showNotificationsSheet by remember { mutableStateOf(false) }
  var showSearchOverlay by remember { mutableStateOf(false) }
  var showSettingsOverlay by remember { mutableStateOf(false) }
  var pendingDownloadVideo by remember { mutableStateOf<VideoItem?>(null) }
  var pendingShortCommentsVideo by remember { mutableStateOf<VideoItem?>(null) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (!granted) {
        viewModel.showStatus("Enable notification permission in system settings for alerts")
      }
    }

  LaunchedEffect(statusMessage) {
    statusMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatus()
    }
  }

  // Trigger download smart-remember behavior or open picker sheet
  val onRequestVideoDownload: (VideoItem) -> Unit = { video ->
    pendingDownloadVideo = video
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpandedScreen = maxWidth >= 840.dp
    val activeTab = MainTab.entries[pagerState.currentPage]

    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        if (!isExpandedScreen && activeTab != MainTab.Shorts) {
          YouTubeTopBar(
            authState = authState,
            unreadNotifications = unreadNotifications,
            onOpenSearch = { showSearchOverlay = true },
            onOpenNotifications = {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
              showNotificationsSheet = true
            },
            onOpenAccountSheet = { showAuthSheet = true },
            onOpenSettings = { showSettingsOverlay = true },
            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
          )
        }
      },
      bottomBar = {
        if (!isExpandedScreen) {
          Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            if (playerState.activeVideo != null && !playerState.isExpanded) {
              YouTubeMiniPlayerBar(
                playerState = playerState,
                onExpand = { viewModel.expandPlayer() },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onClose = { viewModel.closePlayer() },
              )
            }
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 0.dp,
            ) {
              MainTab.entries.forEachIndexed { index, tab ->
                val selected = pagerState.currentPage == index
                NavigationBarItem(
                  selected = selected,
                  onClick = { scope.launch { pagerState.scrollToPage(index) } },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = {
                    Text(
                      text = tab.label,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.onBackground,
                      selectedTextColor = MaterialTheme.colorScheme.onBackground,
                      indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                  modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                )
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isExpandedScreen) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
          ) {
            MainTab.entries.forEachIndexed { index, tab ->
              val selected = pagerState.currentPage == index
              NavigationRailItem(
                selected = selected,
                onClick = { scope.launch { pagerState.scrollToPage(index) } },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
          if (isExpandedScreen) {
            YouTubeTopBar(
              authState = authState,
              unreadNotifications = unreadNotifications,
              onOpenSearch = { showSearchOverlay = true },
              onOpenNotifications = { showNotificationsSheet = true },
              onOpenAccountSheet = { showAuthSheet = true },
              onOpenSettings = { showSettingsOverlay = true },
              modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
            )
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            HorizontalPager(
              state = pagerState,
              userScrollEnabled = false,
              beyondViewportPageCount = 2,
              modifier = Modifier.fillMaxSize(),
            ) { page ->
              when (MainTab.entries[page]) {
                MainTab.Home ->
                  HomeScreen(
                    state = homeState,
                    authState = authState,
                    onSelectCategory = viewModel::selectHomeCategory,
                    onRefresh = { viewModel.loadHomeFeed() },
                    onVideoClick = { viewModel.playVideo(it, homeState.videos) },
                    onDownloadClick = onRequestVideoDownload,
                    onDownloadFlacClick = viewModel::startFlacAudioDownload,
                    onOpenSignIn = { showAuthSheet = true },
                  )
                MainTab.Shorts ->
                  ShortsScreen(
                    state = shortsState,
                    authState = authState,
                    isScreenActive =
                      pagerState.currentPage == MainTab.Shorts.ordinal &&
                        !playerState.isExpanded &&
                        !showSearchOverlay &&
                        !showSettingsOverlay,
                    likedVideoIds = playerState.likedVideoIds,
                    dislikedVideoIds = playerState.dislikedVideoIds,
                    subscribedChannelIds = playerState.subscribedChannelIds,
                    onRefresh = viewModel::loadShortsFeed,
                    onLike = viewModel::toggleLike,
                    onDislike = viewModel::toggleDislike,
                    onSubscribe = viewModel::subscribeChannel,
                    onOpenComments = { video ->
                      pendingShortCommentsVideo = video
                      viewModel.loadComments(video.id)
                    },
                    onDownloadShort = onRequestVideoDownload,
                    onOpenSignIn = { showAuthSheet = true },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                  )
                MainTab.Music ->
                  MusicScreen(
                    state = musicState,
                    authState = authState,
                    onRefresh = viewModel::loadMusicFeed,
                    onPlayTrack = { viewModel.playVideo(it, musicState.videos) },
                    onDownloadFlac = viewModel::startFlacAudioDownload,
                    onOpenSignIn = { showAuthSheet = true },
                  )
                MainTab.Subscriptions ->
                  SubscriptionsScreen(
                    state = subsState,
                    authState = authState,
                    onSelectChannel = viewModel::selectSubscriptionChannel,
                    onRefresh = viewModel::loadSubscriptionsFeed,
                    onVideoClick = { viewModel.playVideo(it, subsState.videos) },
                    onDownloadClick = onRequestVideoDownload,
                    onDownloadFlacClick = viewModel::startFlacAudioDownload,
                    onOpenSignIn = { showAuthSheet = true },
                  )
                MainTab.Downloads ->
                  DownloadsScreen(
                    authState = authState,
                    downloads = downloads,
                    watchHistory = watchHistory,
                    preferences = preferences,
                    onOpenAccountSheet = { showAuthSheet = true },
                    onPlayDownloaded = viewModel::playDownloadedMedia,
                    onPlayHistoryVideo = { viewModel.playVideo(it) },
                    onCancelDownload = viewModel::cancelDownload,
                    onDeleteDownload = viewModel::deleteDownload,
                    onStartDirectUrlDownload = viewModel::startDirectUrlDownload,
                  )
              }
            }

            if (isExpandedScreen && playerState.activeVideo != null && !playerState.isExpanded) {
              YouTubeMiniPlayerBar(
                playerState = playerState,
                onExpand = { viewModel.expandPlayer() },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onClose = { viewModel.closePlayer() },
                modifier = Modifier.align(Alignment.BottomCenter),
              )
            }
          }
        }
      }
    }

    // Search overlay
    AnimatedVisibility(
      visible = showSearchOverlay,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      SearchScreen(
        state = searchState,
        recentSearches = recentSearches,
        onQueryChange = viewModel::updateSearchQuery,
        onSearchSubmit = viewModel::executeSearch,
        onSelectFilter = viewModel::selectSearchFilter,
        onRemoveHistory = viewModel::removeSearchHistory,
        onVideoClick = {
          showSearchOverlay = false
          viewModel.playVideo(it, searchState.results)
        },
        onDownloadClick = onRequestVideoDownload,
        onDownloadFlacClick = viewModel::startFlacAudioDownload,
        onBack = { showSearchOverlay = false },
        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
      )
    }

    // Settings overlay
    AnimatedVisibility(
      visible = showSettingsOverlay,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      SettingsScreen(
        preferences = preferences,
        authState = authState,
        onSetDarkTheme = viewModel::setDarkThemeEnabled,
        onSetAutoplayNext = viewModel::setAutoplayNext,
        onSetDoubleTapSeek = viewModel::setDoubleTapSeekSeconds,
        onSetRememberDownloadQuality = viewModel::setRememberDownloadQuality,
        onSetDefaultQuality = viewModel::setDefaultVideoQuality,
        onSetWifiOnlyDownloads = viewModel::setWifiOnlyDownloads,
        onSetNotificationsEnabled = { enabled ->
          if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
          viewModel.setNewVideoNotificationsEnabled(enabled)
        },
        onCheckNewVideosNow = viewModel::triggerNotificationCheck,
        onOpenAccountSheet = { showAuthSheet = true },
        onBack = { showSettingsOverlay = false },
      )
    }

    // Full Watch Player Overlay
    AnimatedVisibility(
      visible = playerState.activeVideo != null && playerState.isExpanded,
      enter = slideInVertically { it / 3 } + fadeIn(),
      exit = slideOutVertically { it / 3 } + fadeOut(),
    ) {
      YouTubeWatchOverlay(
        playerState = playerState,
        authState = authState,
        exoPlayer = viewModel.exoPlayer,
        doubleTapSeekSeconds = preferences.doubleTapSeekSeconds,
        onCollapse = viewModel::collapsePlayer,
        onToggleFullscreen = viewModel::toggleFullscreen,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSeekTo = viewModel::seekTo,
        onSeekBySeconds = viewModel::seekBySeconds,
        onSetSpeed = viewModel::setPlaybackSpeed,
        onSetQuality = viewModel::setPlayerQuality,
        onToggleCaptions = viewModel::toggleCaptions,
        onLike = viewModel::toggleLike,
        onDislike = viewModel::toggleDislike,
        onSubscribe = viewModel::subscribeChannel,
        onDownloadClick = onRequestVideoDownload,
        onDownloadFlacClick = viewModel::startFlacAudioDownload,
        onSortComments = viewModel::loadComments,
        onPostComment = viewModel::postComment,
        onSelectUpNext = { viewModel.playVideo(it, playerState.upNextQueue) },
      )
    }
  }

  if (showAuthSheet) {
    AuthDeviceSignInSheet(
      authState = authState,
      onStartSignIn = viewModel::startDeviceSignIn,
      onCancelSignIn = viewModel::cancelDeviceSignIn,
      onRetryRefresh = viewModel::retrySessionRefresh,
      onSignOut = viewModel::signOut,
      onDismiss = { showAuthSheet = false },
    )
  }

  if (showNotificationsSheet) {
    NotificationsSheet(
      notifications = notifications,
      onMarkAllRead = viewModel::markNotificationsRead,
      onClearAll = viewModel::clearNotifications,
      onSelectVideo = { viewModel.playVideo(it) },
      onDismiss = { showNotificationsSheet = false },
    )
  }

  pendingDownloadVideo?.let { video ->
    DownloadQualitySheet(
      video = video,
      preferences = preferences,
      onDownloadVideo = { quality, rememberChoice ->
        viewModel.startVideoDownload(video, quality, rememberChoice)
      },
      onDownloadFlacAudio = { viewModel.startFlacAudioDownload(video) },
      onDismiss = { pendingDownloadVideo = null },
    )
  }

  pendingShortCommentsVideo?.let { shortVideo ->
    CommentsBottomSheet(
      videoId = shortVideo.id,
      comments = playerState.comments,
      sortOrder = playerState.commentsSortOrder,
      isLoading = playerState.isCommentsLoading,
      message = playerState.commentsMessage,
      isSignedIn = authState is AuthState.AuthorizationSuccessful,
      onSortChange = { order -> viewModel.loadComments(shortVideo.id, order) },
      onPostComment = { text -> viewModel.postComment(shortVideo.id, text) },
      onDismiss = { pendingShortCommentsVideo = null },
    )
  }
}
