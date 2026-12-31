package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

val DEFAULT_TAGS = listOf("Belajar", "Tutorial", "Hiburan", "Wawasan", "Produktivitas")

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val youtubeChannelId: String? = null,
    val sourceUrl: String? = null,
    val defaultTag: String = "Belajar",
    val lastSyncedAt: Long = 0L,
)

@Entity(
    tableName = "video_items",
    foreignKeys = [
        ForeignKey(
            entity = ChannelEntity::class,
            parentColumns = ["id"],
            childColumns = ["channelId"],
            onDelete = ForeignKey.SET_NULL,
        )
    ],
    indices = [Index("channelId")],
)
data class VideoItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "video" | "short" | "playlist"
    val videoId: String?,
    val listId: String?,
    val title: String,
    val note: String = "",
    val channelId: Long? = null,
    val tag: String = "Belajar",
    val originalUrl: String,
    val isWatched: Boolean = false,
    val isExample: Boolean = false,
    val isHiddenInVault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val contentType: YouTubeContentType
        get() = YouTubeContentType.fromStorage(type)

    val thumbnailUrl: String?
        get() = videoId?.takeIf { it.isNotBlank() }?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }

    val embedUrl: String
        get() = ParsedYouTubeLink(
            type = contentType,
            videoId = videoId,
            listId = listId,
            normalizedUrl = originalUrl,
        ).embedUrl

    fun buildEmbedHtml(origin: String): String = ParsedYouTubeLink(
        type = contentType,
        videoId = videoId,
        listId = listId,
        normalizedUrl = originalUrl,
    ).buildEmbedHtml(origin)

    val externalUrl: String
        get() = ParsedYouTubeLink(
            type = contentType,
            videoId = videoId,
            listId = listId,
            normalizedUrl = originalUrl,
        ).externalUrl
}

data class VideoItemDisplay(
    val item: VideoItemEntity,
    val channelName: String,
)

data class ChannelWithCount(
    val channel: ChannelEntity,
    val totalCount: Int,
    val unwatchedCount: Int,
)
