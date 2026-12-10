package com.example.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Immutable
@Entity(tableName = "downloaded_media")
data class DownloadedMediaEntity(
  @PrimaryKey val id: String,
  val videoId: String,
  val title: String,
  val channelName: String,
  val thumbnailUrl: String,
  val mediaUri: String,
  val fileName: String,
  val relativeFolder: String,
  val formatLabel: String,
  val isAudioOnly: Boolean,
  val isShort: Boolean,
  val durationText: String,
  val fileSizeBytes: Long,
  val status: String,
  val progressPercent: Int,
  val speedBytesPerSec: Long,
  val errorMessage: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Immutable
@Entity(tableName = "notifications")
data class NotificationEntity(
  @PrimaryKey val id: String,
  val videoId: String,
  val channelName: String,
  val channelAvatarUrl: String,
  val title: String,
  val thumbnailUrl: String,
  val type: String,
  val isRead: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Immutable
@Entity(tableName = "search_history")
data class SearchHistoryEntity(
  @PrimaryKey val query: String,
  val timestampMillis: Long = System.currentTimeMillis(),
)

@Immutable
@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
  @PrimaryKey val videoId: String,
  val title: String,
  val channelName: String,
  val thumbnailUrl: String,
  val durationText: String,
  val positionMillis: Long,
  val watchedAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface DownloadedMediaDao {
  @Query("SELECT * FROM downloaded_media ORDER BY createdAtMillis DESC")
  fun observeAll(): Flow<List<DownloadedMediaEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: DownloadedMediaEntity)

  @Query("SELECT * FROM downloaded_media WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): DownloadedMediaEntity?

  @Query("DELETE FROM downloaded_media WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface NotificationDao {
  @Query("SELECT * FROM notifications ORDER BY createdAtMillis DESC LIMIT 60")
  fun observeAll(): Flow<List<NotificationEntity>>

  @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
  fun observeUnreadCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAllIgnore(items: List<NotificationEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: NotificationEntity)

  @Query("UPDATE notifications SET isRead = 1")
  suspend fun markAllRead()

  @Query("DELETE FROM notifications")
  suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
  @Query("SELECT * FROM search_history ORDER BY timestampMillis DESC LIMIT 15")
  fun observeRecent(): Flow<List<SearchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE `query` = :query")
  suspend fun delete(query: String)

  @Query("DELETE FROM search_history")
  suspend fun clearAll()
}

@Dao
interface WatchHistoryDao {
  @Query("SELECT * FROM watch_history ORDER BY watchedAtMillis DESC LIMIT 50")
  fun observeAll(): Flow<List<WatchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: WatchHistoryEntity)

  @Query("DELETE FROM watch_history")
  suspend fun clearAll()
}

@Database(
  entities =
    [
      DownloadedMediaEntity::class,
      NotificationEntity::class,
      SearchHistoryEntity::class,
      WatchHistoryEntity::class,
    ],
  version = 1,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun downloadedMediaDao(): DownloadedMediaDao
  abstract fun notificationDao(): NotificationDao
  abstract fun searchHistoryDao(): SearchHistoryDao
  abstract fun watchHistoryDao(): WatchHistoryDao

  companion object {
    fun build(context: Context): AppDatabase =
      Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "velotube.db")
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
  }
}
