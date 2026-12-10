package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.example.VeloTubeApp
import com.example.data.api.CommentItem
import com.example.data.api.FeedLoadResult
import com.example.data.api.SubscriptionChannel
import com.example.data.api.VideoItem
import com.example.data.auth.AuthState
import com.example.data.local.DownloadedMediaEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.VideoQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class PlayerUiState(
  val activeVideo: VideoItem? = null,
  val localMediaUri: String? = null,
  val isExpanded: Boolean = false,
  val isFullscreen: Boolean = false,
  val isPlaying: Boolean = false,
  val currentPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val selectedQuality: VideoQuality = VideoQuality.Q1080P,
  val captionsEnabled: Boolean = false,
  val comments: List<CommentItem> = emptyList(),
  val commentsSortOrder: String = "relevance",
  val isCommentsLoading: Boolean = false,
  val commentsMessage: String? = null,
  val likedVideoIds: Set<String> = emptySet(),
  val dislikedVideoIds: Set<String> = emptySet(),
  val subscribedChannelIds: Set<String> = emptySet(),
  val upNextQueue: List<VideoItem> = emptyList(),
)

@Immutable
data class FeedUiState(
  val videos: List<VideoItem> = emptyList(),
  val selectedCategory: String = "All",
  val isLoading: Boolean = false,
  val configMessage: String? = null,
  val errorMessage: String? = null,
)

@Immutable
data class SubscriptionsUiState(
  val channels: List<SubscriptionChannel> = emptyList(),
  val videos: List<VideoItem> = emptyList(),
  val selectedChannelId: String? = null,
  val isLoading: Boolean = false,
  val configMessage: String? = null,
  val errorMessage: String? = null,
)

@Immutable
data class SearchUiState(
  val query: String = "",
  val filter: String = "All",
  val results: List<VideoItem> = emptyList(),
  val isSearching: Boolean = false,
  val configMessage: String? = null,
  val errorMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val container = (application as VeloTubeApp).container
  private val authRepository = container.authRepository
  private val youTubeRepository = container.youTubeRepository
  private val downloadManager = container.downloadManager
  private val preferencesRepository = container.preferencesRepository
  private val database = container.database

  val authState: StateFlow<AuthState> = authRepository.authState

  val preferences: StateFlow<UserPreferences> =
    preferencesRepository.preferencesFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      UserPreferences(),
    )

  val downloads: StateFlow<List<DownloadedMediaEntity>> =
    database
      .downloadedMediaDao()
      .observeAll()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val notifications: StateFlow<List<NotificationEntity>> =
    database
      .notificationDao()
      .observeAll()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val unreadNotificationsCount: StateFlow<Int> =
    database
      .notificationDao()
      .observeUnreadCount()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  val recentSearches: StateFlow<List<SearchHistoryEntity>> =
    database
      .searchHistoryDao()
      .observeRecent()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val watchHistory: StateFlow<List<WatchHistoryEntity>> =
    database
      .watchHistoryDao()
      .observeAll()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _homeState = MutableStateFlow(FeedUiState(isLoading = true))
  val homeState: StateFlow<FeedUiState> = _homeState.asStateFlow()

  private val _subsState = MutableStateFlow(SubscriptionsUiState())
  val subsState: StateFlow<SubscriptionsUiState> = _subsState.asStateFlow()

  private val _shortsState = MutableStateFlow(FeedUiState())
  val shortsState: StateFlow<FeedUiState> = _shortsState.asStateFlow()

  private val _musicState = MutableStateFlow(FeedUiState())
  val musicState: StateFlow<FeedUiState> = _musicState.asStateFlow()

  private val _searchState = MutableStateFlow(SearchUiState())
  val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

  private val _playerState = MutableStateFlow(PlayerUiState())
  val playerState: StateFlow<PlayerUiState> = _playerState.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  @OptIn(UnstableApi::class)
  val exoPlayer: ExoPlayer =
    ExoPlayer.Builder(application)
      .setLoadControl(
        DefaultLoadControl.Builder()
          .setBufferDurationsMs(15_000, 50_000, 500, 1_500)
          .setPrioritizeTimeOverSizeThresholds(true)
          .build()
      )
      .build()
      .apply {
        addListener(
          object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
              _playerState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
              if (playbackState == Player.STATE_READY) {
                _playerState.update { it.copy(durationMs = duration.coerceAtLeast(0L)) }
              }
            }
          }
        )
      }

  init {
    viewModelScope.launch {
      authRepository.restoreSession()
      loadAllInitialFeeds()
    }

    viewModelScope.launch {
      var lastAuthSuccess = false
      authState.collectLatest { state ->
        val isSuccess = state is AuthState.AuthorizationSuccessful
        if (isSuccess && !lastAuthSuccess) {
          loadHomeFeed(_homeState.value.selectedCategory)
          loadSubscriptionsFeed()
          loadShortsFeed()
          loadMusicFeed()
        } else if (state is AuthState.SignedOut && lastAuthSuccess) {
          _subsState.value = SubscriptionsUiState(
            configMessage = "Sign in with your YouTube account to view your subscriptions."
          )
          loadHomeFeed(_homeState.value.selectedCategory)
        }
        lastAuthSuccess = isSuccess
      }
    }

    viewModelScope.launch {
      while (isActive) {
        if (_playerState.value.localMediaUri != null && exoPlayer.isPlaying) {
          _playerState.update {
            it.copy(
              currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
              durationMs = exoPlayer.duration.coerceAtLeast(0L),
            )
          }
        }
        delay(250L)
      }
    }
  }

  private fun loadAllInitialFeeds() {
    loadHomeFeed("All")
    loadSubscriptionsFeed()
    loadShortsFeed()
    loadMusicFeed()
  }

  // --- Auth actions ---
  fun startDeviceSignIn() = authRepository.startSignIn()
  fun cancelDeviceSignIn() = authRepository.cancelSignIn()
  fun retrySessionRefresh() {
    viewModelScope.launch { authRepository.retryRefresh() }
  }
  fun signOut() {
    viewModelScope.launch { authRepository.signOut() }
  }

  // --- Feed actions ---
  fun selectHomeCategory(category: String) {
    _homeState.update { it.copy(selectedCategory = category) }
    loadHomeFeed(category)
  }

  fun loadHomeFeed(category: String = _homeState.value.selectedCategory) {
    viewModelScope.launch {
      _homeState.update { it.copy(isLoading = true, errorMessage = null, configMessage = null) }
      when (val res = youTubeRepository.loadHomeFeed(category)) {
        is FeedLoadResult.Success ->
          _homeState.update { it.copy(videos = res.data, isLoading = false) }
        is FeedLoadResult.RequiresConfiguration ->
          _homeState.update { it.copy(isLoading = false, configMessage = res.message) }
        is FeedLoadResult.Error ->
          _homeState.update { it.copy(isLoading = false, errorMessage = res.message) }
      }
    }
  }

  fun loadSubscriptionsFeed() {
    viewModelScope.launch {
      _subsState.update { it.copy(isLoading = true, errorMessage = null, configMessage = null) }
      when (val res = youTubeRepository.loadSubscriptionsFeed()) {
        is FeedLoadResult.Success -> {
          val (channels, videos) = res.data
          _subsState.update {
            it.copy(channels = channels, videos = videos, isLoading = false)
          }
          if (videos.isNotEmpty() && preferences.value.newVideoNotificationsEnabled) {
            val latest = videos.first()
            database.notificationDao().insertAllIgnore(
              videos.take(4).map { v ->
                NotificationEntity(
                  id = "sub_${v.id}",
                  videoId = v.id,
                  channelName = v.channelTitle,
                  channelAvatarUrl = v.channelAvatarUrl,
                  title = v.title,
                  thumbnailUrl = v.thumbnailUrl,
                  type = "NEW_VIDEO",
                )
              }
            )
            container.notificationHelper.showNewVideoNotification(
              latest.channelTitle,
              latest.title,
              latest.id,
            )
          }
        }
        is FeedLoadResult.RequiresConfiguration ->
          _subsState.update { it.copy(isLoading = false, configMessage = res.message) }
        is FeedLoadResult.Error ->
          _subsState.update { it.copy(isLoading = false, errorMessage = res.message) }
      }
    }
  }

  fun selectSubscriptionChannel(channelId: String?) {
    _subsState.update { it.copy(selectedChannelId = channelId) }
  }

  fun loadShortsFeed() {
    viewModelScope.launch {
      _shortsState.update { it.copy(isLoading = true, errorMessage = null, configMessage = null) }
      when (val res = youTubeRepository.loadShortsFeed()) {
        is FeedLoadResult.Success ->
          _shortsState.update { it.copy(videos = res.data, isLoading = false) }
        is FeedLoadResult.RequiresConfiguration ->
          _shortsState.update { it.copy(isLoading = false, configMessage = res.message) }
        is FeedLoadResult.Error ->
          _shortsState.update { it.copy(isLoading = false, errorMessage = res.message) }
      }
    }
  }

  fun loadMusicFeed() {
    viewModelScope.launch {
      _musicState.update { it.copy(isLoading = true, errorMessage = null, configMessage = null) }
      when (val res = youTubeRepository.loadMusicFeed()) {
        is FeedLoadResult.Success ->
          _musicState.update { it.copy(videos = res.data, isLoading = false) }
        is FeedLoadResult.RequiresConfiguration ->
          _musicState.update { it.copy(isLoading = false, configMessage = res.message) }
        is FeedLoadResult.Error ->
          _musicState.update { it.copy(isLoading = false, errorMessage = res.message) }
      }
    }
  }

  // --- Search actions ---
  fun updateSearchQuery(q: String) {
    _searchState.update { it.copy(query = q) }
  }

  fun selectSearchFilter(filter: String) {
    _searchState.update { it.copy(filter = filter) }
    val q = _searchState.value.query.trim()
    if (q.isNotEmpty()) executeSearch(q)
  }

  fun executeSearch(query: String = _searchState.value.query) {
    val clean = query.trim()
    if (clean.isEmpty()) return
    _searchState.update {
      it.copy(query = clean, isSearching = true, errorMessage = null, configMessage = null)
    }
    viewModelScope.launch {
      database.searchHistoryDao().upsert(SearchHistoryEntity(query = clean))
      when (val res = youTubeRepository.searchVideos(clean, _searchState.value.filter)) {
        is FeedLoadResult.Success ->
          _searchState.update { it.copy(results = res.data, isSearching = false) }
        is FeedLoadResult.RequiresConfiguration ->
          _searchState.update { it.copy(isSearching = false, configMessage = res.message) }
        is FeedLoadResult.Error ->
          _searchState.update { it.copy(isSearching = false, errorMessage = res.message) }
      }
    }
  }

  fun removeSearchHistory(query: String) {
    viewModelScope.launch { database.searchHistoryDao().delete(query) }
  }

  // --- Player actions ---
  fun playVideo(video: VideoItem, upNext: List<VideoItem> = _homeState.value.videos) {
    val localUri = video.streamUrl
    if (!localUri.isNullOrBlank()) {
      exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(localUri)))
      exoPlayer.prepare()
      exoPlayer.playWhenReady = true
    } else {
      exoPlayer.stop()
      exoPlayer.clearMediaItems()
    }

    _playerState.update {
      it.copy(
        activeVideo = video,
        localMediaUri = localUri,
        isExpanded = true,
        isFullscreen = false,
        isPlaying = true,
        currentPositionMs = 0L,
        upNextQueue = upNext.filter { item -> item.id != video.id }.take(12),
      )
    }

    viewModelScope.launch {
      database.watchHistoryDao().upsert(
        WatchHistoryEntity(
          videoId = video.id,
          title = video.title,
          channelName = video.channelTitle,
          thumbnailUrl = video.thumbnailUrl,
          durationText = video.durationText,
          positionMillis = 0L,
        )
      )
      loadComments(video.id)
    }
  }

  fun playDownloadedMedia(item: DownloadedMediaEntity) {
    if (item.mediaUri.isBlank()) {
      showStatus("This item has no local media file yet.")
      return
    }
    val video =
      VideoItem(
        id = item.videoId,
        title = item.title,
        channelId = "local",
        channelTitle = item.channelName,
        channelAvatarUrl = "",
        thumbnailUrl = item.thumbnailUrl,
        durationText = item.durationText,
        durationSeconds = 0,
        viewCountText = "Offline • ${item.formatLabel}",
        publishedAtText = "Saved in File Manager",
        description = "Location: ${item.relativeFolder}/${item.fileName}",
        likeCountText = "",
        commentCountText = "",
        isShort = item.isShort,
        isMusic = item.isAudioOnly,
        streamUrl = item.mediaUri,
      )
    playVideo(video, emptyList())
  }

  fun collapsePlayer() {
    _playerState.update { it.copy(isExpanded = false, isFullscreen = false) }
  }

  fun expandPlayer() {
    _playerState.update { it.copy(isExpanded = true) }
  }

  fun toggleFullscreen() {
    _playerState.update { it.copy(isFullscreen = !it.isFullscreen) }
  }

  fun closePlayer() {
    exoPlayer.stop()
    exoPlayer.clearMediaItems()
    _playerState.update {
      it.copy(activeVideo = null, localMediaUri = null, isExpanded = false, isFullscreen = false)
    }
  }

  fun togglePlayPause() {
    if (_playerState.value.localMediaUri != null) {
      if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    } else {
      _playerState.update { it.copy(isPlaying = !it.isPlaying) }
    }
  }

  fun seekTo(positionMs: Long) {
    if (_playerState.value.localMediaUri != null) {
      exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
    }
    _playerState.update { it.copy(currentPositionMs = positionMs.coerceAtLeast(0L)) }
  }

  fun seekBySeconds(deltaSeconds: Int) {
    if (_playerState.value.localMediaUri != null) {
      val target = (exoPlayer.currentPosition + deltaSeconds * 1000L).coerceAtLeast(0L)
      exoPlayer.seekTo(target)
      _playerState.update { it.copy(currentPositionMs = target) }
    }
  }

  fun setPlaybackSpeed(speed: Float) {
    exoPlayer.setPlaybackSpeed(speed)
    _playerState.update { it.copy(playbackSpeed = speed) }
  }

  fun setPlayerQuality(quality: VideoQuality) {
    _playerState.update { it.copy(selectedQuality = quality) }
  }

  fun toggleCaptions() {
    _playerState.update { it.copy(captionsEnabled = !it.captionsEnabled) }
  }

  // --- Comments & Social ---
  fun loadComments(videoId: String, order: String = _playerState.value.commentsSortOrder) {
    viewModelScope.launch {
      _playerState.update {
        it.copy(isCommentsLoading = true, commentsSortOrder = order, commentsMessage = null)
      }
      when (val res = youTubeRepository.loadComments(videoId, order)) {
        is FeedLoadResult.Success ->
          _playerState.update { it.copy(comments = res.data, isCommentsLoading = false) }
        is FeedLoadResult.RequiresConfiguration ->
          _playerState.update { it.copy(isCommentsLoading = false, commentsMessage = res.message) }
        is FeedLoadResult.Error ->
          _playerState.update { it.copy(isCommentsLoading = false, commentsMessage = res.message) }
      }
    }
  }

  fun postComment(videoId: String, text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      youTubeRepository
        .postComment(videoId, clean)
        .onSuccess { posted ->
          _playerState.update { it.copy(comments = listOf(posted) + it.comments) }
          showStatus("Comment posted")
        }
        .onFailure { err -> showStatus(err.message ?: "Unable to post comment") }
    }
  }

  fun toggleLike(videoId: String) {
    val currentlyLiked = videoId in _playerState.value.likedVideoIds
    val nextRating = if (currentlyLiked) "none" else "like"
    viewModelScope.launch {
      youTubeRepository
        .rateVideo(videoId, nextRating)
        .onSuccess {
          _playerState.update { state ->
            val liked =
              if (currentlyLiked) state.likedVideoIds - videoId
              else state.likedVideoIds + videoId
            state.copy(likedVideoIds = liked, dislikedVideoIds = state.dislikedVideoIds - videoId)
          }
        }
        .onFailure { err -> showStatus(err.message ?: "Sign in to like videos") }
    }
  }

  fun toggleDislike(videoId: String) {
    val currentlyDisliked = videoId in _playerState.value.dislikedVideoIds
    val nextRating = if (currentlyDisliked) "none" else "dislike"
    viewModelScope.launch {
      youTubeRepository
        .rateVideo(videoId, nextRating)
        .onSuccess {
          _playerState.update { state ->
            val disliked =
              if (currentlyDisliked) state.dislikedVideoIds - videoId
              else state.dislikedVideoIds + videoId
            state.copy(dislikedVideoIds = disliked, likedVideoIds = state.likedVideoIds - videoId)
          }
        }
        .onFailure { err -> showStatus(err.message ?: "Sign in to rate videos") }
    }
  }

  fun subscribeChannel(channelId: String) {
    viewModelScope.launch {
      youTubeRepository
        .subscribeToChannel(channelId)
        .onSuccess {
          _playerState.update { it.copy(subscribedChannelIds = it.subscribedChannelIds + channelId) }
          showStatus("Subscribed")
          loadSubscriptionsFeed()
        }
        .onFailure { err -> showStatus(err.message ?: "Sign in to subscribe") }
    }
  }

  // --- Downloads ---
  fun startVideoDownload(video: VideoItem, quality: VideoQuality, rememberQuality: Boolean) {
    viewModelScope.launch {
      if (rememberQuality) {
        preferencesRepository.setDefaultVideoQuality(quality)
        preferencesRepository.setRememberDownloadQuality(true)
      }
      downloadManager.enqueueVideoDownload(video, quality)
      showStatus("Download started (${quality.badge})")
    }
  }

  fun startFlacAudioDownload(video: VideoItem) {
    downloadManager.enqueueFlacAudioDownload(video)
    showStatus("FLAC Lossless audio download started")
  }

  fun startDirectUrlDownload(
    title: String,
    url: String,
    quality: VideoQuality,
    asFlacAudio: Boolean,
  ) {
    if (url.isBlank()) {
      showStatus("Enter a valid stream URL")
      return
    }
    downloadManager.enqueueDirectMediaDownload(title, url.trim(), quality, asFlacAudio)
    showStatus(
      if (asFlacAudio) "Downloading FLAC audio to File Manager..."
      else "Downloading ${quality.badge} video to File Manager..."
    )
  }

  fun cancelDownload(id: String) = downloadManager.cancelDownload(id)
  fun deleteDownload(id: String) = downloadManager.deleteDownload(id)

  // --- Notifications & Settings ---
  fun markNotificationsRead() {
    viewModelScope.launch { database.notificationDao().markAllRead() }
  }

  fun clearNotifications() {
    viewModelScope.launch { database.notificationDao().clearAll() }
  }

  fun triggerNotificationCheck() {
    loadSubscriptionsFeed()
    showStatus("Checking subscribed channels for new videos...")
  }

  fun setRememberDownloadQuality(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setRememberDownloadQuality(enabled) }
  }

  fun setDefaultVideoQuality(quality: VideoQuality) {
    viewModelScope.launch { preferencesRepository.setDefaultVideoQuality(quality) }
  }

  fun setWifiOnlyDownloads(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setWifiOnlyDownloads(enabled) }
  }

  fun setAutoplayNext(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setAutoplayNext(enabled) }
  }

  fun setDoubleTapSeekSeconds(seconds: Int) {
    viewModelScope.launch { preferencesRepository.setDoubleTapSeekSeconds(seconds) }
  }

  fun setNewVideoNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setNewVideoNotificationsEnabled(enabled) }
  }

  fun setDarkThemeEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setDarkThemeEnabled(enabled) }
  }

  fun showStatus(msg: String) {
    _statusMessage.value = msg
  }

  fun clearStatus() {
    _statusMessage.value = null
  }

  override fun onCleared() {
    exoPlayer.release()
    super.onCleared()
  }

  companion object {
    fun factory(application: Application): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
          MainViewModel(application) as T
      }
  }
}
