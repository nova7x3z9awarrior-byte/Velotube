package com.example.di

import android.content.Context
import com.example.data.api.YouTubeDataApi
import com.example.data.api.YouTubeRepository
import com.example.data.auth.AndroidKeystoreTokenCipher
import com.example.data.auth.EncryptedTokenStore
import com.example.data.auth.OkHttpGoogleDeviceAuthService
import com.example.data.auth.OkHttpYouTubeChannelVerifier
import com.example.data.auth.YouTubeAuthRepository
import com.example.data.download.MediaDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.notifications.NotificationHelper
import com.example.data.preferences.AppPreferencesRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AppContainer(context: Context) {

  private val appContext = context.applicationContext

  val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .build()

  val database: AppDatabase = AppDatabase.build(appContext)

  val preferencesRepository: AppPreferencesRepository = AppPreferencesRepository(appContext)

  val notificationHelper: NotificationHelper =
    NotificationHelper(appContext).apply { ensureChannels() }

  private val tokenCipher = AndroidKeystoreTokenCipher()
  private val tokenStore = EncryptedTokenStore(appContext, tokenCipher)
  private val deviceAuthService = OkHttpGoogleDeviceAuthService(okHttpClient, moshi)
  private val channelVerifier = OkHttpYouTubeChannelVerifier(okHttpClient, moshi)

  val authRepository: YouTubeAuthRepository =
    YouTubeAuthRepository(
      authService = deviceAuthService,
      channelVerifier = channelVerifier,
      tokenStore = tokenStore,
      onClearCachedUserData = {
        database.notificationDao().clearAll()
        database.watchHistoryDao().clearAll()
      },
    )

  private val retrofit: Retrofit =
    Retrofit.Builder()
      .baseUrl("https://www.googleapis.com/youtube/v3/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()

  val youTubeDataApi: YouTubeDataApi = retrofit.create(YouTubeDataApi::class.java)

  val youTubeRepository: YouTubeRepository = YouTubeRepository(youTubeDataApi, authRepository)

  val downloadManager: MediaDownloadManager =
    MediaDownloadManager(
      context = appContext,
      dao = database.downloadedMediaDao(),
      okHttpClient = okHttpClient,
      notificationHelper = notificationHelper,
    )
}
