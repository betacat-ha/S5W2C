package com.h4ckm310n.s5w2c

import android.content.Context
import android.util.Xml
import androidx.annotation.MainThread
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

private const val RELEASE_REPOSITORY = "betacat-ha/S5W2C"
internal const val PROJECT_URL = "https://github.com/" + RELEASE_REPOSITORY
private const val RELEASES_API = "https://api.github.com/repos/" + RELEASE_REPOSITORY + "/releases"
private const val RELEASE_TAG_URL = "$PROJECT_URL/releases/tag/"

internal data class ReleaseNotes(val body: String = "", val isHtml: Boolean = false)

internal sealed interface UpdateCheck {
    object Idle : UpdateCheck
    object Checking : UpdateCheck
    object UpToDate : UpdateCheck
    object NoRelease : UpdateCheck
    object Failed : UpdateCheck
    data class Available(
        val version: String,
        val notes: ReleaseNotes,
        val releaseUrl: String,
        val apkUrl: String?
    ) : UpdateCheck
}

internal object AppUpdates {
    private const val AUTO_CHECK = "auto_check"
    private const val CHANNEL = "channel"
    private val scope = MainScope()
    private val _state = MutableStateFlow<UpdateCheck>(UpdateCheck.Idle)
    val state = _state.asStateFlow()
    private var manualCheckRequested = false
    private var checkJob: Job? = null

    fun autoCheckEnabled(context: Context): Boolean =
        preferences(context).getBoolean(AUTO_CHECK, false)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(AUTO_CHECK, enabled).apply()
    }

    fun channel(context: Context): UpdateChannel {
        val saved = preferences(context).getString(CHANNEL, null)
        return UpdateChannel.values().firstOrNull { it.name == saved } ?: UpdateChannel.RELEASE
    }

    @MainThread
    fun setChannel(context: Context, selection: UpdateChannel) {
        if (selection == channel(context)) return
        preferences(context).edit().putString(CHANNEL, selection.name).apply()
        checkJob?.cancel()
        manualCheckRequested = false
        _state.value = UpdateCheck.Idle
    }

    @MainThread
    fun check(context: Context, manual: Boolean) {
        manualCheckRequested = manualCheckRequested || manual
        if (_state.value == UpdateCheck.Checking) return
        val channel = channel(context)
        _state.value = UpdateCheck.Checking
        checkJob = scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { fetchLatestRelease(BuildConfig.VERSION_NAME, channel) }
            } catch (_: IOException) {
                UpdateCheck.Failed
            } catch (_: JSONException) {
                UpdateCheck.Failed
            } catch (_: XmlPullParserException) {
                UpdateCheck.Failed
            }
            _state.value = if (result is UpdateCheck.Available || manualCheckRequested) {
                result
            } else {
                UpdateCheck.Idle
            }
            manualCheckRequested = false
        }
    }

    @MainThread
    fun dismiss() {
        _state.value = UpdateCheck.Idle
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
}

private suspend fun fetchLatestRelease(installedVersion: String, channel: UpdateChannel): UpdateCheck {
    if (channel != UpdateChannel.RELEASE) {
        return fetchPreviewRelease(installedVersion, channel) ?: fetchFromReleaseFeed(installedVersion, channel)
    }
    val apiResult = githubRequest("$RELEASES_API/latest") { connection ->
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        when (val status = connection.responseCode) {
            HttpsURLConnection.HTTP_OK -> {
                val release = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseLatestRelease(JSONObject(release), installedVersion)
            }
            HttpsURLConnection.HTTP_FORBIDDEN, 429 -> null
            else -> throw IOException("GitHub returned HTTP $status")
        }
    }
    return apiResult ?: fetchFromReleaseFeed(installedVersion, channel)
}

private suspend fun fetchPreviewRelease(installedVersion: String, channel: UpdateChannel): UpdateCheck? {
    var page = 1
    while (true) {
        currentCoroutineContext().ensureActive()
        val releases = githubRequest("$RELEASES_API?per_page=100&page=$page") { connection ->
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            when (val status = connection.responseCode) {
                HttpsURLConnection.HTTP_OK -> connection.inputStream.bufferedReader(Charsets.UTF_8)
                    .use { JSONArray(it.readText()) }
                HttpsURLConnection.HTTP_FORBIDDEN, 429 -> null
                else -> throw IOException("GitHub returned HTTP $status")
            }
        } ?: return null

        val result = parseReleaseChannel(releases, installedVersion, channel)
        if (result != UpdateCheck.NoRelease || releases.length() < 100) return result
        page++
    }
}

private inline fun <T> githubRequest(
    url: String,
    method: String = "GET",
    followRedirects: Boolean = true,
    response: (HttpsURLConnection) -> T
): T {
    val connection = (URL(url).openConnection() as HttpsURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 12_000
        instanceFollowRedirects = followRedirects
        requestMethod = method
        setRequestProperty("User-Agent", "S5W2C/${BuildConfig.VERSION_NAME}")
    }
    return try {
        response(connection)
    } finally {
        connection.disconnect()
    }
}

private fun fetchFromReleaseFeed(installedVersion: String, channel: UpdateChannel): UpdateCheck {
    val installed = ReleaseVersion.parse(installedVersion) ?: throw IOException("Unsupported version: $installedVersion")
    if (channel != UpdateChannel.RELEASE) {
        val candidate = latestFeedRelease(fetchFeed(), channel) ?: return UpdateCheck.NoRelease
        return feedUpdate(candidate, installed)
    }

    // The project release page and feed are available when the anonymous REST API is rate-limited.
    val latestUrl = "$PROJECT_URL/releases/latest"
    val releaseUrl = githubRequest(latestUrl, followRedirects = false) { connection ->
        val location = connection.getHeaderField("Location")
        if (connection.responseCode !in 300..399 || location == null) {
            throw IOException("GitHub did not identify the latest release")
        }
        URL(URL(latestUrl), location).toExternalForm()
    }
    val version = versionFromReleaseUrl(releaseUrl) ?: throw IOException("Unexpected GitHub release URL")
    if (version.channel != UpdateChannel.RELEASE || version <= installed) return UpdateCheck.UpToDate

    val notes = try {
        fetchFeed().firstOrNull { it.url == releaseUrl }?.notes ?: ReleaseNotes()
    } catch (_: IOException) {
        ReleaseNotes()
    } catch (_: XmlPullParserException) {
        ReleaseNotes()
    }
    return feedUpdate(FeedRelease(releaseUrl, version, notes), installed)
}

private fun fetchFeed(): List<FeedRelease> =
    githubRequest("$PROJECT_URL/releases.atom") { connection ->
        connection.inputStream.use(::readReleaseFeed)
    }

private fun feedUpdate(release: FeedRelease, installed: ReleaseVersion): UpdateCheck {
    if (release.version <= installed) return UpdateCheck.UpToDate
    val tag = "v${release.version.name}"
    val apkUrl = "$PROJECT_URL/releases/download/$tag/S5W2C-$tag.apk"
    val hasApk = try {
        githubRequest(apkUrl, method = "HEAD", followRedirects = false) { connection ->
            val status = connection.responseCode
            status == HttpsURLConnection.HTTP_OK ||
                (status in 300..399 && connection.getHeaderField("Location") != null)
        }
    } catch (_: IOException) {
        false
    }
    return UpdateCheck.Available(release.version.name, release.notes, release.url, apkUrl.takeIf { hasApk })
}

internal data class FeedRelease(val url: String, val version: ReleaseVersion, val notes: ReleaseNotes)

internal fun latestFeedRelease(releases: List<FeedRelease>, channel: UpdateChannel): FeedRelease? =
    releases.filter { it.version.channel == channel }.maxByOrNull { it.version }

private fun versionFromReleaseUrl(url: String): ReleaseVersion? =
    if (url.startsWith(RELEASE_TAG_URL)) ReleaseVersion.fromTag(url.removePrefix(RELEASE_TAG_URL)) else null

internal fun readReleaseFeed(input: InputStream): List<FeedRelease> {
    val parser = Xml.newPullParser().apply { setInput(input, null) }
    val releases = mutableListOf<FeedRelease>()
    var entryUrl: String? = null
    var content = ReleaseNotes()
    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        when (parser.eventType) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "entry" -> {
                    entryUrl = null
                    content = ReleaseNotes()
                }
                "link" -> if (parser.getAttributeValue(null, "rel") == "alternate") {
                    entryUrl = parser.getAttributeValue(null, "href")
                }
                "content" -> {
                    val isHtml = parser.getAttributeValue(null, "type") == "html"
                    content = ReleaseNotes(parser.nextText().trim(), isHtml = isHtml)
                }
            }
            XmlPullParser.END_TAG -> if (parser.name == "entry") {
                val url = entryUrl
                val version = url?.let(::versionFromReleaseUrl)
                if (url != null && version != null) releases.add(FeedRelease(url, version, content))
            }
        }
        parser.next()
    }
    return releases
}

internal fun parseLatestRelease(release: JSONObject, installedVersion: String): UpdateCheck {
    if (release.optBoolean("draft") || release.optBoolean("prerelease")) return UpdateCheck.UpToDate
    val tag = release.getString("tag_name")
    val version = ReleaseVersion.fromTag(tag) ?: throw IOException("Unsupported release tag: $tag")
    if (version.channel != UpdateChannel.RELEASE) return UpdateCheck.UpToDate
    return apiUpdate(release, version, installedVersion)
}

internal fun parseReleaseChannel(
    releases: JSONArray,
    installedVersion: String,
    channel: UpdateChannel
): UpdateCheck {
    val candidate = (0 until releases.length()).asSequence()
        .mapNotNull(releases::optJSONObject)
        .filter { !it.optBoolean("draft") && it.optBoolean("prerelease") == (channel != UpdateChannel.RELEASE) }
        .mapNotNull { release ->
            val version = ReleaseVersion.fromTag(release.optString("tag_name"))
            if (version?.channel == channel) release to version else null
        }
        .maxByOrNull { (_, version) -> version } ?: return UpdateCheck.NoRelease
    return apiUpdate(candidate.first, candidate.second, installedVersion)
}

private fun apiUpdate(release: JSONObject, version: ReleaseVersion, installedVersion: String): UpdateCheck {
    val installed = ReleaseVersion.parse(installedVersion) ?: throw IOException("Unsupported version: $installedVersion")
    if (version <= installed) return UpdateCheck.UpToDate

    val tag = "v${version.name}"
    val apkName = "S5W2C-$tag.apk"
    val assets = release.optJSONArray("assets")
    val hasApk = assets != null && (0 until assets.length()).any { index ->
        val asset = assets.optJSONObject(index)
        asset?.optString("name") == apkName && asset.optString("state") == "uploaded"
    }
    return UpdateCheck.Available(
        version = version.name,
        notes = ReleaseNotes(if (release.isNull("body")) "" else release.optString("body").trim()),
        releaseUrl = "$RELEASE_TAG_URL$tag",
        apkUrl = if (hasApk) "$PROJECT_URL/releases/download/$tag/$apkName" else null
    )
}
