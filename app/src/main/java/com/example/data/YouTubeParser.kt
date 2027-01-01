package com.example.data

import android.net.Uri

enum class YouTubeContentType(val storageValue: String, val label: String) {
  VIDEO("video", "Video"),
  SHORT("short", "Short"),
  PLAYLIST("playlist", "Playlist"),
  CHANNEL("channel", "Channel");

  companion object {
    fun fromStorage(value: String): YouTubeContentType =
      entries.firstOrNull { it.storageValue == value } ?: VIDEO
  }
}

data class ParsedYouTubeLink(
  val type: YouTubeContentType,
  val videoId: String? = null,
  val listId: String? = null,
  val channelId: String? = null,
  val channelHandle: String? = null,
  val normalizedUrl: String,
) {
  val thumbnailUrl: String?
    get() = videoId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }

  val embedUrl: String
    get() =
      when {
        type == YouTubeContentType.PLAYLIST && !listId.isNullOrBlank() ->
          "https://www.youtube.com/embed/videoseries?list=$listId&rel=0&modestbranding=1&playsinline=1&autoplay=1&fs=1"
        !videoId.isNullOrBlank() && !listId.isNullOrBlank() ->
          "https://www.youtube.com/embed/$videoId?list=$listId&rel=0&modestbranding=1&playsinline=1&autoplay=1&fs=1"
        !videoId.isNullOrBlank() ->
          "https://www.youtube.com/embed/$videoId?rel=0&modestbranding=1&playsinline=1&autoplay=1&fs=1"
        else ->
          "https://www.youtube.com/embed/videoseries?list=${listId.orEmpty()}&rel=0&modestbranding=1&playsinline=1&autoplay=1&fs=1"
      }

  /**
   * Builds a full-bleed HTML5 iframe document so Android WebView always sends a valid
   * HTTPS Referer header (fixes YouTube Error 153), blocks external redirects, and uses
   * YouTube's IFrame API to detect when the viewer drifts into a recommended video or
   * reaches the end-screen so Back/Return restores the exact original video cleanly.
   */
  fun buildEmbedHtml(origin: String = "https://com.aistudio.yuktube.mknvtr"): String {
    val safeVideoId = videoId?.replace(Regex("[^A-Za-z0-9_-]"), "").orEmpty()
    val safeListId = listId?.replace(Regex("[^A-Za-z0-9_-]"), "").orEmpty()
    val isPlaylistMode = type == YouTubeContentType.PLAYLIST && safeListId.isNotEmpty()
    val src = when {
      isPlaylistMode ->
        "https://www.youtube.com/embed/videoseries?list=$safeListId&rel=0&iv_load_policy=3&modestbranding=1&playsinline=1&autoplay=1&fs=0&enablejsapi=1&origin=$origin"
      safeVideoId.isNotEmpty() && safeListId.isNotEmpty() ->
        "https://www.youtube.com/embed/$safeVideoId?list=$safeListId&rel=0&iv_load_policy=3&modestbranding=1&playsinline=1&autoplay=1&fs=0&enablejsapi=1&origin=$origin"
      safeVideoId.isNotEmpty() ->
        "https://www.youtube.com/embed/$safeVideoId?rel=0&iv_load_policy=3&modestbranding=1&playsinline=1&autoplay=1&fs=0&enablejsapi=1&origin=$origin"
      else ->
        "https://www.youtube.com/embed/videoseries?list=$safeListId&rel=0&iv_load_policy=3&modestbranding=1&playsinline=1&autoplay=1&fs=0&enablejsapi=1&origin=$origin"
    }
    return """
      <!DOCTYPE html>
      <html>
      <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
        <meta name="referrer" content="strict-origin-when-cross-origin" />
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; }
          html, body {
            width: 100%;
            height: 100%;
            background: #000000;
            overflow: hidden;
          }
          iframe {
            position: fixed;
            inset: 0;
            width: 100vw;
            height: 100vh;
            border: 0;
            background: #000000;
          }
        </style>
      </head>
      <body>
        <iframe
          id="ytplayer"
          src="$src"
          title="YukTube Player"
          referrerpolicy="strict-origin-when-cross-origin"
          allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
          allowfullscreen>
        </iframe>
        <script>
          var ORIGINAL_ID = "$safeVideoId";
          var IS_PLAYLIST = ${if (isPlaylistMode) "true" else "false"};
          var ytPlayer = null;
          var lastReportedDrift = false;

          function notifyDrift(currentId) {
            if (!ORIGINAL_ID || IS_PLAYLIST || !currentId) return;
            var drifted = currentId !== ORIGINAL_ID;
            if (drifted !== lastReportedDrift) {
              lastReportedDrift = drifted;
              if (window.YukTubeBridge && window.YukTubeBridge.onDriftChanged) {
                window.YukTubeBridge.onDriftChanged(drifted);
              }
            }
          }

          function notifyEnded(ended) {
            if (window.YukTubeBridge && window.YukTubeBridge.onVideoEnded) {
              window.YukTubeBridge.onVideoEnded(ended);
            }
          }

          function checkCurrentVideo() {
            try {
              if (ytPlayer && typeof ytPlayer.getVideoData === 'function') {
                var data = ytPlayer.getVideoData();
                if (data && data.video_id) {
                  notifyDrift(data.video_id);
                }
              }
            } catch (e) {}
          }

          window.yukReturnToOriginal = function() {
            try {
              if (ytPlayer && ORIGINAL_ID && typeof ytPlayer.loadVideoById === 'function') {
                ytPlayer.loadVideoById(ORIGINAL_ID);
                lastReportedDrift = false;
                if (window.YukTubeBridge && window.YukTubeBridge.onDriftChanged) {
                  window.YukTubeBridge.onDriftChanged(false);
                }
                notifyEnded(false);
                return true;
              }
            } catch (e) {}
            return false;
          };

          window.yukReplay = function() {
            try {
              if (ytPlayer && typeof ytPlayer.seekTo === 'function') {
                ytPlayer.seekTo(0, true);
                ytPlayer.playVideo();
                notifyEnded(false);
                return true;
              }
            } catch (e) {}
            return false;
          };

          function onYouTubeIframeAPIReady() {
            try {
              ytPlayer = new YT.Player('ytplayer', {
                events: {
                  onStateChange: function(event) {
                    if (event.data === 0) {
                      if (!IS_PLAYLIST) notifyEnded(true);
                    } else if (event.data === 1 || event.data === 3) {
                      notifyEnded(false);
                      checkCurrentVideo();
                    }
                  }
                }
              });
              setInterval(checkCurrentVideo, 1000);
            } catch (e) {}
          }

          var tag = document.createElement('script');
          tag.src = "https://www.youtube.com/iframe_api";
          var firstScriptTag = document.getElementsByTagName('script')[0];
          firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);
        </script>
      </body>
      </html>
    """.trimIndent()
  }

  val externalUrl: String
    get() =
      when {
        type == YouTubeContentType.CHANNEL -> normalizedUrl
        type == YouTubeContentType.PLAYLIST && !listId.isNullOrBlank() ->
          "https://www.youtube.com/playlist?list=$listId"
        type == YouTubeContentType.SHORT && !videoId.isNullOrBlank() ->
          "https://www.youtube.com/shorts/$videoId"
        !videoId.isNullOrBlank() && !listId.isNullOrBlank() ->
          "https://www.youtube.com/watch?v=$videoId&list=$listId"
        !videoId.isNullOrBlank() -> "https://www.youtube.com/watch?v=$videoId"
        else -> normalizedUrl
      }

  val displayIdSummary: String
    get() =
      when {
        type == YouTubeContentType.CHANNEL ->
          when {
            !channelHandle.isNullOrBlank() -> channelHandle
            !channelId.isNullOrBlank() -> channelId.take(14) + "…"
            else -> "Siap memuat semua video"
          }
        type == YouTubeContentType.PLAYLIST -> "List: ${listId.orEmpty().take(16)}"
        !videoId.isNullOrBlank() && !listId.isNullOrBlank() -> "Video: $videoId · List"
        !videoId.isNullOrBlank() -> "ID: $videoId"
        else -> ""
      }
}

sealed class YouTubeParseResult {
  data class Success(val link: ParsedYouTubeLink) : YouTubeParseResult()

  data class Error(val message: String) : YouTubeParseResult()
}

object YouTubeParser {
  private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
  private val LIST_ID_REGEX = Regex("^[A-Za-z0-9_-]{10,80}$")
  private val CHANNEL_ID_REGEX = Regex("^UC[A-Za-z0-9_-]{20,26}$")
  private val HANDLE_REGEX = Regex("^@[A-Za-z0-9._-]{2,60}$")

  fun isLikelyChannelUrl(rawInput: String): Boolean {
    val result = parse(extractUrlFromText(rawInput))
    return result is YouTubeParseResult.Success && result.link.type == YouTubeContentType.CHANNEL
  }

  fun parse(rawInput: String): YouTubeParseResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return YouTubeParseResult.Error("Tempel tautan channel, video, atau playlist YouTube.")
    }

    // Bare @handle shortcut (e.g., "@qabas" or "@GadgetIn")
    if (HANDLE_REGEX.matches(trimmed)) {
      return YouTubeParseResult.Success(
        ParsedYouTubeLink(
          type = YouTubeContentType.CHANNEL,
          channelHandle = trimmed,
          normalizedUrl = "https://www.youtube.com/$trimmed",
        )
      )
    }

    // Bare UC... channel ID shortcut
    if (CHANNEL_ID_REGEX.matches(trimmed)) {
      return YouTubeParseResult.Success(
        ParsedYouTubeLink(
          type = YouTubeContentType.CHANNEL,
          channelId = trimmed,
          normalizedUrl = "https://www.youtube.com/channel/$trimmed",
        )
      )
    }

    val candidate =
      when {
        trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("www.", ignoreCase = true) ||
          trimmed.startsWith("youtube.com", ignoreCase = true) ||
          trimmed.startsWith("m.youtube.com", ignoreCase = true) ||
          trimmed.startsWith("youtu.be", ignoreCase = true) ||
          trimmed.startsWith("music.youtube.com", ignoreCase = true) -> "https://$trimmed"
        else ->
          return YouTubeParseResult.Error(
            "URL tidak dikenali. Tempel link channel (@nama / channel/UC...), video, shorts, atau playlist."
          )
      }

    val uri =
      try {
        Uri.parse(candidate)
      } catch (_: Exception) {
        return YouTubeParseResult.Error("Format URL tidak valid.")
      }

    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: ""
    val segments = uri.pathSegments ?: emptyList()

    // youtu.be/VIDEO_ID[?list=LIST_ID]
    if (host == "youtu.be") {
      val videoId = segments.firstOrNull()?.trim().orEmpty()
      val listId = uri.getQueryParameter("list")?.trim()?.takeIf { LIST_ID_REGEX.matches(it) }
      if (!VIDEO_ID_REGEX.matches(videoId)) {
        return YouTubeParseResult.Error("ID video pada tautan youtu.be tidak valid.")
      }
      val normalized =
        if (listId != null) "https://www.youtube.com/watch?v=$videoId&list=$listId"
        else "https://www.youtube.com/watch?v=$videoId"
      return YouTubeParseResult.Success(
        ParsedYouTubeLink(
          type = YouTubeContentType.VIDEO,
          videoId = videoId,
          listId = listId,
          normalizedUrl = normalized,
        )
      )
    }

    val isYouTubeHost =
      host == "youtube.com" || host == "music.youtube.com" || host == "youtube-nocookie.com"
    if (!isYouTubeHost) {
      return YouTubeParseResult.Error(
        "Hanya mendukung tautan YouTube (youtube.com atau youtu.be)."
      )
    }

    val rawFirst = segments.firstOrNull()?.trim().orEmpty()
    val pathFirst = rawFirst.lowercase()
    val queryVideoId = uri.getQueryParameter("v")?.trim()
    val queryListId = uri.getQueryParameter("list")?.trim()
    val queryChannelId = uri.getQueryParameter("channel_id")?.trim()
    val validListId = queryListId?.takeIf { LIST_ID_REGEX.matches(it) }

    return when {
      // /feeds/videos.xml?channel_id=UC...
      pathFirst == "feeds" && !queryChannelId.isNullOrBlank() && CHANNEL_ID_REGEX.matches(queryChannelId) -> {
        YouTubeParseResult.Success(
          ParsedYouTubeLink(
            type = YouTubeContentType.CHANNEL,
            channelId = queryChannelId,
            normalizedUrl = "https://www.youtube.com/channel/$queryChannelId",
          )
        )
      }

      // /@handle (optionally followed by /videos, /shorts, /streams, /featured, /playlists)
      rawFirst.startsWith("@") && rawFirst.length >= 2 -> {
        val cleanHandle = rawFirst.substringBefore("?").substringBefore("#")
        YouTubeParseResult.Success(
          ParsedYouTubeLink(
            type = YouTubeContentType.CHANNEL,
            channelHandle = cleanHandle,
            normalizedUrl = "https://www.youtube.com/$cleanHandle",
          )
        )
      }

      // /channel/UC...
      pathFirst == "channel" && segments.size >= 2 -> {
        val id = segments[1].trim()
        if (CHANNEL_ID_REGEX.matches(id)) {
          YouTubeParseResult.Success(
            ParsedYouTubeLink(
              type = YouTubeContentType.CHANNEL,
              channelId = id,
              normalizedUrl = "https://www.youtube.com/channel/$id",
            )
          )
        } else {
          YouTubeParseResult.Error("ID channel YouTube tidak valid.")
        }
      }

      // /c/CustomName or /user/Username
      (pathFirst == "c" || pathFirst == "user") && segments.size >= 2 -> {
        val name = segments[1].trim()
        YouTubeParseResult.Success(
          ParsedYouTubeLink(
            type = YouTubeContentType.CHANNEL,
            channelHandle = name,
            normalizedUrl = "https://www.youtube.com/$pathFirst/$name",
          )
        )
      }

      // /shorts/VIDEO_ID
      pathFirst == "shorts" && segments.size >= 2 -> {
        val id = segments[1].trim()
        if (!VIDEO_ID_REGEX.matches(id)) {
          YouTubeParseResult.Error("ID YouTube Shorts tidak valid.")
        } else {
          YouTubeParseResult.Success(
            ParsedYouTubeLink(
              type = YouTubeContentType.SHORT,
              videoId = id,
              listId = null,
              normalizedUrl = "https://www.youtube.com/shorts/$id",
            )
          )
        }
      }

      // /embed/VIDEO_ID
      pathFirst == "embed" && segments.size >= 2 -> {
        val second = segments[1].trim()
        if (second == "videoseries" && validListId != null) {
          YouTubeParseResult.Success(
            ParsedYouTubeLink(
              type = YouTubeContentType.PLAYLIST,
              videoId = null,
              listId = validListId,
              normalizedUrl = "https://www.youtube.com/playlist?list=$validListId",
            )
          )
        } else if (VIDEO_ID_REGEX.matches(second)) {
          YouTubeParseResult.Success(
            ParsedYouTubeLink(
              type = YouTubeContentType.VIDEO,
              videoId = second,
              listId = validListId,
              normalizedUrl = "https://www.youtube.com/watch?v=$second",
            )
          )
        } else {
          YouTubeParseResult.Error("ID embed YouTube tidak valid.")
        }
      }

      // /playlist?list=LIST_ID
      pathFirst == "playlist" -> {
        if (validListId != null) {
          YouTubeParseResult.Success(
            ParsedYouTubeLink(
              type = YouTubeContentType.PLAYLIST,
              videoId = null,
              listId = validListId,
              normalizedUrl = "https://www.youtube.com/playlist?list=$validListId",
            )
          )
        } else {
          YouTubeParseResult.Error("ID playlist tidak ditemukan atau tidak valid.")
        }
      }

      // /watch?v=VIDEO_ID[&list=LIST_ID]
      !queryVideoId.isNullOrBlank() -> {
        if (!VIDEO_ID_REGEX.matches(queryVideoId)) {
          YouTubeParseResult.Error("ID video pada parameter v= tidak valid (harus 11 karakter).")
        } else {
          val normalized =
            if (validListId != null) "https://www.youtube.com/watch?v=$queryVideoId&list=$validListId"
            else "https://www.youtube.com/watch?v=$queryVideoId"
          YouTubeParseResult.Success(
            ParsedYouTubeLink(
              type = YouTubeContentType.VIDEO,
              videoId = queryVideoId,
              listId = validListId,
              normalizedUrl = normalized,
            )
          )
        }
      }

      // Fallback when list= is supplied without v=
      validListId != null -> {
        YouTubeParseResult.Success(
          ParsedYouTubeLink(
            type = YouTubeContentType.PLAYLIST,
            videoId = null,
            listId = validListId,
            normalizedUrl = "https://www.youtube.com/playlist?list=$validListId",
          )
        )
      }

      // Single clean custom path segment like youtube.com/SomeChannelName
      segments.size == 1 &&
        pathFirst !in setOf("watch", "results", "feed", "shorts", "playlist", "embed", "live", "channel", "c", "user", "gaming", "music", "premium") -> {
        YouTubeParseResult.Success(
          ParsedYouTubeLink(
            type = YouTubeContentType.CHANNEL,
            channelHandle = rawFirst,
            normalizedUrl = "https://www.youtube.com/$rawFirst",
          )
        )
      }

      else ->
        YouTubeParseResult.Error(
          "Format tautan tidak dikenali. Gunakan link channel (@nama / channel/UC...), video, shorts, atau playlist."
        )
    }
  }

  /** Extracts first URL inside arbitrary shared text (e.g. from YouTube Share sheet). */
  fun extractUrlFromText(text: String): String {
    val urlRegex = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
    return urlRegex.find(text)?.value?.trimEnd('.', ',', ';', ')', ']') ?: text.trim()
  }

  data class YouTubeMetadata(
    val title: String? = null,
    val authorName: String? = null,
  )

  /** Fetches title and channel name via YouTube's public oEmbed endpoint without an API key. */
  suspend fun fetchMetadata(parsed: ParsedYouTubeLink): YouTubeMetadata? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      runCatching {
        val target = java.net.URLEncoder.encode(parsed.normalizedUrl, "UTF-8")
        val endpoint = "https://www.youtube.com/oembed?url=$target&format=json"
        val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
          connectTimeout = 8_000
          readTimeout = 8_000
          requestMethod = "GET"
          setRequestProperty("Accept", "application/json")
          setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
        }
        try {
          if (conn.responseCode !in 200..299) return@withContext null
          val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
          val json = org.json.JSONObject(body)
          YouTubeMetadata(
            title = json.optString("title", "").trim().takeIf { it.isNotEmpty() },
            authorName = json.optString("author_name", "").trim().takeIf { it.isNotEmpty() },
          )
        } finally {
          conn.disconnect()
        }
      }.getOrNull()
    }
}

