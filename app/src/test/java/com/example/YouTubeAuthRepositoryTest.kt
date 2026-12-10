package com.example

import android.content.SharedPreferences
import com.example.data.auth.AuthError
import com.example.data.auth.AuthState
import com.example.data.auth.ChannelVerificationResult
import com.example.data.auth.DeviceCodeApiResult
import com.example.data.auth.DeviceCodeResponse
import com.example.data.auth.GoogleDeviceAuthService
import com.example.data.auth.OAuthClientConfig
import com.example.data.auth.StoredSession
import com.example.data.auth.TokenApiResult
import com.example.data.auth.TokenCipher
import com.example.data.auth.TokenResponse
import com.example.data.auth.TokenStore
import com.example.data.auth.YouTubeAccount
import com.example.data.auth.YouTubeAuthRepository
import com.example.data.auth.YouTubeChannelVerifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YouTubeAuthRepositoryTest {

  private class FakeXorCipher : TokenCipher {
    override fun encrypt(plaintext: String): String =
      "ENC:" + plaintext.toByteArray().joinToString(",") { (it.toInt() xor 0x5A).toString() }

    override fun decrypt(ciphertext: String): String? {
      if (!ciphertext.startsWith("ENC:")) return null
      val bytes =
        ciphertext
          .removePrefix("ENC:")
          .split(",")
          .filter { it.isNotEmpty() }
          .map { (it.toInt() xor 0x5A).toByte() }
          .toByteArray()
      return String(bytes)
    }
  }

  private class InMemoryEncryptedTokenStore(private val cipher: TokenCipher) : TokenStore {
    val rawBackingMap = mutableMapOf<String, String>()
    private val json = Json { ignoreUnknownKeys = true }

    override fun saveSession(session: StoredSession) {
      rawBackingMap["enc_access_token"] = cipher.encrypt(session.accessToken)
      if (session.refreshToken != null) {
        rawBackingMap["enc_refresh_token"] = cipher.encrypt(session.refreshToken)
      } else {
        rawBackingMap.remove("enc_refresh_token")
      }
      rawBackingMap["expires_at"] = session.expiresAtMillis.toString()
      rawBackingMap["token_type"] = session.tokenType
      rawBackingMap["scopes"] = json.encodeToString(session.grantedScopes)
      if (session.account != null) {
        rawBackingMap["enc_account"] = cipher.encrypt(json.encodeToString(session.account))
      } else {
        rawBackingMap.remove("enc_account")
      }
    }

    override fun loadSession(): StoredSession? {
      val encAccess = rawBackingMap["enc_access_token"] ?: return null
      val access = cipher.decrypt(encAccess) ?: return null
      val refresh = rawBackingMap["enc_refresh_token"]?.let { cipher.decrypt(it) }
      val expiresAt = rawBackingMap["expires_at"]?.toLongOrNull() ?: 0L
      val tokenType = rawBackingMap["token_type"] ?: "Bearer"
      val scopes =
        rawBackingMap["scopes"]?.let { json.decodeFromString<List<String>>(it) } ?: emptyList()
      val account =
        rawBackingMap["enc_account"]
          ?.let { cipher.decrypt(it) }
          ?.let { json.decodeFromString<YouTubeAccount>(it) }
      return StoredSession(access, refresh, expiresAt, tokenType, scopes, account)
    }

    override fun clearSession() {
      rawBackingMap.clear()
    }
  }

  private class FakeDeviceAuthService : GoogleDeviceAuthService {
    var deviceCodeResult: DeviceCodeApiResult =
      DeviceCodeApiResult.Success(
        DeviceCodeResponse(
          deviceCode = "dev_code_123",
          userCode = "ABCD-EFGH",
          verificationUrl = "https://www.google.com/device",
          expiresIn = 600,
          interval = 5,
        )
      )
    val pollQueue = ArrayDeque<TokenApiResult>()
    var refreshResult: TokenApiResult =
      TokenApiResult.Success(
        TokenResponse(
          accessToken = "new_access_token",
          expiresIn = 3600L,
          tokenType = "Bearer",
          scope = "https://www.googleapis.com/auth/youtube",
          refreshToken = null,
        )
      )
    val revokedTokens = mutableListOf<String>()

    override suspend fun requestDeviceCode(config: OAuthClientConfig): DeviceCodeApiResult =
      deviceCodeResult

    override suspend fun pollDeviceToken(
      config: OAuthClientConfig,
      deviceCode: String,
    ): TokenApiResult =
      if (pollQueue.isNotEmpty()) pollQueue.removeFirst() else TokenApiResult.Pending

    override suspend fun refreshAccessToken(
      config: OAuthClientConfig,
      refreshToken: String,
    ): TokenApiResult = refreshResult

    override suspend fun revokeToken(token: String): Boolean {
      revokedTokens += token
      return true
    }
  }

  private class FakeChannelVerifier : YouTubeChannelVerifier {
    var result: ChannelVerificationResult =
      ChannelVerificationResult.Verified(
        YouTubeAccount(
          channelId = "UC123",
          title = "Test Creator",
          handle = "@testcreator",
          avatarUrl = "https://example.com/avatar.jpg",
          subscriberCountFormatted = "12.5K subscribers",
          grantedScopes = listOf("https://www.googleapis.com/auth/youtube"),
        )
      )

    override suspend fun fetchAuthenticatedAccount(
      accessToken: String,
      grantedScopes: List<String>,
    ): ChannelVerificationResult = result
  }

  private fun createRepo(
    scope: kotlinx.coroutines.test.TestScope,
    authService: FakeDeviceAuthService = FakeDeviceAuthService(),
    verifier: FakeChannelVerifier = FakeChannelVerifier(),
    config: OAuthClientConfig =
      OAuthClientConfig(
        clientId = "123456-tv.apps.googleusercontent.com",
        clientSecret = "tv_secret",
      ),
    clock: () -> Long = { 1_000_000L },
    onClearCache: () -> Unit = {},
  ): Pair<YouTubeAuthRepository, InMemoryEncryptedTokenStore> {
    val store = InMemoryEncryptedTokenStore(FakeXorCipher())
    val repo =
      YouTubeAuthRepository(
        authService = authService,
        channelVerifier = verifier,
        tokenStore = store,
        clientConfigProvider = { config },
        clockMillis = clock,
        scope = scope,
        onClearCachedUserData = { onClearCache() },
      )
    return repo to store
  }

  @Test
  fun `first time sign in transitions through device code and slow_down to signed in`() =
    runTest {
      val authService = FakeDeviceAuthService().apply {
        pollQueue.addLast(TokenApiResult.Pending)
        pollQueue.addLast(TokenApiResult.SlowDown)
        pollQueue.addLast(
          TokenApiResult.Success(
            TokenResponse(
              accessToken = "ya29.valid_token",
              expiresIn = 3600L,
              tokenType = "Bearer",
              scope = "https://www.googleapis.com/auth/youtube",
              refreshToken = "1//refresh_token",
            )
          )
        )
      }
      var now = 1_000_000L
      val (repo, store) = createRepo(this, authService, clock = { now })

      assertTrue(repo.authState.value is AuthState.SignedOut)

      repo.startSignIn()
      runCurrent()

      val waiting = repo.authState.value as AuthState.WaitingForUserAuthorization
      assertEquals("ABCD-EFGH", waiting.userCode)
      assertEquals("https://www.google.com/device", waiting.verificationUrl)
      assertEquals(5, waiting.intervalSeconds)

      // 1st poll: Pending
      now += 5_000L
      advanceTimeBy(5_001L)
      runCurrent()
      assertTrue(repo.authState.value is AuthState.WaitingForUserAuthorization)

      // 2nd poll: SlowDown increases interval to 10s
      now += 5_000L
      advanceTimeBy(5_001L)
      runCurrent()
      val slowed = repo.authState.value as AuthState.WaitingForUserAuthorization
      assertTrue(slowed.isSlowDownAdjusted)
      assertEquals(10, slowed.intervalSeconds)

      // 3rd poll after 10s: Success + YouTube channel verification
      now += 10_000L
      advanceTimeBy(10_001L)
      runCurrent()

      val success = repo.authState.value as AuthState.AuthorizationSuccessful
      assertEquals("Test Creator", success.account.title)

      // Verify tokens are encrypted and NOT stored in plaintext
      val rawStoredAccess = store.rawBackingMap["enc_access_token"]!!
      assertFalse(rawStoredAccess.contains("ya29.valid_token"))
      assertTrue(rawStoredAccess.startsWith("ENC:"))
      assertEquals("ya29.valid_token", store.loadSession()?.accessToken)
    }

  @Test
  fun `invalid oauth configuration and unsupported grant emit clear errors`() = runTest {
    val unconfigured =
      OAuthClientConfig(
        clientId = "YOUR_TV_OAUTH_CLIENT_ID.apps.googleusercontent.com",
        clientSecret = null,
      )
    val (repo1, _) = createRepo(this, config = unconfigured)
    repo1.startSignIn()
    val err1 = repo1.authState.value as AuthState.AuthenticationFailed
    assertTrue(err1.error is AuthError.InvalidOAuthConfig)

    val authService = FakeDeviceAuthService().apply {
      deviceCodeResult = DeviceCodeApiResult.Failure(AuthError.UnsupportedAuthorizationGrant())
    }
    val (repo2, _) = createRepo(this, authService = authService)
    repo2.startSignIn()
    runCurrent()
    val err2 = repo2.authState.value as AuthState.AuthenticationFailed
    assertTrue(err2.error is AuthError.UnsupportedAuthorizationGrant)
  }

  @Test
  fun `user denial, invalid device code, and cancellation behave properly`() = runTest {
    // Access denied
    val deniedService = FakeDeviceAuthService().apply {
      pollQueue.addLast(TokenApiResult.Failure(AuthError.UserDeniedPermission()))
    }
    val (repoDenied, _) = createRepo(this, authService = deniedService)
    repoDenied.startSignIn()
    runCurrent()
    advanceTimeBy(5_001L)
    runCurrent()
    assertTrue(
      (repoDenied.authState.value as AuthState.AuthenticationFailed).error is AuthError.UserDeniedPermission
    )

    // Invalid device code
    val invalidCodeService = FakeDeviceAuthService().apply {
      pollQueue.addLast(TokenApiResult.Failure(AuthError.InvalidDeviceCode()))
    }
    val (repoInvalid, _) = createRepo(this, authService = invalidCodeService)
    repoInvalid.startSignIn()
    runCurrent()
    advanceTimeBy(5_001L)
    runCurrent()
    assertTrue(
      (repoInvalid.authState.value as AuthState.AuthenticationFailed).error is AuthError.InvalidDeviceCode
    )

    // User cancellation
    val (repoCancel, _) = createRepo(this)
    repoCancel.startSignIn()
    runCurrent()
    assertTrue(repoCancel.authState.value is AuthState.WaitingForUserAuthorization)
    repoCancel.cancelSignIn()
    assertTrue(repoCancel.authState.value is AuthState.SignedOut)
  }

  @Test
  fun `authorization expiration and network disconnection are handled`() = runTest {
    val expiredService = FakeDeviceAuthService().apply {
      pollQueue.addLast(TokenApiResult.Failure(AuthError.ExpiredAuthorizationCode()))
    }
    val (repoExpired, _) = createRepo(this, authService = expiredService)
    repoExpired.startSignIn()
    runCurrent()
    advanceTimeBy(5_001L)
    runCurrent()
    assertTrue(
      (repoExpired.authState.value as AuthState.AuthenticationFailed).error is AuthError.ExpiredAuthorizationCode
    )

    // Network failures exhaust transient retries and report NetworkFailure
    val netService = FakeDeviceAuthService().apply {
      repeat(5) { pollQueue.addLast(TokenApiResult.Failure(AuthError.NetworkFailure())) }
    }
    val (repoNet, _) = createRepo(this, authService = netService)
    repoNet.startSignIn()
    runCurrent()
    repeat(4) {
      advanceTimeBy(5_001L)
      runCurrent()
    }
    assertTrue(
      (repoNet.authState.value as AuthState.AuthenticationFailed).error is AuthError.NetworkFailure
    )
  }

  @Test
  fun `access token expiration without refresh token and refresh token operation`() = runTest {
    val now = 2_000_000L
    val authService = FakeDeviceAuthService()
    val (repo, store) = createRepo(this, authService = authService, clock = { now })

    // Case A: Expired access token with NO refresh token -> AuthenticationExpired
    store.saveSession(
      StoredSession(
        accessToken = "expired_access",
        refreshToken = null,
        expiresAtMillis = now - 1000L,
        tokenType = "Bearer",
        grantedScopes = listOf("https://www.googleapis.com/auth/youtube"),
        account = null,
      )
    )
    repo.restoreSession()
    val expiredState = repo.authState.value as AuthState.AuthenticationExpired
    assertFalse(expiredState.canRetryRefresh)
    assertNull(store.loadSession())

    // Case B: Expired access token WITH refresh token -> refreshes cleanly
    store.saveSession(
      StoredSession(
        accessToken = "old_access",
        refreshToken = "1//valid_refresh",
        expiresAtMillis = now - 1000L,
        tokenType = "Bearer",
        grantedScopes = listOf("https://www.googleapis.com/auth/youtube"),
        account = null,
      )
    )
    repo.restoreSession()
    val refreshedState = repo.authState.value as AuthState.AuthorizationSuccessful
    assertEquals("Test Creator", refreshedState.account.title)
    assertEquals("new_access_token", store.loadSession()?.accessToken)
    assertEquals("1//valid_refresh", store.loadSession()?.refreshToken)
  }

  @Test
  fun `app restart preserves session and sign out revokes and clears credentials`() = runTest {
    val now = 5_000_000L
    val authService = FakeDeviceAuthService()
    var cacheCleared = false
    val (_, store1) =
      createRepo(this, authService = authService, clock = { now }, onClearCache = { cacheCleared = true })

    val account =
      YouTubeAccount(
        channelId = "UC123",
        title = "Test Creator",
        handle = "@testcreator",
        avatarUrl = "",
        subscriberCountFormatted = "12.5K subscribers",
        grantedScopes = listOf("https://www.googleapis.com/auth/youtube"),
      )
    store1.saveSession(
      StoredSession(
        accessToken = "persisted_access",
        refreshToken = "1//persisted_refresh",
        expiresAtMillis = now + 3_600_000L,
        tokenType = "Bearer",
        grantedScopes = account.grantedScopes,
        account = account,
      )
    )

    // Simulate app restart with new repository instance backed by same EncryptedTokenStore
    val repo2 =
      YouTubeAuthRepository(
        authService = authService,
        channelVerifier = FakeChannelVerifier(),
        tokenStore = store1,
        clientConfigProvider = {
          OAuthClientConfig("123456-tv.apps.googleusercontent.com", "tv_secret")
        },
        clockMillis = { now },
        scope = this,
        onClearCachedUserData = { cacheCleared = true },
      )
    repo2.restoreSession()
    assertTrue(repo2.authState.value is AuthState.AuthorizationSuccessful)

    // Sign out revokes token, clears storage & cache, returns to SignedOut
    repo2.signOut()
    assertTrue(repo2.authState.value is AuthState.SignedOut)
    assertTrue(authService.revokedTokens.contains("1//persisted_refresh"))
    assertNull(store1.loadSession())
    assertTrue(cacheCleared)

    // Reauthentication after sign out starts cleanly
    repo2.startSignIn()
    runCurrent()
    assertTrue(repo2.authState.value is AuthState.WaitingForUserAuthorization)
    repo2.cancelSignIn()
  }
}
