package com.example.data.auth

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

data class OAuthClientConfig(
  val clientId: String,
  val clientSecret: String?,
  val scopes: List<String> = listOf("https://www.googleapis.com/auth/youtube"),
) {
  val isConfigured: Boolean
    get() =
      clientId.isNotBlank() &&
        !clientId.startsWith("YOUR_") &&
        clientId.contains(".apps.googleusercontent.com") &&
        !clientSecret.isNullOrBlank()

  companion object {
    fun fromBuildConfig(): OAuthClientConfig =
      OAuthClientConfig(
        clientId = BuildConfig.YOUTUBE_OAUTH_CLIENT_ID.trim(),
        clientSecret =
          BuildConfig.YOUTUBE_OAUTH_CLIENT_SECRET.trim().takeIf {
            it.isNotEmpty() && !it.startsWith("YOUR_")
          },
      )
  }
}

@JsonClass(generateAdapter = true)
data class DeviceCodeResponse(
  @Json(name = "device_code") val deviceCode: String,
  @Json(name = "user_code") val userCode: String,
  @Json(name = "verification_url") val verificationUrl: String,
  @Json(name = "verification_url_complete") val verificationUrlComplete: String? = null,
  @Json(name = "expires_in") val expiresIn: Int,
  @Json(name = "interval") val interval: Int = 5,
)

@JsonClass(generateAdapter = true)
data class TokenResponse(
  @Json(name = "access_token") val accessToken: String,
  @Json(name = "expires_in") val expiresIn: Long,
  @Json(name = "token_type") val tokenType: String,
  @Json(name = "scope") val scope: String? = null,
  @Json(name = "refresh_token") val refreshToken: String? = null,
)

@JsonClass(generateAdapter = true)
data class GoogleOAuthErrorPayload(
  @Json(name = "error") val error: String? = null,
  @Json(name = "error_description") val errorDescription: String? = null,
)

sealed interface DeviceCodeApiResult {
  data class Success(val data: DeviceCodeResponse) : DeviceCodeApiResult
  data class Failure(val error: AuthError) : DeviceCodeApiResult
}

sealed interface TokenApiResult {
  data class Success(val data: TokenResponse) : TokenApiResult
  data object Pending : TokenApiResult
  data object SlowDown : TokenApiResult
  data class Failure(val error: AuthError) : TokenApiResult
}

interface GoogleDeviceAuthService {
  suspend fun requestDeviceCode(config: OAuthClientConfig): DeviceCodeApiResult

  suspend fun pollDeviceToken(config: OAuthClientConfig, deviceCode: String): TokenApiResult

  suspend fun refreshAccessToken(config: OAuthClientConfig, refreshToken: String): TokenApiResult

  suspend fun revokeToken(token: String): Boolean
}

class OkHttpGoogleDeviceAuthService(
  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .build(),
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) : GoogleDeviceAuthService {

  private val deviceCodeAdapter = moshi.adapter(DeviceCodeResponse::class.java)
  private val tokenAdapter = moshi.adapter(TokenResponse::class.java)
  private val errorAdapter = moshi.adapter(GoogleOAuthErrorPayload::class.java)

  override suspend fun requestDeviceCode(config: OAuthClientConfig): DeviceCodeApiResult =
    withContext(Dispatchers.IO) {
      val form =
        FormBody.Builder()
          .add("client_id", config.clientId)
          .add("scope", config.scopes.joinToString(" "))
          .build()

      val request = Request.Builder().url(DEVICE_CODE_ENDPOINT).post(form).build()

      try {
        okHttpClient.newCall(request).execute().use { response ->
          val bodyText = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            val parsed = deviceCodeAdapter.fromJson(bodyText)
            if (parsed == null || parsed.deviceCode.isBlank() || parsed.userCode.isBlank()) {
              return@withContext DeviceCodeApiResult.Failure(
                AuthError.TokenExchangeFailure("Malformed device code response from Google.")
              )
            }
            return@withContext DeviceCodeApiResult.Success(parsed)
          }

          val err = parseOAuthError(bodyText)
          DeviceCodeApiResult.Failure(mapDeviceCodeHttpError(response.code, err))
        }
      } catch (e: IOException) {
        DeviceCodeApiResult.Failure(
          AuthError.NetworkFailure(
            "Unable to contact Google Device Authorization endpoint: ${e.localizedMessage ?: "No connection"}"
          )
        )
      }
    }

  override suspend fun pollDeviceToken(
    config: OAuthClientConfig,
    deviceCode: String,
  ): TokenApiResult =
    withContext(Dispatchers.IO) {
      val formBuilder =
        FormBody.Builder()
          .add("client_id", config.clientId)
          .add("device_code", deviceCode)
          .add("grant_type", DEVICE_GRANT_TYPE)
      // Google requires client_secret when polling the TV / limited-input device token endpoint.
      formBuilder.add("client_secret", requireNotNull(config.clientSecret))
      executeTokenRequest(formBuilder.build(), isRefresh = false)
    }

  override suspend fun refreshAccessToken(
    config: OAuthClientConfig,
    refreshToken: String,
  ): TokenApiResult =
    withContext(Dispatchers.IO) {
      val formBuilder =
        FormBody.Builder()
          .add("client_id", config.clientId)
          .add("refresh_token", refreshToken)
          .add("grant_type", "refresh_token")
      // The TV OAuth client secret is also required for its refresh-token request.
      formBuilder.add("client_secret", requireNotNull(config.clientSecret))
      executeTokenRequest(formBuilder.build(), isRefresh = true)
    }

  override suspend fun revokeToken(token: String): Boolean =
    withContext(Dispatchers.IO) {
      val form = FormBody.Builder().add("token", token).build()
      val request = Request.Builder().url(REVOKE_ENDPOINT).post(form).build()
      runCatching { okHttpClient.newCall(request).execute().use { it.isSuccessful } }
        .getOrDefault(false)
    }

  private fun executeTokenRequest(form: FormBody, isRefresh: Boolean): TokenApiResult {
    val request = Request.Builder().url(TOKEN_ENDPOINT).post(form).build()
    return try {
      okHttpClient.newCall(request).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (response.isSuccessful) {
          val parsed = tokenAdapter.fromJson(bodyText)
          if (parsed == null || parsed.accessToken.isBlank() || parsed.expiresIn <= 0L) {
            return TokenApiResult.Failure(
              if (isRefresh) {
                AuthError.RefreshTokenFailure("Received incomplete token response while refreshing.")
              } else {
                AuthError.TokenExchangeFailure("Received incomplete token response from Google.")
              }
            )
          }
          return TokenApiResult.Success(parsed)
        }

        val payload = parseOAuthError(bodyText)
        mapTokenHttpError(response.code, payload, isRefresh)
      }
    } catch (e: IOException) {
      TokenApiResult.Failure(
        AuthError.NetworkFailure(
          "Network error during token request: ${e.localizedMessage ?: "Connection lost"}"
        )
      )
    }
  }

  private fun parseOAuthError(body: String): GoogleOAuthErrorPayload? =
    runCatching { errorAdapter.fromJson(body) }.getOrNull()

  private fun mapDeviceCodeHttpError(httpCode: Int, payload: GoogleOAuthErrorPayload?): AuthError {
    val code = payload?.error.orEmpty()
    val desc = payload?.errorDescription
    return when (code) {
      "invalid_client" ->
        AuthError.InvalidOAuthConfig(
          desc ?: "Google rejected the OAuth Client ID (invalid_client)."
        )
      "unauthorized_client",
      "unsupported_grant_type" ->
        AuthError.UnsupportedAuthorizationGrant(
          desc
            ?: "This OAuth client type does not support Device Authorization Grant. Create a 'TVs and Limited Input devices' client in Google Cloud Console, or use Authorization Code + PKCE for Android clients."
        )
      "invalid_scope" ->
        AuthError.ApiPermissionError(
          desc ?: "Requested YouTube scope is not permitted for this OAuth client."
        )
      else ->
        AuthError.TokenExchangeFailure(
          desc ?: "Authorization request failed (HTTP $httpCode ${code.ifBlank { "error" }})."
        )
    }
  }

  private fun mapTokenHttpError(
    httpCode: Int,
    payload: GoogleOAuthErrorPayload?,
    isRefresh: Boolean,
  ): TokenApiResult {
    val code = payload?.error.orEmpty()
    val desc = payload?.errorDescription
    return when (code) {
      "authorization_pending" -> TokenApiResult.Pending
      "slow_down" -> TokenApiResult.SlowDown
      "access_denied" ->
        TokenApiResult.Failure(
          AuthError.UserDeniedPermission(
            desc ?: "Access was denied by the user on the Google consent screen."
          )
        )
      "expired_token" ->
        TokenApiResult.Failure(
          AuthError.ExpiredAuthorizationCode(
            desc ?: "The device authorization code has expired. Start sign-in again."
          )
        )
      "invalid_client" ->
        TokenApiResult.Failure(
          AuthError.InvalidOAuthConfig(
            desc ?: "Google rejected the OAuth Client ID or secret (invalid_client)."
          )
        )
      "unauthorized_client",
      "unsupported_grant_type" ->
        TokenApiResult.Failure(
          AuthError.UnsupportedAuthorizationGrant(
            desc
              ?: "Device authorization grant is not enabled for this OAuth client. Use a 'TVs and Limited Input devices' client."
          )
        )
      "invalid_grant" ->
        TokenApiResult.Failure(
          if (isRefresh) {
            AuthError.RevokedCredentials(
              desc ?: "Refresh token is expired or revoked. Please sign in again."
            )
          } else {
            AuthError.InvalidDeviceCode(
              desc ?: "The device code is invalid, already used, or expired."
            )
          }
        )
      else ->
        TokenApiResult.Failure(
          if (isRefresh) {
            AuthError.RefreshTokenFailure(
              desc ?: "Failed to refresh session (HTTP $httpCode $code)."
            )
          } else {
            AuthError.TokenExchangeFailure(
              desc ?: "Token exchange failed (HTTP $httpCode $code)."
            )
          }
        )
    }
  }

  private companion object {
    const val DEVICE_CODE_ENDPOINT = "https://oauth2.googleapis.com/device/code"
    const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
    const val DEVICE_GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"
  }
}
