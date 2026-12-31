package com.example.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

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
 * Fetches videos directly from a YouTube channel's official public Atom RSS feed
 * (https://www.youtube.com/feeds/videos.xml?channel_id=UC...) without requiring
 * login, API keys, or an external proxy server.
 */
object YouTubeChannelFetcher {
  private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
  private const val CONNECT_TIMEOUT_MS = 12_000
  private const val READ_TIMEOUT_MS = 15_000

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

  suspend fun fetchChannel(parsed: ParsedYouTubeLink): ChannelFetchResult =
    withContext(Dispatchers.IO) {
      try {
        var resolvedChannelId = parsed.channelId
        var fallbackChannelName: String? = null

        if (resolvedChannelId.isNullOrBlank()) {
          val pageHtml = httpGet(parsed.normalizedUrl)
            ?: return@withContext ChannelFetchResult.Error(
              "Gagal terhubung ke halaman channel YouTube. Periksa koneksi internet Anda."
            )

          resolvedChannelId = extractChannelId(pageHtml)
          fallbackChannelName = extractOgTitle(pageHtml)

          if (resolvedChannelId.isNullOrBlank()) {
            return@withContext ChannelFetchResult.Error(
              "ID channel tidak ditemukan dari tautan tersebut. Pastikan link mengarah ke halaman channel YouTube yang valid."
            )
          }
        }

        fetchByChannelId(
          channelId = resolvedChannelId,
          sourceUrl = parsed.normalizedUrl,
          fallbackName = fallbackChannelName ?: parsed.channelHandle?.removePrefix("@"),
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
      val feedUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
      val xml = httpGet(feedUrl)
        ?: return@withContext ChannelFetchResult.Error(
          "Feed video channel tidak dapat diakses saat ini. Coba beberapa saat lagi."
        )

      try {
        val parsedFeed = parseAtomFeed(xml, channelId, sourceUrl, fallbackName)
        if (parsedFeed.videos.isEmpty()) {
          ChannelFetchResult.Error(
            "Channel ditemukan (${parsedFeed.channelName}), tetapi belum ada video publik di feed RSS."
          )
        } else {
          ChannelFetchResult.Success(parsedFeed)
        }
      } catch (_: Exception) {
        ChannelFetchResult.Error("Gagal membaca daftar video dari feed RSS channel.")
      }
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

  private fun httpGet(urlString: String): String? {
    var conn: HttpURLConnection? = null
    return try {
      var currentUrl = urlString
      var redirects = 0
      while (redirects < 5) {
        conn =
          (URL(currentUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
            setRequestProperty("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+417")
          }
        val code = conn.responseCode
        if (code in 300..399) {
          val next = conn.getHeaderField("Location")
          conn.disconnect()
          if (next.isNullOrBlank()) return null
          currentUrl = if (next.startsWith("http")) next else URL(URL(currentUrl), next).toString()
          redirects++
          continue
        }
        if (code !in 200..299) {
          conn.disconnect()
          return null
        }
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      }
      null
    } catch (_: Exception) {
      null
    } finally {
      conn?.disconnect()
    }
  }
}
