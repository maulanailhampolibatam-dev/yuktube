package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TubeBoxDao {
    @Query("SELECT * FROM channels ORDER BY name COLLATE NOCASE ASC")
    fun observeChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels ORDER BY name COLLATE NOCASE ASC")
    suspend fun getChannelsSnapshot(): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findChannelByName(name: String): ChannelEntity?

    @Query("SELECT * FROM channels WHERE youtubeChannelId = :youtubeChannelId LIMIT 1")
    suspend fun findChannelByYoutubeId(youtubeChannelId: String): ChannelEntity?

    @Query("SELECT videoId FROM video_items WHERE channelId = :channelId AND videoId IS NOT NULL")
    suspend fun getVideoIdsForChannel(channelId: Long): List<String>

    @Query("SELECT videoId FROM video_items WHERE videoId IS NOT NULL")
    suspend fun getAllVideoIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(channel: ChannelEntity): Long

    @Update
    suspend fun updateChannel(channel: ChannelEntity)

    @Delete
    suspend fun deleteChannel(channel: ChannelEntity)

    @Query("SELECT * FROM video_items ORDER BY createdAt DESC, id DESC")
    fun observeVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items ORDER BY createdAt DESC, id DESC")
    suspend fun getVideosSnapshot(): List<VideoItemEntity>

    @Query("SELECT COUNT(*) FROM video_items")
    suspend fun countVideos(): Int

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun countChannels(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoItemEntity>)

    @Update
    suspend fun updateVideo(video: VideoItemEntity)

    @Query("UPDATE video_items SET isWatched = :watched WHERE id = :id")
    suspend fun setWatched(id: Long, watched: Boolean)

    @Query("UPDATE video_items SET isHiddenInVault = :hidden WHERE id = :id")
    suspend fun setHiddenInVault(id: Long, hidden: Boolean)

    @Query("DELETE FROM video_items WHERE id = :id")
    suspend fun deleteVideoById(id: Long)

    @Query("DELETE FROM video_items WHERE isExample = 1")
    suspend fun deleteExampleVideos()

    @Query("DELETE FROM video_items WHERE channelId = :channelId")
    suspend fun deleteVideosByChannelId(channelId: Long)

    @Query("DELETE FROM video_items")
    suspend fun clearVideos()

    @Query("DELETE FROM channels")
    suspend fun clearChannels()
}
