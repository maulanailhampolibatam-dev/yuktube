package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChannelSyncOutcome(
    val channelName: String,
    val addedCount: Int,
    val totalFeedCount: Int,
    val errorMessage: String? = null,
)

class TubeBoxRepository(
    private val dao: TubeBoxDao,
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences("yuktube_prefs", Context.MODE_PRIVATE)

    val channelsFlow: Flow<List<ChannelEntity>> = dao.observeChannels()
    val videosFlow: Flow<List<VideoItemEntity>> = dao.observeVideos()

    private val _hideWatched = MutableStateFlow(prefs.getBoolean(KEY_HIDE_WATCHED, false))
    val hideWatched: Flow<Boolean> = _hideWatched.asStateFlow()

    fun setHideWatched(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_WATCHED, hide).apply()
        _hideWatched.value = hide
    }

    suspend fun seedExamplesIfFirstLaunch() {
        if (prefs.getBoolean(KEY_SEEDED, false)) return
        val existingVideos = dao.countVideos()
        val existingChannels = dao.countChannels()
        if (existingVideos == 0 && existingChannels == 0) {
            loadSampleExamples()
        }
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    suspend fun loadSampleExamples() {
        val now = System.currentTimeMillis()
        val chDev = ensureChannel("Contoh · Edukasi")
            ?: dao.insertChannel(ChannelEntity(name = "Contoh · Edukasi", createdAt = now - 3000))
        val chDesign = ensureChannel("Contoh · Studio")
            ?: dao.insertChannel(ChannelEntity(name = "Contoh · Studio", createdAt = now - 2000))

        dao.insertVideos(
            listOf(
                VideoItemEntity(
                    type = YouTubeContentType.VIDEO.storageValue,
                    videoId = "M7lc1UVf-VE",
                    listId = null,
                    title = "Contoh: Pengenalan Pemutar YouTube Terkurasi",
                    note = "Item contoh untuk mencoba pemutar bebas distraksi. Bisa ditandai selesai, dipindahkan ke Ruang Rahasia, atau dihapus.",
                    channelId = chDev,
                    tag = "Belajar",
                    originalUrl = "https://www.youtube.com/watch?v=M7lc1UVf-VE",
                    isWatched = false,
                    isExample = true,
                    isHiddenInVault = false,
                    createdAt = now - 1000,
                ),
                VideoItemEntity(
                    type = YouTubeContentType.VIDEO.storageValue,
                    videoId = "dQw4w9WgXcQ",
                    listId = null,
                    title = "Contoh: Catatan Tontonan Santai Akhir Pekan",
                    note = "Tersimpan lokal di perangkat Anda tanpa login, tanpa API Key, dan tanpa pelacakan algoritma.",
                    channelId = chDesign,
                    tag = "Hiburan",
                    originalUrl = "https://youtu.be/dQw4w9WgXcQ",
                    isWatched = false,
                    isExample = true,
                    isHiddenInVault = false,
                    createdAt = now - 2000,
                ),
                VideoItemEntity(
                    type = YouTubeContentType.PLAYLIST.storageValue,
                    videoId = null,
                    listId = "PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI",
                    title = "Contoh: Daftar Putar (Playlist) Pilihan",
                    note = "Contoh tampilan playlist YouTube di dalam YukTube.",
                    channelId = chDev,
                    tag = "Tutorial",
                    originalUrl = "https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI",
                    isWatched = true,
                    isExample = true,
                    isHiddenInVault = false,
                    createdAt = now - 3000,
                ),
            )
        )
    }

    suspend fun ensureChannel(name: String): Long? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val existing = dao.findChannelByName(clean)
        return existing?.id ?: dao.insertChannel(ChannelEntity(name = clean))
    }

    suspend fun addChannel(name: String): Long? = ensureChannel(name)

    suspend fun renameChannel(channel: ChannelEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        dao.updateChannel(channel.copy(name = clean))
    }

    suspend fun deleteChannel(channel: ChannelEntity, deleteItemsInside: Boolean) {
        if (deleteItemsInside) {
            dao.deleteVideosByChannelId(channel.id)
        }
        dao.deleteChannel(channel)
    }

    suspend fun importChannelFromUrl(
        parsed: ParsedYouTubeLink,
        customChannelName: String = "",
        tag: String = "Belajar",
    ): ChannelSyncOutcome {
        return when (val result = YouTubeChannelFetcher.fetchChannel(parsed)) {
            is ChannelFetchResult.Error -> ChannelSyncOutcome(
                channelName = customChannelName.trim(),
                addedCount = 0,
                totalFeedCount = 0,
                errorMessage = result.message,
            )
            is ChannelFetchResult.Success -> {
                val feed = result.feed
                val finalName = customChannelName.trim().ifEmpty { feed.channelName }
                val finalTag = tag.trim().ifEmpty { "Belajar" }
                val now = System.currentTimeMillis()
                val existingById = dao.findChannelByYoutubeId(feed.channelId)
                val existingByName = existingById ?: dao.findChannelByName(finalName)
                val channelId = if (existingByName != null) {
                    dao.updateChannel(
                        existingByName.copy(
                            name = finalName,
                            youtubeChannelId = feed.channelId,
                            sourceUrl = feed.sourceUrl,
                            defaultTag = finalTag,
                            lastSyncedAt = now,
                        )
                    )
                    existingByName.id
                } else {
                    dao.insertChannel(
                        ChannelEntity(
                            name = finalName,
                            createdAt = now,
                            youtubeChannelId = feed.channelId,
                            sourceUrl = feed.sourceUrl,
                            defaultTag = finalTag,
                            lastSyncedAt = now,
                        )
                    )
                }
                val added = insertNewVideosFromFeed(channelId = channelId, tag = finalTag, videos = feed.videos)
                ChannelSyncOutcome(
                    channelName = finalName,
                    addedCount = added,
                    totalFeedCount = feed.videos.size,
                )
            }
        }
    }

    suspend fun syncExistingChannel(channel: ChannelEntity): ChannelSyncOutcome {
        val ytId = channel.youtubeChannelId
        if (ytId.isNullOrBlank()) {
            return ChannelSyncOutcome(
                channelName = channel.name,
                addedCount = 0,
                totalFeedCount = 0,
                errorMessage = "Channel ini ditambahkan manual tanpa link YouTube.",
            )
        }
        return when (
            val result = YouTubeChannelFetcher.fetchByChannelId(
                channelId = ytId,
                fallbackName = channel.name,
                sourceUrl = channel.sourceUrl ?: "https://www.youtube.com/channel/$ytId",
            )
        ) {
            is ChannelFetchResult.Error -> ChannelSyncOutcome(
                channelName = channel.name,
                addedCount = 0,
                totalFeedCount = 0,
                errorMessage = result.message,
            )
            is ChannelFetchResult.Success -> {
                val feed = result.feed
                dao.updateChannel(
                    channel.copy(
                        lastSyncedAt = System.currentTimeMillis(),
                        sourceUrl = feed.sourceUrl,
                    )
                )
                val added = insertNewVideosFromFeed(
                    channelId = channel.id,
                    tag = channel.defaultTag.ifBlank { "Belajar" },
                    videos = feed.videos,
                )
                ChannelSyncOutcome(
                    channelName = channel.name,
                    addedCount = added,
                    totalFeedCount = feed.videos.size,
                )
            }
        }
    }

    suspend fun syncAllLinkedChannels(): List<ChannelSyncOutcome> {
        val linked = dao.getChannelsSnapshot().filter { !it.youtubeChannelId.isNullOrBlank() }
        return linked.map { syncExistingChannel(it) }
    }

    private suspend fun insertNewVideosFromFeed(
        channelId: Long,
        tag: String,
        videos: List<FetchedChannelVideo>,
    ): Int {
        if (videos.isEmpty()) return 0
        val existingIds = dao.getAllVideoIds().toMutableSet()
        val toInsert = mutableListOf<VideoItemEntity>()
        videos.forEach { v ->
            if (v.videoId !in existingIds) {
                existingIds.add(v.videoId)
                toInsert.add(
                    VideoItemEntity(
                        type = if (v.isShort) YouTubeContentType.SHORT.storageValue else YouTubeContentType.VIDEO.storageValue,
                        videoId = v.videoId,
                        listId = null,
                        title = v.title,
                        note = "",
                        channelId = channelId,
                        tag = tag,
                        originalUrl = v.url,
                        isWatched = false,
                        isExample = false,
                        isHiddenInVault = false,
                        createdAt = v.publishedAt,
                    )
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertVideos(toInsert)
        }
        return toInsert.size
    }

    suspend fun addVideo(
        parsed: ParsedYouTubeLink,
        title: String,
        note: String,
        channelName: String,
        tag: String,
        isHiddenInVault: Boolean = false,
    ): Long {
        val channelId = ensureChannel(channelName)
        val cleanTitle = title.trim().ifEmpty {
            when (parsed.type) {
                YouTubeContentType.VIDEO -> "Video YouTube"
                YouTubeContentType.SHORT -> "YouTube Short"
                YouTubeContentType.PLAYLIST -> "Playlist YouTube"
                YouTubeContentType.CHANNEL -> "Channel YouTube"
            }
        }
        return dao.insertVideo(
            VideoItemEntity(
                type = parsed.type.storageValue,
                videoId = parsed.videoId,
                listId = parsed.listId,
                title = cleanTitle,
                note = note.trim(),
                channelId = channelId,
                tag = tag.trim().ifEmpty { "Belajar" },
                originalUrl = parsed.normalizedUrl,
                isWatched = false,
                isExample = false,
                isHiddenInVault = isHiddenInVault,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateVideoDetails(
        item: VideoItemEntity,
        title: String,
        note: String,
        channelName: String,
        tag: String,
        isHiddenInVault: Boolean = item.isHiddenInVault,
    ) {
        val channelId = ensureChannel(channelName)
        dao.updateVideo(
            item.copy(
                title = title.trim().ifEmpty { item.title },
                note = note.trim(),
                channelId = channelId,
                tag = tag.trim().ifEmpty { "Belajar" },
                isHiddenInVault = isHiddenInVault,
            )
        )
    }

    suspend fun toggleWatched(item: VideoItemEntity) {
        dao.setWatched(item.id, !item.isWatched)
    }

    suspend fun setHiddenInVault(item: VideoItemEntity, hidden: Boolean) {
        dao.setHiddenInVault(item.id, hidden)
    }

    suspend fun deleteVideo(item: VideoItemEntity) {
        dao.deleteVideoById(item.id)
    }

    suspend fun deleteAllExamples() {
        dao.deleteExampleVideos()
    }

    suspend fun clearAllData() {
        dao.clearVideos()
        dao.clearChannels()
    }

    suspend fun exportJson(): String {
        val channels = dao.getChannelsSnapshot()
        val videos = dao.getVideosSnapshot()
        return TubeBoxJsonBackup.encode(channels, videos)
    }

    suspend fun importJson(rawJson: String, replaceExisting: Boolean): Pair<Int, String?> {
        return when (val result = TubeBoxJsonBackup.decode(rawJson)) {
            is TubeBoxJsonBackup.DecodeResult.Error -> 0 to result.message
            is TubeBoxJsonBackup.DecodeResult.Success -> {
                if (replaceExisting) {
                    dao.clearVideos()
                    dao.clearChannels()
                }
                val channelCache = mutableMapOf<String, Long>()
                result.channels.forEach { imported ->
                    val existing = imported.youtubeChannelId?.let { dao.findChannelByYoutubeId(it) }
                        ?: dao.findChannelByName(imported.name)
                    val id = if (existing != null) {
                        dao.updateChannel(
                            existing.copy(
                                youtubeChannelId = imported.youtubeChannelId ?: existing.youtubeChannelId,
                                sourceUrl = imported.sourceUrl ?: existing.sourceUrl,
                                defaultTag = imported.defaultTag,
                                lastSyncedAt = maxOf(existing.lastSyncedAt, imported.lastSyncedAt),
                            )
                        )
                        existing.id
                    } else {
                        dao.insertChannel(
                            ChannelEntity(
                                name = imported.name,
                                youtubeChannelId = imported.youtubeChannelId,
                                sourceUrl = imported.sourceUrl,
                                defaultTag = imported.defaultTag,
                                lastSyncedAt = imported.lastSyncedAt,
                            )
                        )
                    }
                    channelCache[imported.name.lowercase()] = id
                }

                val entities = result.items.map { item ->
                    val chId = item.channelName.takeIf { it.isNotBlank() }?.let { chName ->
                        channelCache.getOrPut(chName.lowercase()) {
                            ensureChannel(chName) ?: -1L
                        }.takeIf { it >= 0 }
                    }
                    VideoItemEntity(
                        type = item.type,
                        videoId = item.videoId,
                        listId = item.listId,
                        title = item.title,
                        note = item.note,
                        channelId = chId,
                        tag = item.tag,
                        originalUrl = item.originalUrl,
                        isWatched = item.isWatched,
                        isExample = item.isExample,
                        isHiddenInVault = item.isHiddenInVault,
                        createdAt = item.createdAt,
                    )
                }
                if (entities.isNotEmpty()) {
                    dao.insertVideos(entities)
                }
                entities.size to null
            }
        }
    }

    companion object {
        private const val KEY_HIDE_WATCHED = "hide_watched"
        private const val KEY_SEEDED = "examples_seeded"
    }
}
