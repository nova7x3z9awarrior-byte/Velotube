package com.example.data.auth

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface TokenStore {
  fun saveSession(session: StoredSession)
  fun loadSession(): StoredSession?
  fun clearSession()
}

class EncryptedTokenStore(
  context: Context,
  private val cipher: TokenCipher,
  private val json: Json = Json { ignoreUnknownKeys = true },
) : TokenStore {

  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun saveSession(session: StoredSession) {
    val encryptedAccess = cipher.encrypt(session.accessToken)
    val encryptedRefresh = session.refreshToken?.let { cipher.encrypt(it) }
    val accountJson = session.account?.let { cipher.encrypt(json.encodeToString(it)) }

    prefs
      .edit()
      .putString(KEY_ACCESS_TOKEN, encryptedAccess)
      .apply {
        if (encryptedRefresh != null) {
          putString(KEY_REFRESH_TOKEN, encryptedRefresh)
        } else {
          remove(KEY_REFRESH_TOKEN)
        }
        if (accountJson != null) {
          putString(KEY_ACCOUNT, accountJson)
        } else {
          remove(KEY_ACCOUNT)
        }
      }
      .putLong(KEY_EXPIRES_AT, session.expiresAtMillis)
      .putString(KEY_TOKEN_TYPE, session.tokenType)
      .putString(KEY_SCOPES, json.encodeToString(session.grantedScopes))
      .apply()
  }

  override fun loadSession(): StoredSession? {
    val encryptedAccess = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
    val accessToken = cipher.decrypt(encryptedAccess) ?: return null
    if (accessToken.isBlank()) return null

    val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)?.let { cipher.decrypt(it) }
    val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
    val tokenType = prefs.getString(KEY_TOKEN_TYPE, "Bearer") ?: "Bearer"
    val scopesRaw = prefs.getString(KEY_SCOPES, null)
    val scopes =
      scopesRaw?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
        ?: emptyList()
    val account =
      prefs
        .getString(KEY_ACCOUNT, null)
        ?.let { cipher.decrypt(it) }
        ?.let { runCatching { json.decodeFromString<YouTubeAccount>(it) }.getOrNull() }

    return StoredSession(
      accessToken = accessToken,
      refreshToken = refreshToken,
      expiresAtMillis = expiresAt,
      tokenType = tokenType,
      grantedScopes = scopes,
      account = account,
    )
  }

  override fun clearSession() {
    prefs.edit().clear().apply()
  }

  private companion object {
    const val PREFS_NAME = "velotube_encrypted_auth_prefs"
    const val KEY_ACCESS_TOKEN = "enc_access_token"
    const val KEY_REFRESH_TOKEN = "enc_refresh_token"
    const val KEY_EXPIRES_AT = "expires_at_millis"
    const val KEY_TOKEN_TYPE = "token_type"
    const val KEY_SCOPES = "granted_scopes"
    const val KEY_ACCOUNT = "enc_account_profile"
  }
}
