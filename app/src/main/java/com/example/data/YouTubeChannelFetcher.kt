package com.example.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

data class FetchedChannelVideo(
  val videoId: String,
  val title: String,
  val url: String,
  val isShort: Boolean,
  val publishedAt: Long,
)

data class FetchedChannelFeed(
  val channelId: String,
  val channelName: String,
  val sourceUrl: String,
  val videos: List<FetchedChannelVideo>,
)

sealed class ChannelFetchResult {
  data class Success(val feed: FetchedChannelFeed) : ChannelFetchResult()

  data class Error(val message: String) : ChannelFetchResult()
}

/**
 * Fetches videos from a public YouTube channel WITHOUT login or API key using a
 * resilient multi-tier strategy:
 * 1) Official Atom RSS feed (?channel_id=UC...)
 * 2) Uploads playlist Atom RSS feed (?playlist_id=UU...)
 * 3) Direct channel HTML parser using balanced-brace ytInitialData JSON extraction
 *    across /videos, /shorts, and home tabs (supporting videoRenderer, gridVideoRenderer,
 *    reelItemRenderer, shortsLockupViewModel, lockupViewModel, and videoWithContextRenderer).
 */
object YouTubeChannelFetcher {
  private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
  private const val CONNECT_TIMEOUT_MS = 10_000
  private const val READ_TIMEOUT_MS = 14_000

  private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

  private val CHANNEL_ID_PATTERNS =
    listOf(
      Regex("""<link[^>]+rel=["']canonical["'][^>]+href=["']https?://(?:www\.|m\.)?youtube\.com/channel/(UC[A-Za-z0-9_-]{20,26})["']"""),
      Regex("""<meta[^>]+itemprop=["']identifier["'][^>]+content=["'](UC[A-Za-z0-9_-]{20,26})["']"""),
      Regex("""<meta[^>]+property=["']og:url["'][^>]+content=["']https?://(?:www\.|m\.)?youtube\.com/channel/(UC[A-Za-z0-9_-]{20,26})["']"""),
      Regex(""""externalId"\s*:\s*"(UC[A-Za-z0-9_-]{20,26})""""),
      Regex(""""channelId"\s*:\s*"(UC[A-Za-z0-9_-]{20,26})""""),
      Regex(""""browseId"\s*:\s*"(UC[A-Za-z0-9_-]{20,26})""""),
      Regex("""rssUrl["']?\s*:\s*["']https?://www\.youtube\.com/feeds/videos\.xml\?channel_id=(UC[A-Za-z0-9_-]{20,26})"""),
    )

  private val OG_TITLE_REGEX =
    Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""")

  private val TITLE_TAG_REGEX =
    Regex("""<title>([^<]+)</title>""", RegexOption.IGNORE_CASE)

  private val INITIAL_DATA_MARKERS =
    listOf(
      "var ytInitialData =",
      "window[\"ytInitialData\"] =",
      "ytInitialData =",
    )

  private val FALLBACK_VIDEO_ID_REGEX =
    Regex(""""(?:videoId|contentId)"\s*:\s*"([A-Za-z0-9_-]{11})"""")

  private val FALLBACK_TITLE_IN_WINDOW_REGEX =
    Regex(""""(?:simpleText|text|content)"\s*:\s*"([^"\\]{3,140}(?:\\.[^"\\]*)*)"""")

  suspend fun fetchChannel(parsed: ParsedYouTubeLink): ChannelFetchResult =
    withContext(Dispatchers.IO) {
      try {
        var resolvedChannelId = parsed.channelId
        var fallbackChannelName: String? = null
        var cachedPageHtml: String? = null

        if (resolvedChannelId.isNullOrBlank()) {
          val cleanBase = parsed.normalizedUrl.trimEnd('/')
          val videosResp = httpGet("$cleanBase/videos?hl=id&gl=ID", isXml = false)
          val pageResp = videosResp?.takeIf { it.code in 200..299 && it.body.length > 1000 }
            ?: httpGet("$cleanBase?hl=id&gl=ID", isXml = false)
          if (pageResp == null || pageResp.body.isBlank()) {
            return@withContext ChannelFetchResult.Error(
              "Gagal terhubung ke halaman channel YouTube. Periksa koneksi internet Anda."
            )
          }
          cachedPageHtml = pageResp.body
          resolvedChannelId = extractChannelId(cachedPageHtml)
          fallbackChannelName = extractChannelTitle(cachedPageHtml)

          if (resolvedChannelId.isNullOrBlank()) {
            val scrapedVideos = extractVideosFromHtml(cachedPageHtml)
            if (scrapedVideos.isNotEmpty()) {
              return@withContext ChannelFetchResult.Success(
                FetchedChannelFeed(
                  channelId = parsed.channelHandle ?: cleanBase,
                  channelName = fallbackChannelName ?: parsed.channelHandle?.removePrefix("@") ?: "Channel YouTube",
                  sourceUrl = parsed.normalizedUrl,
                  videos = scrapedVideos,
                )
              )
            }
            // Try /shorts tab too in case it's a Shorts-only handle
            val shortsResp = httpGet("$cleanBase/shorts?hl=id&gl=ID", isXml = false)
            if (shortsResp != null && shortsResp.code in 200..299 && shortsResp.body.isNotBlank()) {
              val shortsVideos = extractVideosFromHtml(shortsResp.body, defaultIsShort = true)
              if (shortsVideos.isNotEmpty()) {
                return@withContext ChannelFetchResult.Success(
                  FetchedChannelFeed(
                    channelId = parsed.channelHandle ?: cleanBase,
                    channelName = fallbackChannelName ?: extractChannelTitle(shortsResp.body)
                      ?: parsed.channelHandle?.removePrefix("@") ?: "Channel YouTube",
                    sourceUrl = parsed.normalizedUrl,
                    videos = shortsVideos,
                  )
                )
              }
            }
            return@withContext ChannelFetchResult.Error(
              "ID channel tidak ditemukan dari tautan tersebut. Pastikan link mengarah ke halaman channel YouTube yang valid."
            )
          }
        }

        fetchByChannelIdInternal(
          channelId = resolvedChannelId,
          sourceUrl = parsed.normalizedUrl,
          fallbackName = fallbackChannelName ?: parsed.channelHandle?.removePrefix("@"),
          preloadedHtml = cachedPageHtml,
        )
      } catch (e: Exception) {
        ChannelFetchResult.Error(
          "Gagal memuat daftar video channel (${e.localizedMessage ?: "kesalahan jaringan"})."
        )
      }
    }

  suspend fun fetchByChannelId(
    channelId: String,
    sourceUrl: String,
    fallbackName: String? = null,
  ): ChannelFetchResult =
    withContext(Dispatchers.IO) {
      fetchByChannelIdInternal(
        channelId = channelId,
        sourceUrl = sourceUrl,
        fallbackName = fallbackName,
        preloadedHtml = null,
      )
    }

  private fun fetchByChannelIdInternal(
    channelId: String,
    sourceUrl: String,
    fallbackName: String?,
    preloadedHtml: String?,
  ): ChannelFetchResult {
    var lastStatusCode: Int? = null
    val notes = mutableListOf<String>()
    val isRealUcId = channelId.startsWith("UC") && channelId.length >= 20

    // Strategy 1 & 2: Atom RSS feeds (channel_id=UC... and uploads playlist_id=UU...)
    if (isRealUcId) {
      val rssUrls = listOf(
        "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId",
        "https://www.youtube.com/feeds/videos.xml?playlist_id=UU${channelId.removePrefix("UC")}",
      )
      for ((idx, rssUrl) in rssUrls.withIndex()) {
        val rssResp = httpGet(rssUrl, isXml = true)
        if (rssResp != null) {
          lastStatusCode = rssResp.code
          val hasEntry = rssResp.body.contains("<entry", ignoreCase = true) ||
            rssResp.body.contains(":entry", ignoreCase = true)
          if (rssResp.code in 200..299 && hasEntry) {
            val parsed = runCatching {
              parseAtomFeed(rssResp.body, channelId, sourceUrl, fallbackName)
            }.getOrNull()
            if (parsed != null && parsed.videos.isNotEmpty()) {
              return ChannelFetchResult.Success(parsed)
            }
          }
          notes.add("rss${idx + 1}:${rssResp.code}/${rssResp.body.length}")
        } else {
          notes.add("rss${idx + 1}:err")
        }
      }
    }

    // Strategy 3: Scrape balanced ytInitialData JSON across /videos, /shorts, and home tab
    val collected = linkedMapOf<String, FetchedChannelVideo>()
    var detectedName = fallbackName
    val cleanBase = sourceUrl.trimEnd('/')

    fun collectFromHtml(html: String, defaultIsShort: Boolean = false) {
      if (detectedName.isNullOrBlank()) {
        detectedName = extractChannelTitle(html)
      }
      extractVideosFromHtml(html, defaultIsShort = defaultIsShort).forEach { v ->
        if (v.videoId !in collected) collected[v.videoId] = v
      }
    }

    if (!preloadedHtml.isNullOrBlank()) {
      collectFromHtml(preloadedHtml, defaultIsShort = false)
      if (collected.isEmpty()) {
        notes.add("pre:0/${preloadedHtml.length}")
      }
    }

    val candidatePages: List<Pair<String, Boolean>> = if (isRealUcId) {
      listOf(
        "https://www.youtube.com/channel/$channelId/videos?hl=id&gl=ID" to false,
        "https://www.youtube.com/channel/$channelId/shorts?hl=id&gl=ID" to true,
        "https://www.youtube.com/channel/$channelId?hl=id&gl=ID" to false,
      )
    } else {
      listOf(
        "$cleanBase/videos?hl=id&gl=ID" to false,
        "$cleanBase/shorts?hl=id&gl=ID" to true,
        "$cleanBase?hl=id&gl=ID" to false,
      )
    }

    for ((pageUrl, isShortsTab) in candidatePages) {
      if (collected.isNotEmpty()) break
      val resp = httpGet(pageUrl, isXml = false)
      if (resp != null) {
        lastStatusCode = resp.code
        if (resp.code in 200..299 && resp.body.isNotBlank()) {
          collectFromHtml(resp.body, defaultIsShort = isShortsTab)
          if (collected.isEmpty()) {
            val isConsent = resp.body.contains("consent.youtube.com", ignoreCase = true)
            val hasInit = INITIAL_DATA_MARKERS.any { resp.body.contains(it) }
            notes.add("${if (isShortsTab) "sh" else "pg"}:${resp.code}/init=$hasInit/c=$isConsent")
          }
        } else {
          notes.add("pg:${resp.code}")
        }
      } else {
        notes.add("pg:err")
      }
    }

    if (collected.isNotEmpty()) {
      return ChannelFetchResult.Success(
        FetchedChannelFeed(
          channelId = channelId,
          channelName = detectedName?.takeIf { it.isNotBlank() } ?: "Channel YouTube",
          sourceUrl = sourceUrl,
          videos = collected.values.toList(),
        )
      )
    }

    val codePart = lastStatusCode?.let { "HTTP $it" } ?: "tanpa respons"
    val notePart = if (notes.isNotEmpty()) " · ${notes.take(3).joinToString(",")}" else ""
    return ChannelFetchResult.Error(
      "Tidak ada video publik yang terbaca ($codePart$notePart). Pastikan channel memiliki video publik."
    )
  }

  /**
   * Extracts balanced JSON object right after a JS assignment marker (handles nested braces
   * and quoted strings safely — avoids brittle regex truncation on huge ytInitialData payloads).
   */
  private fun extractBalancedJsonAfter(html: String, marker: String): String? {
    val markerIdx = html.indexOf(marker)
    if (markerIdx < 0) return null
    var start = markerIdx + marker.length
    while (start < html.length && html[start].isWhitespace()) start++
    if (start >= html.length || html[start] != '{') return null

    var depth = 0
    var inString = false
    var escaped = false

    for (i in start until html.length) {
      val ch = html[i]
      if (inString) {
        if (escaped) {
          escaped = false
        } else if (ch == '\\') {
          escaped = true
        } else if (ch == '"') {
          inString = false
        }
      } else {
        when (ch) {
          '"' -> inString = true
          '{' -> depth++
          '}' -> {
            depth--
            if (depth == 0) {
              return html.substring(start, i + 1)
            }
          }
        }
      }
    }
    return null
  }

  private fun extractVideosFromHtml(
    html: String,
    defaultIsShort: Boolean = false,
  ): List<FetchedChannelVideo> {
    val result = linkedMapOf<String, FetchedChannelVideo>()
    val now = System.currentTimeMillis()
    var orderIndex = 0L
    val nextTs = {
      orderIndex++
      now - orderIndex * 60_000L
    }

    // Primary: Parse balanced ytInitialData JSON properly
    for (marker in INITIAL_DATA_MARKERS) {
      val jsonStr = extractBalancedJsonAfter(html, marker) ?: continue
      val parsed = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
      walkJsonForVideos(parsed, result, defaultIsShort, nextTs)
      if (result.isNotEmpty()) break
    }

    // Secondary: Light window-based fallback when YouTube uses an unfamiliar wrapper
    if (result.isEmpty()) {
      for (match in FALLBACK_VIDEO_ID_REGEX.findAll(html)) {
        val vid = match.groupValues.getOrNull(1)?.trim().orEmpty()
        if (!VIDEO_ID_REGEX.matches(vid) || vid in result) continue
        val windowStart = match.range.last
        val windowEnd = (windowStart + 1400).coerceAtMost(html.length)
        val snippet = html.substring(windowStart, windowEnd)
        val titleCandidate = FALLBACK_TITLE_IN_WINDOW_REGEX.findAll(snippet)
          .map { unescapeJsonString(it.groupValues.getOrNull(1).orEmpty()) }
          .firstOrNull { candidate ->
            candidate.length >= 4 &&
              !candidate.startsWith("http", ignoreCase = true) &&
              !candidate.contains("Subscribe", ignoreCase = true) &&
              !candidate.contains("Berlangganan", ignoreCase = true) &&
              !candidate.contains("Tonton nanti", ignoreCase = true) &&
              !candidate.contains("Watch later", ignoreCase = true) &&
              !candidate.all { it.isDigit() || it == ':' || it == '.' }
          }
          .orEmpty()
        if (titleCandidate.isNotBlank()) {
          result[vid] = FetchedChannelVideo(
            videoId = vid,
            title = titleCandidate,
            url = if (defaultIsShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
            isShort = defaultIsShort,
            publishedAt = nextTs(),
          )
          if (result.size >= 25) break
        }
      }
    }

    return result.values.toList()
  }

  private fun walkJsonForVideos(
    node: Any?,
    out: LinkedHashMap<String, FetchedChannelVideo>,
    defaultIsShort: Boolean,
    nextTimestamp: () -> Long,
  ) {
    if (out.size >= 30 || node == null) return
    when (node) {
      is JSONObject -> {
        // 1) Classic & grid renderers
        val classic = node.optJSONObject("videoRenderer")
          ?: node.optJSONObject("gridVideoRenderer")
          ?: node.optJSONObject("playlistVideoRenderer")
          ?: node.optJSONObject("compactVideoRenderer")
          ?: node.optJSONObject("videoWithContextRenderer")
          ?: node.optJSONObject("reelItemRenderer")
        if (classic != null) {
          val vid = classic.optString("videoId", "").trim()
          if (VIDEO_ID_REGEX.matches(vid) && vid !in out) {
            val title = readTitleFromRenderer(classic)
            val isShort = defaultIsShort ||
              node.has("reelItemRenderer") ||
              classic.optJSONObject("navigationEndpoint")?.has("reelWatchEndpoint") == true
            if (title.isNotBlank()) {
              out[vid] = FetchedChannelVideo(
                videoId = vid,
                title = title,
                url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
                isShort = isShort,
                publishedAt = nextTimestamp(),
              )
            }
          }
          return
        }

        // 2) Modern YouTube Shorts renderer (shortsLockupViewModel)
        val shortsVm = node.optJSONObject("shortsLockupViewModel")
        if (shortsVm != null) {
          val vid = shortsVm.optJSONObject("onTap")
            ?.optJSONObject("innertubeCommand")
            ?.optJSONObject("reelWatchEndpoint")
            ?.optString("videoId", "")
            ?.trim()
            .orEmpty()
          if (VIDEO_ID_REGEX.matches(vid) && vid !in out) {
            val title = shortsVm.optJSONObject("overlayMetadata")
              ?.optJSONObject("primaryText")
              ?.optString("content", "")
              ?.trim()
              ?.takeIf { it.isNotEmpty() }
              ?: shortsVm.optString("accessibilityText", "")
                .substringBefore(", ")
                .trim()
            if (title.isNotBlank()) {
              out[vid] = FetchedChannelVideo(
                videoId = vid,
                title = title,
                url = "https://www.youtube.com/shorts/$vid",
                isShort = true,
                publishedAt = nextTimestamp(),
              )
            }
          }
          return
        }

        // 3) Modern YouTube lockupViewModel
        val lockup = node.optJSONObject("lockupViewModel")
        if (lockup != null) {
          val vid = lockup.optString("contentId", "").trim()
          if (VIDEO_ID_REGEX.matches(vid) && vid !in out) {
            val title = lockup.optJSONObject("metadata")
              ?.optJSONObject("lockupMetadataViewModel")
              ?.optJSONObject("title")
              ?.optString("content", "")
              ?.trim()
              .orEmpty()
            val isShort = defaultIsShort ||
              lockup.optString("contentType", "").contains("SHORT", ignoreCase = true)
            if (title.isNotBlank()) {
              out[vid] = FetchedChannelVideo(
                videoId = vid,
                title = title,
                url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
                isShort = isShort,
                publishedAt = nextTimestamp(),
              )
            }
          }
          return
        }

        val keys = node.keys()
        while (keys.hasNext()) {
          val key = keys.next()
          if (key == "trackingParams" || key == "clickTrackingParams" || key == "thumbnail" || key == "serviceTrackingParams") continue
          walkJsonForVideos(node.opt(key), out, defaultIsShort, nextTimestamp)
          if (out.size >= 30) return
        }
      }
      is JSONArray -> {
        for (i in 0 until node.length()) {
          walkJsonForVideos(node.opt(i), out, defaultIsShort, nextTimestamp)
          if (out.size >= 30) return
        }
      }
    }
  }

  private fun readTitleFromRenderer(obj: JSONObject): String {
    val titleObj = obj.optJSONObject("title")
    if (titleObj != null) {
      val simple = titleObj.optString("simpleText", "").trim()
      if (simple.isNotEmpty()) return simple
      val content = titleObj.optString("content", "").trim()
      if (content.isNotEmpty()) return content
      val runs = titleObj.optJSONArray("runs")
      if (runs != null && runs.length() > 0) {
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
          sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
        }
        val combined = sb.toString().trim()
        if (combined.isNotEmpty()) return combined
      }
    }
    val headline = obj.optJSONObject("headline")
    if (headline != null) {
      val simple = headline.optString("simpleText", "").trim()
      if (simple.isNotEmpty()) return simple
      val runs = headline.optJSONArray("runs")
      if (runs != null && runs.length() > 0) {
        val text = runs.optJSONObject(0)?.optString("text", "").orEmpty().trim()
        if (text.isNotEmpty()) return text
      }
    }
    return ""
  }

  private fun unescapeJsonString(raw: String): String {
    return raw
      .replace("\\\"", "\"")
      .replace("\\n", " ")
      .replace("\\/", "/")
      .replace("\\u0026", "&")
      .replace("\\u003d", "=")
      .replace("\\\\", "\\")
      .trim()
  }

  private fun extractChannelId(html: String): String? {
    for (pattern in CHANNEL_ID_PATTERNS) {
      val match = pattern.find(html)
      val id = match?.groupValues?.getOrNull(1)
      if (!id.isNullOrBlank()) return id
    }
    return null
  }

  private fun extractChannelTitle(html: String): String? {
    val og = OG_TITLE_REGEX.find(html)
      ?.groupValues
      ?.getOrNull(1)
      ?.replace("&amp;", "&")
      ?.replace("&quot;", "\"")
      ?.replace("&#39;", "'")
      ?.removeSuffix(" - YouTube")
      ?.trim()
      ?.takeIf { it.isNotEmpty() && !it.equals("YouTube", ignoreCase = true) }
    if (og != null) return og

    return TITLE_TAG_REGEX.find(html)
      ?.groupValues
      ?.getOrNull(1)
      ?.replace("&amp;", "&")
      ?.replace("&#39;", "'")
      ?.removeSuffix(" - YouTube")
      ?.trim()
      ?.takeIf { it.isNotEmpty() && !it.equals("YouTube", ignoreCase = true) }
  }

  private fun parseAtomFeed(
    xml: String,
    channelId: String,
    sourceUrl: String,
    fallbackName: String?,
  ): FetchedChannelFeed {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setInput(StringReader(xml))

    val feedTitleBuf = StringBuilder()
    var feedTitleCaptured = false
    val videos = mutableListOf<FetchedChannelVideo>()

    var inEntry = false
    var currentTag = ""
    val videoIdBuf = StringBuilder()
    val titleBuf = StringBuilder()
    val publishedBuf = StringBuilder()
    var titleDone = false
    var linkHref: String? = null

    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
      when (eventType) {
        XmlPullParser.START_TAG -> {
          val name = parser.name ?: ""
          currentTag = name
          if (name == "entry") {
            inEntry = true
            videoIdBuf.setLength(0)
            titleBuf.setLength(0)
            publishedBuf.setLength(0)
            titleDone = false
            linkHref = null
          } else if (inEntry && name == "link") {
            val rel = parser.getAttributeValue(null, "rel")
            val href = parser.getAttributeValue(null, "href")
            if ((rel == null || rel == "alternate") && !href.isNullOrBlank()) {
              linkHref = href
            }
          }
        }

        XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
          val text = parser.text.orEmpty()
          if (text.isNotEmpty()) {
            if (!inEntry && currentTag == "title" && !feedTitleCaptured) {
              feedTitleBuf.append(text)
            } else if (inEntry) {
              when (currentTag) {
                "videoId" -> videoIdBuf.append(text)
                "title" -> if (!titleDone) titleBuf.append(text)
                "published" -> publishedBuf.append(text)
              }
            }
          }
        }

        XmlPullParser.END_TAG -> {
          val name = parser.name ?: ""
          if (!inEntry && name == "title" && feedTitleBuf.isNotBlank()) {
            feedTitleCaptured = true
          }
          if (inEntry && name == "title" && titleBuf.isNotBlank()) {
            titleDone = true
          }
          if (name == "entry") {
            val vid = videoIdBuf.toString().trim()
            if (vid.isNotEmpty()) {
              val href = linkHref ?: "https://www.youtube.com/watch?v=$vid"
              val isShort = href.contains("/shorts/", ignoreCase = true)
              val cleanTitle = titleBuf.toString().trim().ifBlank { "Video ($vid)" }
              videos.add(
                FetchedChannelVideo(
                  videoId = vid,
                  title = cleanTitle,
                  url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
                  isShort = isShort,
                  publishedAt = parseIsoDate(publishedBuf.toString().trim()),
                )
              )
            }
            inEntry = false
          }
          currentTag = ""
        }
      }
      eventType = parser.next()
    }

    val resolvedName = feedTitleBuf.toString().trim().takeIf { it.isNotBlank() }
      ?: fallbackName?.takeIf { it.isNotBlank() }
      ?: "Channel YouTube"

    return FetchedChannelFeed(
      channelId = channelId,
      channelName = resolvedName,
      sourceUrl = sourceUrl,
      videos = videos.sortedByDescending { it.publishedAt },
    )
  }

  private fun parseIsoDate(raw: String?): Long {
    if (raw.isNullOrBlank()) return System.currentTimeMillis()
    val cleaned = raw.trim().replace(Regex("([+-]\\d\\d):(\\d\\d)$"), "$1$2")
    val attempts =
      listOf(
        cleaned to "yyyy-MM-dd'T'HH:mm:ssZ",
        raw.trim() to "yyyy-MM-dd'T'HH:mm:ss'Z'",
        raw.trim() to "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
      )
    for ((value, pattern) in attempts) {
      try {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = sdf.parse(value)
        if (date != null) return date.time
      } catch (_: Exception) {
        // try next format
      }
    }
    return System.currentTimeMillis()
  }

  private data class HttpResponse(val code: Int, val body: String)

  private fun httpGet(urlString: String, isXml: Boolean): HttpResponse? {
    var conn: HttpURLConnection? = null
    return try {
      var currentUrl = urlString
      var redirects = 0
      while (redirects < 6) {
        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          instanceFollowRedirects = false
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
          setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
          setRequestProperty("Accept-Encoding", "gzip")
          if (isXml) {
            setRequestProperty("Accept", "application/atom+xml, application/xml, text/xml, */*")
          } else {
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            setRequestProperty("Cookie", "CONSENT=PENDING+987; SOCS=CAESHAgBEhJnd3NfMjAyNDAxMTUtMF9SQzIaAmVuIAEaBgiA_LyaBg")
          }
        }
        val code = conn.responseCode
        if (code in 300..399) {
          val next = conn.getHeaderField("Location")
          conn.disconnect()
          if (next.isNullOrBlank()) return HttpResponse(code, "")
          currentUrl = if (next.startsWith("http")) next else URL(URL(currentUrl), next).toString()
          redirects++
          continue
        }
        val stream: InputStream? = if (code in 200..299) conn.inputStream else conn.errorStream
        val encoding = conn.contentEncoding?.lowercase().orEmpty()
        val body = if (stream != null) {
          val decoded = if (encoding.contains("gzip")) GZIPInputStream(stream) else stream
          decoded.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
          ""
        }
        return HttpResponse(code, body)
      }
      null
    } catch (_: Exception) {
      null
    } finally {
      conn?.disconnect()
    }
  }
}
