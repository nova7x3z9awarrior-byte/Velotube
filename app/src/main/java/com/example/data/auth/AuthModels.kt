package com.example.data.auth

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class YouTubeAccount(
  val channelId: String,
  val title: String,
  val handle: String,
  val avatarUrl: String,
  val subscriberCountFormatted: String,
  val grantedScopes: List<String>,
)

@Immutable
data class StoredSession(
  val accessToken: String,
  val refreshToken: String?,
  val expiresAtMillis: Long,
  val tokenType: String,
  val grantedScopes: List<String>,
  val account: YouTubeAccount?,
)

sealed class AuthError(val title: String, val message: String, val isRecoverable: Boolean = true) {
  class NetworkFailure(
    detail: String = "Unable to reach Google authentication servers. Check your internet connection."
  ) : AuthError("Network Error", detail)

  class InvalidOAuthConfig(
    detail: String =
      "Google TV OAuth Client ID or required client secret is missing or invalid. Configure YOUTUBE_OAUTH_CLIENT_ID and YOUTUBE_OAUTH_CLIENT_SECRET for a 'TVs and Limited Input devices' client in the build environment."
  ) : AuthError("Invalid OAuth Configuration", detail, isRecoverable = false)

  class UnsupportedAuthorizationGrant(
    detail: String =
      "This Google OAuth client does not support the Device Authorization Grant (urn:ietf:params:oauth:grant-type:device_code). Google restricts Device Flow to 'TVs and Limited Input devices' clients; for standard Android OAuth clients, use Authorization Code Flow with PKCE via Custom Tabs."
  ) : AuthError("Unsupported Authorization Grant", detail, isRecoverable = false)

  class InvalidDeviceCode(
    detail: String = "The device authorization code is invalid or no longer recognized."
  ) : AuthError("Invalid Device Code", detail)

  class AuthorizationPending(
    detail: String = "Waiting for you to finish signing in and approving access in your browser."
  ) : AuthError("Authorization Pending", detail)

  class UserDeniedPermission(
    detail: String = "You declined permission to access your YouTube account."
  ) : AuthError("Access Denied", detail)

  class ExpiredAuthorizationCode(
    detail: String = "The authorization code expired before approval. Request a new code to sign in."
  ) : AuthError("Authorization Code Expired", detail)

  class TokenExchangeFailure(
    detail: String = "Could not complete token exchange with Google authorization server."
  ) : AuthError("Token Exchange Failed", detail)

  class RefreshTokenFailure(
    detail: String = "Unable to refresh your session token. Please sign in again."
  ) : AuthError("Session Refresh Failed", detail)

  class RevokedCredentials(
    detail: String = "Your Google authorization was revoked or expired. Please sign in again."
  ) : AuthError("Credentials Revoked", detail)

  class ApiPermissionError(
    detail: String = "Authenticated token lacks required YouTube Data API v3 channel permissions."
  ) : AuthError("API Permission Error", detail)
}

sealed interface AuthState {
  data object SignedOut : AuthState

  data object RequestingAuthorization : AuthState

  @Immutable
  data class WaitingForUserAuthorization(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val verificationUrlComplete: String?,
    val expiresAtMillis: Long,
    val intervalSeconds: Int,
    val remainingSeconds: Int,
    val isSlowDownAdjusted: Boolean = false,
    val lastStatusNote: String? = null,
  ) : AuthState

  @Immutable
  data class AuthorizationSuccessful(val account: YouTubeAccount) : AuthState

  @Immutable
  data class RefreshingSession(val previousAccount: YouTubeAccount?) : AuthState

  @Immutable
  data class AuthenticationExpired(val reason: String, val canRetryRefresh: Boolean) : AuthState

  @Immutable
  data class AuthenticationFailed(val error: AuthError) : AuthState

  data object SigningOut : AuthState
}
