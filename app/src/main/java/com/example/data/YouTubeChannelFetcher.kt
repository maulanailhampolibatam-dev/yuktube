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
 * resilient 3-tier strategy:
 * 1) Official Atom RSS feed (?channel_id=UC...)
 * 2) Uploads playlist Atom RSS feed (?playlist_id=UU...)
 * 3) Direct channel HTML ytInitialData parser (/videos & @handle page HTML)
 */
object YouTubeChannelFetcher {
  private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
  private const val CONNECT_TIMEOUT_MS = 10_000
  private const val READ_TIMEOUT_MS = 14_000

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

  private val INITIAL_DATA_REGEX_LIST =
    listOf(
      Regex("""var\s+ytInitialData\s*=\s*(\{.+?\});\s*</script>""", RegexOption.DOT_MATCHES_ALL),
      Regex("""window\["ytInitialData"\]\s*=\s*(\{.+?\});""", RegexOption.DOT_MATCHES_ALL),
      Regex("""ytInitialData\s*=\s*(\{.+?\});\s*(?:var|window|</script>)""", RegexOption.DOT_MATCHES_ALL),
    )

  private val FALLBACK_VIDEO_PAIR_REGEX =
    Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})".{0,420}?"title"\s*:\s*\{\s*"runs"\s*:\s*\[\s*\{\s*"text"\s*:\s*"([^"\\]*(?:\\.[^"\\]*)*)"""", RegexOption.DOT_MATCHES_ALL)

  suspend fun fetchChannel(parsed: ParsedYouTubeLink): ChannelFetchResult =
    withContext(Dispatchers.IO) {
      try {
        var resolvedChannelId = parsed.channelId
        var fallbackChannelName: String? = null
        var cachedPageHtml: String? = null

        if (resolvedChannelId.isNullOrBlank()) {
          val pageUrl = parsed.normalizedUrl.trimEnd('/') + "/videos"
          val pageResp = httpGet(pageUrl, isXml = false)
            ?: httpGet(parsed.normalizedUrl, isXml = false)
          if (pageResp == null || pageResp.body.isBlank()) {
            return@withContext ChannelFetchResult.Error(
              "Gagal terhubung ke halaman channel YouTube. Periksa koneksi internet Anda."
            )
          }
          cachedPageHtml = pageResp.body
          resolvedChannelId = extractChannelId(cachedPageHtml)
          fallbackChannelName = extractOgTitle(cachedPageHtml)

          if (resolvedChannelId.isNullOrBlank()) {
            // Even without UC... ID, try scraping videos straight from the loaded HTML
            val scrapedVideos = extractVideosFromHtml(cachedPageHtml)
            if (scrapedVideos.isNotEmpty()) {
              return@withContext ChannelFetchResult.Success(
                FetchedChannelFeed(
                  channelId = parsed.channelHandle ?: parsed.normalizedUrl,
                  channelName = fallbackChannelName ?: parsed.channelHandle?.removePrefix("@") ?: "Channel YouTube",
                  sourceUrl = parsed.normalizedUrl,
                  videos = scrapedVideos,
                )
              )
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
    val isRealUcId = channelId.startsWith("UC") && channelId.length >= 20

    // Strategy 1: Official channel Atom RSS feed (?channel_id=UC...)
    if (isRealUcId) {
      val rssUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
      val rssResp = httpGet(rssUrl, isXml = true)
      if (rssResp != null) {
        lastStatusCode = rssResp.code
        if (rssResp.code in 200..299 && rssResp.body.contains("<entry>")) {
          val parsed = runCatching {
            parseAtomFeed(rssResp.body, channelId, sourceUrl, fallbackName)
          }.getOrNull()
          if (parsed != null && parsed.videos.isNotEmpty()) {
            return ChannelFetchResult.Success(parsed)
          }
        }
      }

      // Strategy 2: Uploads playlist Atom RSS feed (?playlist_id=UU...)
      val uploadsPlaylistId = "UU" + channelId.removePrefix("UC")
      val playlistRssUrl = "https://www.youtube.com/feeds/videos.xml?playlist_id=$uploadsPlaylistId"
      val playlistResp = httpGet(playlistRssUrl, isXml = true)
      if (playlistResp != null) {
        lastStatusCode = playlistResp.code
        if (playlistResp.code in 200..299 && playlistResp.body.contains("<entry>")) {
          val parsed = runCatching {
            parseAtomFeed(playlistResp.body, channelId, sourceUrl, fallbackName)
          }.getOrNull()
          if (parsed != null && parsed.videos.isNotEmpty()) {
            return ChannelFetchResult.Success(parsed)
          }
        }
      }
    }

    // Strategy 3: Direct HTML ytInitialData parser (reuses preloadedHtml first, then /videos & /shorts)
    val candidateHtmls = mutableListOf<String>()
    if (!preloadedHtml.isNullOrBlank()) {
      candidateHtmls.add(preloadedHtml)
    } else if (isRealUcId) {
      httpGet("https://www.youtube.com/channel/$channelId/videos?hl=id&gl=ID", isXml = false)
        ?.takeIf { it.code in 200..299 && it.body.isNotBlank() }
        ?.let { candidateHtmls.add(it.body) }
    } else {
      val cleanBase = sourceUrl.trimEnd('/')
      httpGet("$cleanBase/videos?hl=id&gl=ID", isXml = false)
        ?.takeIf { it.code in 200..299 && it.body.isNotBlank() }
        ?.let { candidateHtmls.add(it.body) }
    }

    val collected = linkedMapOf<String, FetchedChannelVideo>()
    var detectedName = fallbackName

    for (html in candidateHtmls) {
      if (detectedName.isNullOrBlank()) {
        detectedName = extractOgTitle(html)
      }
      extractVideosFromHtml(html).forEach { v ->
        if (v.videoId !in collected) collected[v.videoId] = v
      }
    }

    // If still empty and we have a UC ID, also try the /videos page explicitly when preloadedHtml was home tab
    if (collected.isEmpty() && preloadedHtml != null && isRealUcId) {
      val videosPage = httpGet("https://www.youtube.com/channel/$channelId/videos?hl=id&gl=ID", isXml = false)
      if (videosPage != null) {
        lastStatusCode = videosPage.code
        if (videosPage.code in 200..299 && videosPage.body.isNotBlank()) {
          if (detectedName.isNullOrBlank()) detectedName = extractOgTitle(videosPage.body)
          extractVideosFromHtml(videosPage.body).forEach { v ->
            if (v.videoId !in collected) collected[v.videoId] = v
          }
        }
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

    val detail = lastStatusCode?.let { " (HTTP $it)" }.orEmpty()
    return ChannelFetchResult.Error(
      "Feed video channel tidak dapat diakses saat ini$detail. Coba beberapa saat lagi."
    )
  }

  private fun extractVideosFromHtml(html: String): List<FetchedChannelVideo> {
    val result = linkedMapOf<String, FetchedChannelVideo>()
    val now = System.currentTimeMillis()
    var orderIndex = 0L

    // Primary: Parse ytInitialData JSON properly
    for (regex in INITIAL_DATA_REGEX_LIST) {
      val match = regex.find(html) ?: continue
      val jsonStr = match.groupValues.getOrNull(1) ?: continue
      val parsed = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
      walkJsonForVideos(parsed, result) {
        orderIndex++
        now - orderIndex * 60_000L
      }
      if (result.isNotEmpty()) break
    }

    // Secondary: Light regex fallback when ytInitialData syntax differs
    if (result.isEmpty()) {
      for (match in FALLBACK_VIDEO_PAIR_REGEX.findAll(html)) {
        val vid = match.groupValues.getOrNull(1)?.trim().orEmpty()
        val rawTitle = match.groupValues.getOrNull(2)?.trim().orEmpty()
        if (vid.length == 11 && vid !in result && rawTitle.isNotEmpty()) {
          val cleanTitle = unescapeJsonString(rawTitle)
          orderIndex++
          result[vid] = FetchedChannelVideo(
            videoId = vid,
            title = cleanTitle,
            url = "https://www.youtube.com/watch?v=$vid",
            isShort = false,
            publishedAt = now - orderIndex * 60_000L,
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
    nextTimestamp: () -> Long,
  ) {
    if (out.size >= 30 || node == null) return
    when (node) {
      is JSONObject -> {
        val renderer = node.optJSONObject("videoRenderer")
          ?: node.optJSONObject("gridVideoRenderer")
          ?: node.optJSONObject("reelItemRenderer")
        if (renderer != null) {
          val vid = renderer.optString("videoId", "").trim()
          if (vid.length == 11 && vid !in out) {
            val title = readTitleFromRenderer(renderer)
            val isShort = node.has("reelItemRenderer") ||
              renderer.optJSONObject("navigationEndpoint")
                ?.has("reelWatchEndpoint") == true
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
          if (key == "trackingParams" || key == "clickTrackingParams" || key == "thumbnail") continue
          walkJsonForVideos(node.opt(key), out, nextTimestamp)
          if (out.size >= 30) return
        }
      }
      is JSONArray -> {
        for (i in 0 until node.length()) {
          walkJsonForVideos(node.opt(i), out, nextTimestamp)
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
    }
    return ""
  }

  private fun unescapeJsonString(raw: String): String {
    return raw
      .replace("\\\"", "\"")
      .replace("\\n", " ")
      .replace("\\/", "/")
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

  private fun extractOgTitle(html: String): String? {
    return OG_TITLE_REGEX.find(html)
      ?.groupValues
      ?.getOrNull(1)
      ?.replace("&amp;", "&")
      ?.replace("&quot;", "\"")
      ?.replace("&#39;", "'")
      ?.removeSuffix(" - YouTube")
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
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

    var feedTitle: String? = null
    val videos = mutableListOf<FetchedChannelVideo>()

    var inEntry = false
    var currentTag = ""
    var videoId: String? = null
    var title: String? = null
    var publishedRaw: String? = null
    var linkHref: String? = null

    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
      when (eventType) {
        XmlPullParser.START_TAG -> {
          val name = parser.name ?: ""
          currentTag = name
          if (name == "entry") {
            inEntry = true
            videoId = null
            title = null
            publishedRaw = null
            linkHref = null
          } else if (inEntry && name == "link") {
            val rel = parser.getAttributeValue(null, "rel")
            val href = parser.getAttributeValue(null, "href")
            if ((rel == null || rel == "alternate") && !href.isNullOrBlank()) {
              linkHref = href
            }
          }
        }

        XmlPullParser.TEXT -> {
          val text = parser.text?.trim().orEmpty()
          if (text.isNotEmpty()) {
            if (!inEntry && currentTag == "title" && feedTitle == null) {
              feedTitle = text
            } else if (inEntry) {
              when (currentTag) {
                "videoId" -> videoId = text
                "title" -> if (title == null) title = text
                "published" -> publishedRaw = text
              }
            }
          }
        }

        XmlPullParser.END_TAG -> {
          if (parser.name == "entry") {
            val vid = videoId
            if (!vid.isNullOrBlank()) {
              val href = linkHref ?: "https://www.youtube.com/watch?v=$vid"
              val isShort = href.contains("/shorts/", ignoreCase = true)
              videos.add(
                FetchedChannelVideo(
                  videoId = vid,
                  title = title?.takeIf { it.isNotBlank() } ?: "Video ($vid)",
                  url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
                  isShort = isShort,
                  publishedAt = parseIsoDate(publishedRaw),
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

    val resolvedName =
      feedTitle?.takeIf { it.isNotBlank() } ?: fallbackName?.takeIf { it.isNotBlank() } ?: "Channel YouTube"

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
