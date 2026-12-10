package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.auth.AuthError
import com.example.data.auth.AuthState
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.YouTubeRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthDeviceSignInSheet(
  authState: AuthState,
  onStartSignIn: () -> Unit,
  onCancelSignIn: () -> Unit,
  onRetryRefresh: () -> Unit,
  onSignOut: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    AuthDeviceSignInContent(
      authState = authState,
      onStartSignIn = onStartSignIn,
      onCancelSignIn = onCancelSignIn,
      onRetryRefresh = onRetryRefresh,
      onSignOut = onSignOut,
      onClose = onDismiss,
    )
  }
}

@Composable
fun AuthDeviceSignInContent(
  authState: AuthState,
  onStartSignIn: () -> Unit,
  onCancelSignIn: () -> Unit,
  onRetryRefresh: () -> Unit,
  onSignOut: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var copiedNotice by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp)
        .padding(bottom = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    when (authState) {
      is AuthState.SignedOut -> {
        Box(
          modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp))
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_velotube_banner_1796943407973),
            contentDescription = "VeloTube Banner",
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
          )
          Row(
            modifier = Modifier.align(Alignment.CenterStart).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Tv,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = "YouTube Device Sign-In",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Google OAuth 2.0 Device Flow",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
          text =
            "Sign in securely using Google's official Device Authorization flow (no embedded WebView login). Your access & refresh tokens are encrypted locally via Android Keystore.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
          onClick = onStartSignIn,
          colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_start_sign_in_button"),
        ) {
          Text("Sign in with Google Device Code", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }

      is AuthState.RequestingAuthorization -> {
        Spacer(modifier = Modifier.height(16.dp))
        CircularProgressIndicator(color = YouTubeRed, modifier = Modifier.testTag("auth_loading"))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "Requesting authorization code...",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Contacting oauth2.googleapis.com/device/code",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(onClick = onCancelSignIn, modifier = Modifier.testTag("auth_cancel_button")) {
          Text("Cancel")
        }
      }

      is AuthState.WaitingForUserAuthorization -> {
        Text(
          text = "Authorize on Google",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "1. Open the verification URL below in your browser.\n2. Enter this code and approve YouTube access.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "VERIFICATION CODE",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              letterSpacing = 1.5.sp,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = authState.userCode,
              style = MaterialTheme.typography.headlineMedium,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 3.sp,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("auth_user_code"),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = authState.verificationUrl,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.testTag("auth_verification_url"),
            )
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
              progress = {
                (authState.remainingSeconds.toFloat() / 600f).coerceIn(0f, 1f)
              },
              modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
              color = YouTubeRed,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text =
                "Expires in ${formatSeconds(authState.remainingSeconds)} • Polling every ${authState.intervalSeconds}s" +
                  if (authState.isSlowDownAdjusted) " (slow_down)" else "",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            authState.lastStatusNote?.let { note ->
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText("YouTube Code", authState.userCode))
              copiedNotice = true
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("auth_copy_code_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (copiedNotice) "Copied!" else "Copy Code")
          }

          Button(
            onClick = {
              val urlToOpen = authState.verificationUrlComplete ?: authState.verificationUrl
              runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlToOpen)))
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
            modifier = Modifier.weight(1f).height(48.dp).testTag("auth_open_browser_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.OpenInNew,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open Browser", color = Color.White)
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(
          onClick = onCancelSignIn,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auth_cancel_button"),
        ) {
          Text("Cancel Sign-In")
        }
      }

      is AuthState.AuthorizationSuccessful -> {
        val account = authState.account
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (account.avatarUrl.isNotBlank()) {
              AsyncImage(
                model = account.avatarUrl,
                contentDescription = account.title,
                modifier = Modifier.size(56.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
              )
            } else {
              Box(
                modifier = Modifier.size(56.dp).clip(CircleShape).background(YouTubeRed),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = account.title.take(1).uppercase(),
                  color = Color.White,
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = account.title,
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag("auth_account_name"),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                  imageVector = Icons.Filled.CheckCircle,
                  contentDescription = "Signed In",
                  tint = EmeraldSuccess,
                  modifier = Modifier.size(18.dp),
                )
              }
              Text(
                text = "${account.handle} • ${account.subscriberCountFormatted}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Security,
              contentDescription = null,
              tint = EmeraldSuccess,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "Signed In • Keystore AES-256 Encrypted Session",
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text = "Scopes: ${account.grantedScopes.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.weight(1f).height(48.dp).testTag("auth_sign_out_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Sign Out")
          }
          Button(
            onClick = onClose,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Text("Done", color = MaterialTheme.colorScheme.onSurface)
          }
        }
      }

      is AuthState.RefreshingSession -> {
        Spacer(modifier = Modifier.height(16.dp))
        CircularProgressIndicator(color = YouTubeRed)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "Refreshing YouTube session...",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        authState.previousAccount?.let {
          Text(
            text = "Account: ${it.title}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      is AuthState.AuthenticationExpired -> {
        Icon(
          imageVector = Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Session Expired",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = authState.reason,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          if (authState.canRetryRefresh) {
            OutlinedButton(onClick = onRetryRefresh) {
              Icon(Icons.Filled.Refresh, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Retry Refresh")
            }
          }
          Button(
            onClick = onStartSignIn,
            colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
          ) {
            Text("Sign In Again", color = Color.White)
          }
        }
      }

      is AuthState.AuthenticationFailed -> {
        val err = authState.error
        Icon(
          imageVector = Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = err.title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.testTag("auth_error_title"),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = err.message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("auth_error_message"),
        )
        if (err is AuthError.InvalidOAuthConfig || err is AuthError.UnsupportedAuthorizationGrant) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text =
                "Technical Requirement: Google Device Authorization (https://oauth2.googleapis.com/device/code) requires an OAuth 2.0 Client ID of type 'TVs and Limited Input devices' configured in AI Studio Secrets as YOUTUBE_OAUTH_CLIENT_ID. Standard Android/Web client IDs do not support the device_code grant (use Authorization Code + PKCE via Custom Tabs for those).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
          onClick = onStartSignIn,
          colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auth_retry_button"),
        ) {
          Text("Try Again", color = Color.White)
        }
      }

      is AuthState.SigningOut -> {
        Spacer(modifier = Modifier.height(16.dp))
        CircularProgressIndicator(color = YouTubeRed)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "Signing out and revoking tokens...",
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}

private fun formatSeconds(total: Int): String {
  val m = total / 60
  val s = total % 60
  return String.format("%d:%02d", m, s)
}
