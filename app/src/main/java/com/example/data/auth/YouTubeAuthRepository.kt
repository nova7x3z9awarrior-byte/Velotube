package com.example.data.auth

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface ChannelVerificationResult {
  data class Verified(val account: YouTubeAccount) : ChannelVerificationResult
  data class Failed(val error: AuthError) : ChannelVerificationResult
}

interface YouTubeChannelVerifier {
  suspend fun fetchAuthenticatedAccount(
    accessToken: String,
    grantedScopes: List<String>,
  ): ChannelVerificationResult
}

@JsonClass(generateAdapter = true)
internal data class ChannelsMineResponse(
  @Json(name = "items") val items: List<ChannelMineItem> = emptyList()
)

@JsonClass(generateAdapter = true)
internal data class ChannelMineItem(
  @Json(name = "id") val id: String,
  @Json(name = "snippet") val snippet: ChannelMineSnippet,
  @Json(name = "statistics") val statistics: ChannelMineStats? = null,
)

@JsonClass(generateAdapter = true)
internal data class ChannelMineSnippet(
  @Json(name = "title") val title: String,
  @Json(name = "customUrl") val customUrl: String? = null,
  @Json(name = "thumbnails") val thumbnails: ChannelMineThumbnails? = null,
)

@JsonClass(generateAdapter = true)
internal data class ChannelMineThumbnails(
  @Json(name = "high") val high: ThumbnailUrl? = null,
  @Json(name = "medium") val medium: ThumbnailUrl? = null,
  @Json(name = "default") val defaultThumb: ThumbnailUrl? = null,
)

@JsonClass(generateAdapter = true)
internal data class ThumbnailUrl(@Json(name = "url") val url: String)

@JsonClass(generateAdapter = true)
internal data class ChannelMineStats(
  @Json(name = "subscriberCount") val subscriberCount: String? = null,
  @Json(name = "hiddenSubscriberCount") val hiddenSubscriberCount: Boolean = false,
)

class OkHttpYouTubeChannelVerifier(
  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .build(),
  moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) : YouTubeChannelVerifier {

  private val adapter = moshi.adapter(ChannelsMineResponse::class.java)

  override suspend fun fetchAuthenticatedAccount(
    accessToken: String,
    grantedScopes: List<String>,
  ): ChannelVerificationResult =
    withContext(Dispatchers.IO) {
      val request =
        Request.Builder()
          .url("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true")
          .header("Authorization", "Bearer $accessToken")
          .get()
          .build()

      try {
        okHttpClient.newCall(request).execute().use { response ->
          val body = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            val parsed = adapter.fromJson(body)
            val channel = parsed?.items?.firstOrNull()
            if (channel == null) {
              return@withContext ChannelVerificationResult.Verified(
                YouTubeAccount(
                  channelId = "google-account",
                  title = "YouTube User",
                  handle = "@youtube",
                  avatarUrl = "",
                  subscriberCountFormatted = "No channel created",
                  grantedScopes = grantedScopes,
                )
              )
            }
            val thumb =
              channel.snippet.thumbnails?.high?.url
                ?: channel.snippet.thumbnails?.medium?.url
                ?: channel.snippet.thumbnails?.defaultThumb?.url
                ?: ""
            val subs =
              if (channel.statistics?.hiddenSubscriberCount == true) {
                "Subscribers hidden"
              } else {
                formatSubCount(channel.statistics?.subscriberCount)
              }
            return@withContext ChannelVerificationResult.Verified(
              YouTubeAccount(
                channelId = channel.id,
                title = channel.snippet.title,
                handle = channel.snippet.customUrl ?: "@${channel.id.take(10)}",
                avatarUrl = thumb,
                subscriberCountFormatted = subs,
                grantedScopes = grantedScopes,
              )
            )
          }

          val error =
            when (response.code) {
              401 ->
                AuthError.RevokedCredentials(
                  "Access token was rejected by YouTube Data API v3 (401 Unauthorized)."
                )
              403 ->
                AuthError.ApiPermissionError(
                  "YouTube Data API v3 returned 403 Forbidden. Ensure the YouTube Data API v3 is enabled in your Google Cloud project and the user approved YouTube scopes."
                )
              else ->
                AuthError.TokenExchangeFailure(
                  "Failed to verify YouTube channel profile (HTTP ${response.code})."
                )
            }
          ChannelVerificationResult.Failed(error)
        }
      } catch (e: IOException) {
        ChannelVerificationResult.Failed(
          AuthError.NetworkFailure(
            "Unable to load YouTube channel info: ${e.localizedMessage ?: "Network failure"}"
          )
        )
      }
    }

  private fun formatSubCount(raw: String?): String {
    val count = raw?.toLongOrNull() ?: return "0 subscribers"
    return when {
      count >= 1_000_000 -> String.format("%.1fM subscribers", count / 1_000_000.0)
      count >= 1_000 -> String.format("%.1fK subscribers", count / 1_000.0)
      else -> "$count subscribers"
    }
  }
}

class YouTubeAuthRepository(
  private val authService: GoogleDeviceAuthService,
  private val channelVerifier: YouTubeChannelVerifier,
  private val tokenStore: TokenStore,
  private val clientConfigProvider: () -> OAuthClientConfig = { OAuthClientConfig.fromBuildConfig() },
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
  private val onClearCachedUserData: suspend () -> Unit = {},
) {

  private val _authState = MutableStateFlow<AuthState>(AuthState.SignedOut)
  val authState: StateFlow<AuthState> = _authState.asStateFlow()

  private val tokenMutex = Mutex()
  private var pollingJob: Job? = null
  private var countdownJob: Job? = null

  suspend fun restoreSession() {
    val session = tokenStore.loadSession()
    if (session == null) {
      _authState.value = AuthState.SignedOut
      return
    }

    val now = clockMillis()
    if (now + EXPIRY_SKEW_MILLIS < session.expiresAtMillis) {
      val cachedAccount = session.account
      if (cachedAccount != null) {
        _authState.value = AuthState.AuthorizationSuccessful(cachedAccount)
        // Refresh channel metadata silently in background if needed, preserving signed-in state
        when (val verified = channelVerifier.fetchAuthenticatedAccount(session.accessToken, session.grantedScopes)) {
          is ChannelVerificationResult.Verified -> {
            tokenStore.saveSession(session.copy(account = verified.account))
            _authState.value = AuthState.AuthorizationSuccessful(verified.account)
          }
          is ChannelVerificationResult.Failed -> {
            if (verified.error is AuthError.RevokedCredentials) {
              handleSessionRefreshOrExpiry(session)
            }
          }
        }
      } else {
        when (val verified = channelVerifier.fetchAuthenticatedAccount(session.accessToken, session.grantedScopes)) {
          is ChannelVerificationResult.Verified -> {
            tokenStore.saveSession(session.copy(account = verified.account))
            _authState.value = AuthState.AuthorizationSuccessful(verified.account)
          }
          is ChannelVerificationResult.Failed -> {
            _authState.value = AuthState.AuthenticationFailed(verified.error)
          }
        }
      }
    } else {
      handleSessionRefreshOrExpiry(session)
    }
  }

  fun startSignIn() {
    cancelPollingJobs()
    val config = clientConfigProvider()
    if (!config.isConfigured) {
      _authState.value = AuthState.AuthenticationFailed(AuthError.InvalidOAuthConfig())
      return
    }

    _authState.value = AuthState.RequestingAuthorization
    pollingJob =
      scope.launch {
        when (val response = authService.requestDeviceCode(config)) {
          is DeviceCodeApiResult.Failure -> {
            _authState.value = AuthState.AuthenticationFailed(response.error)
          }
          is DeviceCodeApiResult.Success -> {
            val device = response.data
            val expiresAt = clockMillis() + (device.expiresIn.coerceAtLeast(30) * 1000L)
            val initialInterval = device.interval.coerceAtLeast(5)
            _authState.value =
              AuthState.WaitingForUserAuthorization(
                deviceCode = device.deviceCode,
                userCode = device.userCode,
                verificationUrl = device.verificationUrl,
                verificationUrlComplete = device.verificationUrlComplete,
                expiresAtMillis = expiresAt,
                intervalSeconds = initialInterval,
                remainingSeconds = device.expiresIn.coerceAtLeast(0),
              )
            startCountdown(expiresAt)
            pollForToken(config, device.deviceCode, expiresAt, initialInterval)
          }
        }
      }
  }

  private fun startCountdown(expiresAtMillis: Long) {
    countdownJob?.cancel()
    countdownJob =
      scope.launch {
        while (isActive) {
          val current = _authState.value
          if (current !is AuthState.WaitingForUserAuthorization) break
          val remaining = ((expiresAtMillis - clockMillis()) / 1000L).toInt().coerceAtLeast(0)
          _authState.value = current.copy(remainingSeconds = remaining)
          if (remaining <= 0) break
          delay(1000L)
        }
      }
  }

  private suspend fun pollForToken(
    config: OAuthClientConfig,
    deviceCode: String,
    expiresAtMillis: Long,
    initialIntervalSeconds: Int,
  ) {
    var intervalSeconds = initialIntervalSeconds
    var transientNetworkFailures = 0

    while (scope.isActive) {
      val currentState = _authState.value
      if (currentState !is AuthState.WaitingForUserAuthorization) return

      if (clockMillis() >= expiresAtMillis) {
        countdownJob?.cancel()
        _authState.value = AuthState.AuthenticationFailed(AuthError.ExpiredAuthorizationCode())
        return
      }

      delay(intervalSeconds * 1000L)

      if (_authState.value !is AuthState.WaitingForUserAuthorization) return

      when (val pollResult = authService.pollDeviceToken(config, deviceCode)) {
        is TokenApiResult.Pending -> {
          transientNetworkFailures = 0
          val latest = _authState.value
          if (latest is AuthState.WaitingForUserAuthorization) {
            _authState.value = latest.copy(lastStatusNote = "Waiting for Google confirmation...")
          }
        }
        is TokenApiResult.SlowDown -> {
          transientNetworkFailures = 0
          intervalSeconds += 5
          val latest = _authState.value
          if (latest is AuthState.WaitingForUserAuthorization) {
            _authState.value =
              latest.copy(
                intervalSeconds = intervalSeconds,
                isSlowDownAdjusted = true,
                lastStatusNote = "Polling interval adjusted to ${intervalSeconds}s",
              )
          }
        }
        is TokenApiResult.Failure -> {
          if (pollResult.error is AuthError.NetworkFailure && transientNetworkFailures < 3) {
            transientNetworkFailures++
            val latest = _authState.value
            if (latest is AuthState.WaitingForUserAuthorization) {
              _authState.value =
                latest.copy(
                  lastStatusNote =
                    "Temporary network error (retry $transientNetworkFailures/3)..."
                )
            }
          } else {
            countdownJob?.cancel()
            _authState.value = AuthState.AuthenticationFailed(pollResult.error)
            return
          }
        }
        is TokenApiResult.Success -> {
          countdownJob?.cancel()
          completeAuthentication(pollResult.data, existingRefreshToken = null)
          return
        }
      }
    }
  }

  private suspend fun completeAuthentication(
    token: TokenResponse,
    existingRefreshToken: String?,
  ) {
    if (!token.tokenType.equals("Bearer", ignoreCase = true) || token.accessToken.isBlank()) {
      _authState.value =
        AuthState.AuthenticationFailed(
          AuthError.TokenExchangeFailure("Invalid token type or empty access token returned.")
        )
      return
    }

    val scopes =
      token.scope
        ?.split(" ")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?: listOf("https://www.googleapis.com/auth/youtube")

    when (val verification = channelVerifier.fetchAuthenticatedAccount(token.accessToken, scopes)) {
      is ChannelVerificationResult.Failed -> {
        _authState.value = AuthState.AuthenticationFailed(verification.error)
      }
      is ChannelVerificationResult.Verified -> {
        val expiresAtMillis = clockMillis() + (token.expiresIn * 1000L)
        val session =
          StoredSession(
            accessToken = token.accessToken,
            refreshToken = token.refreshToken ?: existingRefreshToken,
            expiresAtMillis = expiresAtMillis,
            tokenType = token.tokenType,
            grantedScopes = scopes,
            account = verification.account,
          )
        tokenStore.saveSession(session)
        _authState.value = AuthState.AuthorizationSuccessful(verification.account)
      }
    }
  }

  suspend fun getValidAccessToken(): Result<String> =
    tokenMutex.withLock {
      val session =
        tokenStore.loadSession()
          ?: return Result.failure(IllegalStateException("Not signed in to YouTube."))

      if (clockMillis() + EXPIRY_SKEW_MILLIS < session.expiresAtMillis) {
        return Result.success(session.accessToken)
      }

      val refreshed = handleSessionRefreshOrExpiry(session)
      return if (refreshed != null) {
        Result.success(refreshed.accessToken)
      } else {
        Result.failure(IllegalStateException("YouTube authentication expired. Please sign in again."))
      }
    }

  private suspend fun handleSessionRefreshOrExpiry(session: StoredSession): StoredSession? {
    val refreshToken = session.refreshToken
    if (refreshToken.isNullOrBlank()) {
      tokenStore.clearSession()
      _authState.value =
        AuthState.AuthenticationExpired(
          reason =
            "Access token expired and Google did not issue a refresh token for this session. Please sign in again.",
          canRetryRefresh = false,
        )
      return null
    }

    val config = clientConfigProvider()
    if (!config.isConfigured) {
      _authState.value = AuthState.AuthenticationFailed(AuthError.InvalidOAuthConfig())
      return null
    }

    _authState.value = AuthState.RefreshingSession(session.account)
    return when (val refreshResult = authService.refreshAccessToken(config, refreshToken)) {
      is TokenApiResult.Success -> {
        val token = refreshResult.data
        val scopes =
          token.scope
            ?.split(" ")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: session.grantedScopes
        val expiresAt = clockMillis() + (token.expiresIn * 1000L)
        val updatedAccount =
          when (val verify = channelVerifier.fetchAuthenticatedAccount(token.accessToken, scopes)) {
            is ChannelVerificationResult.Verified -> verify.account
            is ChannelVerificationResult.Failed -> session.account
          }
        val newSession =
          StoredSession(
            accessToken = token.accessToken,
            refreshToken = token.refreshToken ?: refreshToken,
            expiresAtMillis = expiresAt,
            tokenType = token.tokenType,
            grantedScopes = scopes,
            account = updatedAccount,
          )
        tokenStore.saveSession(newSession)
        if (updatedAccount != null) {
          _authState.value = AuthState.AuthorizationSuccessful(updatedAccount)
        } else {
          _authState.value =
            AuthState.AuthenticationFailed(
              AuthError.ApiPermissionError("Refreshed token could not access YouTube channel.")
            )
        }
        newSession
      }
      is TokenApiResult.Failure -> {
        if (refreshResult.error is AuthError.RevokedCredentials) {
          tokenStore.clearSession()
          _authState.value = AuthState.AuthenticationFailed(refreshResult.error)
        } else if (refreshResult.error is AuthError.NetworkFailure) {
          _authState.value =
            AuthState.AuthenticationExpired(
              reason = refreshResult.error.message,
              canRetryRefresh = true,
            )
        } else {
          tokenStore.clearSession()
          _authState.value = AuthState.AuthenticationFailed(refreshResult.error)
        }
        null
      }
      TokenApiResult.Pending,
      TokenApiResult.SlowDown -> {
        _authState.value =
          AuthState.AuthenticationExpired(
            reason = "Unexpected response while refreshing token.",
            canRetryRefresh = true,
          )
        null
      }
    }
  }

  suspend fun retryRefresh() {
    val session = tokenStore.loadSession()
    if (session == null) {
      startSignIn()
      return
    }
    handleSessionRefreshOrExpiry(session)
  }

  fun cancelSignIn() {
    cancelPollingJobs()
    if (_authState.value is AuthState.RequestingAuthorization ||
      _authState.value is AuthState.WaitingForUserAuthorization
    ) {
      _authState.value = AuthState.SignedOut
    }
  }

  suspend fun signOut() {
    cancelPollingJobs()
    _authState.value = AuthState.SigningOut
    val session = tokenStore.loadSession()
    val tokenToRevoke = session?.refreshToken ?: session?.accessToken
    if (!tokenToRevoke.isNullOrBlank()) {
      authService.revokeToken(tokenToRevoke)
    }
    tokenStore.clearSession()
    onClearCachedUserData()
    _authState.value = AuthState.SignedOut
  }

  private fun cancelPollingJobs() {
    pollingJob?.cancel()
    pollingJob = null
    countdownJob?.cancel()
    countdownJob = null
  }

  private companion object {
    const val EXPIRY_SKEW_MILLIS = 60_000L
  }
}
