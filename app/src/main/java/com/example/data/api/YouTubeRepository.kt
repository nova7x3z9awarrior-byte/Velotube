package com.example.data.api

import com.example.BuildConfig
import com.example.data.auth.YouTubeAuthRepository
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

sealed interface FeedLoadResult<out T> {
  data class Success<T>(val data: T) : FeedLoadResult<T>
  data class RequiresConfiguration(val message: String) : FeedLoadResult<Nothing>
  data class Error(val message: String) : FeedLoadResult<Nothing>
}

class YouTubeRepository(
  private val api: YouTubeDataApi,
  private val authRepository: YouTubeAuthRepository,
) {

  private fun configuredApiKey(): String? =
    BuildConfig.YOUTUBE_API_KEY.trim().takeIf {
      it.isNotEmpty() && !it.startsWith("YOUR_")
    }

  private suspend fun resolveAuthOrKey(): Pair<String?, String?> {
    val bearer = authRepository.getValidAccessToken().getOrNull()?.let { "Bearer $it" }
    val apiKey = if (bearer == null) configuredApiKey() else null
    return bearer to apiKey
  }

  suspend fun loadHomeFeed(categoryFilter: String = "All"): FeedLoadResult<List<VideoItem>> {
    val (bearer, apiKey) = resolveAuthOrKey()
    if (bearer == null && apiKey == null) {
      return FeedLoadResult.RequiresConfiguration(
        "Sign in with your YouTube account or set YOUTUBE_API_KEY in AI Studio Secrets to load live recommendations."
      )
    }

    return try {
      val collected = mutableListOf<VideoItem>()

      // If signed in and on "All" or "New to you", weave in subscription uploads + liked recommendations
      if (bearer != null && (categoryFilter == "All" || categoryFilter == "New to you")) {
        val subsResult = loadSubscriptionsInternal(bearer)
        val topChannels = subsResult.take(6).mapNotNull { it.uploadsPlaylistId }
        val subVideos = coroutineScope {
          topChannels
            .map { playlistId ->
              async {
                val resp = api.getPlaylistItems(authorization = bearer, playlistId = playlistId, maxResults = 3)
                if (resp.isSuccessful) {
                  resp.body()?.items?.mapNotNull { it.contentDetails?.videoId ?: it.snippet.resourceId?.videoId }
                    ?: emptyList()
                } else {
                  emptyList()
                }
              }
            }
            .awaitAll()
            .flatten()
            .distinct()
            .take(15)
        }

        if (subVideos.isNotEmpty()) {
          val detailsResp = api.getVideosByIds(authorization = bearer, ids = subVideos.joinToString(","))
          if (detailsResp.isSuccessful) {
            collected += detailsResp.body()?.items.orEmpty().map { it.toVideoItem() }
          }
        }
      }

      val categoryId =
        when (categoryFilter) {
          "Music" -> "10"
          "Gaming" -> "20"
          "Sports" -> "17"
          "Tech" -> "28"
          "News" -> "25"
          else -> null
        }

      val popularResp =
        api.getPopularVideos(
          authorization = bearer,
          apiKey = apiKey,
          videoCategoryId = categoryId,
          maxResults = 25,
        )

      if (popularResp.isSuccessful) {
        val popularItems = popularResp.body()?.items.orEmpty().map { it.toVideoItem() }
        val seenIds = collected.mapTo(HashSet()) { it.id }
        popularItems.forEach { if (seenIds.add(it.id)) collected += it }
        FeedLoadResult.Success(collected)
      } else if (collected.isNotEmpty()) {
        FeedLoadResult.Success(collected)
      } else {
        FeedLoadResult.Error("YouTube API returned HTTP ${popularResp.code()} while loading feed.")
      }
    } catch (e: IOException) {
      FeedLoadResult.Error("Network error while loading YouTube feed: ${e.localizedMessage ?: "Offline"}")
    }
  }

  suspend fun loadSubscriptionsFeed():
    FeedLoadResult<Pair<List<SubscriptionChannel>, List<VideoItem>>> {
    val bearer =
      authRepository.getValidAccessToken().getOrNull()?.let { "Bearer $it" }
        ?: return FeedLoadResult.RequiresConfiguration(
          "Sign in with your YouTube account using Device Authorization to view your subscribed channels and their latest videos."
        )

    return try {
      val channels = loadSubscriptionsInternal(bearer)
      if (channels.isEmpty()) {
        return FeedLoadResult.Success(emptyList<SubscriptionChannel>() to emptyList())
      }

      val avatarMap = channels.associate { it.channelId to it.avatarUrl }
      val videoIds = coroutineScope {
        channels
          .take(15)
          .mapNotNull { it.uploadsPlaylistId }
          .map { playlistId ->
            async {
              val resp =
                api.getPlaylistItems(authorization = bearer, playlistId = playlistId, maxResults = 4)
              if (resp.isSuccessful) {
                resp.body()?.items?.mapNotNull {
                  it.contentDetails?.videoId ?: it.snippet.resourceId?.videoId
                } ?: emptyList()
              } else {
                emptyList()
              }
            }
          }
          .awaitAll()
          .flatten()
          .distinct()
          .take(35)
      }

      val videos =
        if (videoIds.isNotEmpty()) {
          val detailsResp =
            api.getVideosByIds(authorization = bearer, ids = videoIds.joinToString(","))
          if (detailsResp.isSuccessful) {
            detailsResp.body()?.items.orEmpty().map {
              it.toVideoItem(channelAvatar = avatarMap[it.snippet.channelId].orEmpty())
            }
          } else {
            emptyList()
          }
        } else {
          emptyList()
        }

      FeedLoadResult.Success(channels to videos)
    } catch (e: IOException) {
      FeedLoadResult.Error("Network error while loading subscriptions: ${e.localizedMessage ?: "Offline"}")
    }
  }

  private suspend fun loadSubscriptionsInternal(bearer: String): List<SubscriptionChannel> {
    val subResp = api.getMySubscriptions(authorization = bearer)
    if (!subResp.isSuccessful) return emptyList()
    val rawSubs = subResp.body()?.items.orEmpty()
    if (rawSubs.isEmpty()) return emptyList()

    val channelIds = rawSubs.mapNotNull { it.snippet.resourceId.channelId }.distinct()
    val uploadsByChannel = mutableMapOf<String, String?>()

    channelIds.chunked(40).forEach { chunk ->
      val chResp = api.getChannels(authorization = bearer, ids = chunk.joinToString(","))
      if (chResp.isSuccessful) {
        chResp.body()?.items.orEmpty().forEach { ch ->
          uploadsByChannel[ch.id] = ch.contentDetails?.relatedPlaylists?.uploads
        }
      }
    }

    return rawSubs.mapNotNull { item ->
      val chId = item.snippet.resourceId.channelId ?: return@mapNotNull null
      SubscriptionChannel(
        subscriptionId = item.id,
        channelId = chId,
        title = item.snippet.title,
        avatarUrl = item.snippet.thumbnails?.bestUrl().orEmpty(),
        uploadsPlaylistId = uploadsByChannel[chId],
      )
    }
  }

  suspend fun loadShortsFeed(): FeedLoadResult<List<VideoItem>> {
    val (bearer, apiKey) = resolveAuthOrKey()
    if (bearer == null && apiKey == null) {
      return FeedLoadResult.RequiresConfiguration(
        "Sign in with YouTube or set YOUTUBE_API_KEY in Secrets to stream YouTube Shorts."
      )
    }
    return try {
      val searchResp =
        api.search(
          authorization = bearer,
          apiKey = apiKey,
          query = "#shorts",
          type = "video",
          videoDuration = "short",
          order = "viewCount",
          maxResults = 25,
        )
      if (!searchResp.isSuccessful) {
        return FeedLoadResult.Error("Unable to fetch Shorts (HTTP ${searchResp.code()}).")
      }
      val ids = searchResp.body()?.items.orEmpty().mapNotNull { it.id.videoId }.distinct()
      if (ids.isEmpty()) return FeedLoadResult.Success(emptyList())

      val details = api.getVideosByIds(authorization = bearer, apiKey = apiKey, ids = ids.joinToString(","))
      if (details.isSuccessful) {
        val shorts =
          details.body()?.items.orEmpty().map { it.toVideoItem(forceShort = true) }.filter {
            it.durationSeconds in 1..90 || it.title.contains("short", ignoreCase = true)
          }
        FeedLoadResult.Success(shorts.ifEmpty { details.body()?.items.orEmpty().map { it.toVideoItem(forceShort = true) } })
      } else {
        FeedLoadResult.Error("Unable to load Shorts details (HTTP ${details.code()}).")
      }
    } catch (e: IOException) {
      FeedLoadResult.Error("Network error loading Shorts: ${e.localizedMessage ?: "Offline"}")
    }
  }

  suspend fun loadMusicFeed(): FeedLoadResult<List<VideoItem>> {
    val (bearer, apiKey) = resolveAuthOrKey()
    if (bearer == null && apiKey == null) {
      return FeedLoadResult.RequiresConfiguration(
        "Sign in with YouTube or set YOUTUBE_API_KEY in Secrets to browse YouTube Music."
      )
    }
    return try {
      val resp =
        api.getPopularVideos(
          authorization = bearer,
          apiKey = apiKey,
          videoCategoryId = "10",
          maxResults = 30,
        )
      if (resp.isSuccessful) {
        val tracks = resp.body()?.items.orEmpty().map { it.toVideoItem(forceMusic = true) }
        FeedLoadResult.Success(tracks)
      } else {
        FeedLoadResult.Error("Unable to load YouTube Music (HTTP ${resp.code()}).")
      }
    } catch (e: IOException) {
      FeedLoadResult.Error("Network error loading Music: ${e.localizedMessage ?: "Offline"}")
    }
  }

  suspend fun searchVideos(query: String, filter: String): FeedLoadResult<List<VideoItem>> {
    val (bearer, apiKey) = resolveAuthOrKey()
    if (bearer == null && apiKey == null) {
      return FeedLoadResult.RequiresConfiguration(
        "Sign in with YouTube or set YOUTUBE_API_KEY in Secrets to search YouTube."
      )
    }
    return try {
      val duration = if (filter == "Shorts") "short" else null
      val categoryId = if (filter == "Music") "10" else null
      val effectiveQuery = if (filter == "Shorts" && !query.contains("#shorts")) "$query #shorts" else query

      val resp =
        api.search(
          authorization = bearer,
          apiKey = apiKey,
          query = effectiveQuery,
          type = "video",
          videoCategoryId = categoryId,
          videoDuration = duration,
          maxResults = 25,
        )
      if (!resp.isSuccessful) {
        return FeedLoadResult.Error("Search failed (HTTP ${resp.code()}).")
      }
      val ids = resp.body()?.items.orEmpty().mapNotNull { it.id.videoId }.distinct()
      if (ids.isEmpty()) return FeedLoadResult.Success(emptyList())

      val details = api.getVideosByIds(authorization = bearer, apiKey = apiKey, ids = ids.joinToString(","))
      if (details.isSuccessful) {
        val items =
          details.body()?.items.orEmpty().map {
            it.toVideoItem(forceShort = filter == "Shorts", forceMusic = filter == "Music")
          }
        FeedLoadResult.Success(items)
      } else {
        FeedLoadResult.Error("Unable to load search video details (HTTP ${details.code()}).")
      }
    } catch (e: IOException) {
      FeedLoadResult.Error("Network error during search: ${e.localizedMessage ?: "Offline"}")
    }
  }

  suspend fun loadComments(videoId: String, sortOrder: String = "relevance"): FeedLoadResult<List<CommentItem>> {
    val (bearer, apiKey) = resolveAuthOrKey()
    if (bearer == null && apiKey == null) {
      return FeedLoadResult.RequiresConfiguration("Sign in or configure YOUTUBE_API_KEY to view comments.")
    }
    return try {
      val resp =
        api.getCommentThreads(
          authorization = bearer,
          apiKey = apiKey,
          videoId = videoId,
          order = sortOrder,
        )
      if (resp.isSuccessful) {
        val list =
          resp.body()?.items.orEmpty().map { thread ->
            val top = thread.snippet.topLevelComment.snippet
            CommentItem(
              id = thread.id,
              authorName = top.authorDisplayName,
              authorAvatarUrl = top.authorProfileImageUrl,
              text = top.textOriginal.ifBlank { top.textDisplay },
              likeCount = top.likeCount,
              publishedAtText = formatRelativeTime(top.publishedAt),
              replyCount = thread.snippet.totalReplyCount,
            )
          }
        FeedLoadResult.Success(list)
      } else {
        FeedLoadResult.Error("Comments unavailable (HTTP ${resp.code()}).")
      }
    } catch (e: IOException) {
      FeedLoadResult.Error("Network error loading comments.")
    }
  }

  suspend fun postComment(videoId: String, text: String): Result<CommentItem> {
    val token =
      authRepository.getValidAccessToken().getOrElse {
        return Result.failure(IllegalStateException("Sign in to post a comment."))
      }
    return try {
      val resp =
        api.postCommentThread(
          authorization = "Bearer $token",
          body =
            YtCommentInsertBody(
              YtCommentInsertSnippet(
                videoId = videoId,
                topLevelComment = YtTopLevelCommentInput(YtTextOriginalInput(text)),
              )
            ),
        )
      if (resp.isSuccessful) {
        val thread = resp.body()!!
        val top = thread.snippet.topLevelComment.snippet
        Result.success(
          CommentItem(
            id = thread.id,
            authorName = top.authorDisplayName,
            authorAvatarUrl = top.authorProfileImageUrl,
            text = top.textOriginal.ifBlank { text },
            likeCount = 0,
            publishedAtText = "Just now",
            replyCount = 0,
          )
        )
      } else {
        Result.failure(IllegalStateException("Could not post comment (HTTP ${resp.code()})."))
      }
    } catch (e: IOException) {
      Result.failure(e)
    }
  }

  suspend fun rateVideo(videoId: String, rating: String): Result<Unit> {
    val token =
      authRepository.getValidAccessToken().getOrElse {
        return Result.failure(IllegalStateException("Sign in to rate videos."))
      }
    return try {
      val resp = api.rateVideo("Bearer $token", videoId, rating)
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(IllegalStateException("Rating failed (HTTP ${resp.code()})."))
    } catch (e: IOException) {
      Result.failure(e)
    }
  }

  suspend fun subscribeToChannel(channelId: String): Result<String> {
    val token =
      authRepository.getValidAccessToken().getOrElse {
        return Result.failure(IllegalStateException("Sign in to subscribe to channels."))
      }
    return try {
      val resp =
        api.subscribe(
          authorization = "Bearer $token",
          body = YtSubscriptionInsertBody(YtSubscriptionInsertSnippet(YtChannelResourceId(channelId = channelId))),
        )
      if (resp.isSuccessful && resp.body() != null) {
        Result.success(resp.body()!!.id)
      } else {
        Result.failure(IllegalStateException("Subscribe failed (HTTP ${resp.code()})."))
      }
    } catch (e: IOException) {
      Result.failure(e)
    }
  }

  private fun YtVideoItem.toVideoItem(
    channelAvatar: String = "",
    forceShort: Boolean = false,
    forceMusic: Boolean = false,
  ): VideoItem {
    val secs = parseIsoDurationSeconds(contentDetails?.duration)
    val isShortVideo = forceShort || (secs in 1..60 && snippet.categoryId != "10")
    val isMusicVideo = forceMusic || snippet.categoryId == "10"
    return VideoItem(
      id = id,
      title = snippet.title,
      channelId = snippet.channelId,
      channelTitle = snippet.channelTitle,
      channelAvatarUrl = channelAvatar,
      thumbnailUrl = snippet.thumbnails?.bestUrl().orEmpty(),
      durationText = formatDuration(secs),
      durationSeconds = secs,
      viewCountText = formatCompactNumber(statistics?.viewCount, suffix = " views"),
      publishedAtText = formatRelativeTime(snippet.publishedAt),
      description = snippet.description,
      likeCountText = formatCompactNumber(statistics?.likeCount, suffix = ""),
      commentCountText = formatCompactNumber(statistics?.commentCount, suffix = ""),
      isShort = isShortVideo,
      isMusic = isMusicVideo,
    )
  }

  companion object {
    fun parseIsoDurationSeconds(iso: String?): Int {
      if (iso.isNullOrBlank()) return 0
      return runCatching { Duration.parse(iso).seconds.toInt().coerceAtLeast(0) }.getOrDefault(0)
    }

    fun formatDuration(totalSeconds: Int): String {
      if (totalSeconds <= 0) return "LIVE"
      val h = totalSeconds / 3600
      val m = (totalSeconds % 3600) / 60
      val s = totalSeconds % 60
      return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
      } else {
        String.format("%d:%02d", m, s)
      }
    }

    fun formatCompactNumber(raw: String?, suffix: String): String {
      val count = raw?.toLongOrNull() ?: return if (suffix.isEmpty()) "0" else "0$suffix"
      val formatted =
        when {
          count >= 1_000_000_000 -> String.format("%.1fB", count / 1_000_000_000.0)
          count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
          count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
          else -> count.toString()
        }
      return "$formatted$suffix"
    }

    fun formatRelativeTime(isoTimestamp: String): String {
      if (isoTimestamp.isBlank()) return ""
      return runCatching {
          val then = Instant.parse(isoTimestamp)
          val now = Instant.now()
          val days = ChronoUnit.DAYS.between(then, now)
          when {
            days >= 365 -> "${days / 365}y ago"
            days >= 30 -> "${days / 30}mo ago"
            days >= 7 -> "${days / 7}w ago"
            days >= 1 -> "${days}d ago"
            else -> {
              val hours = ChronoUnit.HOURS.between(then, now).coerceAtLeast(1)
              "${hours}h ago"
            }
          }
        }
        .getOrDefault("")
    }
  }
}
