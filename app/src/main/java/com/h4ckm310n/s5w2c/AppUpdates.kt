package com.h4ckm310n.s5w2c

import android.content.Context
import android.util.Xml
import androidx.annotation.MainThread
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

private const val RELEASE_REPOSITORY = "betacat-ha/S5W2C"
internal const val PROJECT_URL = "https://github.com/" + RELEASE_REPOSITORY
private const val LATEST_RELEASE_API = "https://api.github.com/repos/" + RELEASE_REPOSITORY + "/releases/latest"

internal data class ReleaseNotes(val body: String = "", val isHtml: Boolean = false)

internal sealed interface UpdateCheck {
    object Idle : UpdateCheck
    object Checking : UpdateCheck
    object UpToDate : UpdateCheck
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
    private val scope = MainScope()
    private val _state = MutableStateFlow<UpdateCheck>(UpdateCheck.Idle)
    val state = _state.asStateFlow()
    private var manualCheckRequested = false

    fun autoCheckEnabled(context: Context): Boolean =
        preferences(context).getBoolean(AUTO_CHECK, false)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(AUTO_CHECK, enabled).apply()
    }

    @MainThread
    fun check(manual: Boolean) {
        manualCheckRequested = manualCheckRequested || manual
        if (_state.value == UpdateCheck.Checking) return
        _state.value = UpdateCheck.Checking
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { fetchLatestRelease(BuildConfig.VERSION_NAME) }
            } catch (_: IOException) {
                UpdateCheck.Failed
            } catch (_: JSONException) {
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

private fun fetchLatestRelease(installedVersion: String): UpdateCheck {
    val apiResult = githubRequest(LATEST_RELEASE_API) { connection ->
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
    return apiResult ?: fetchFromReleaseFeed(installedVersion)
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

private fun fetchFromReleaseFeed(installedVersion: String): UpdateCheck {
    // The project release page and feed are available when the anonymous REST API is rate-limited.
    val latestUrl = "$PROJECT_URL/releases/latest"
    val releaseUrl = githubRequest(latestUrl, followRedirects = false) { connection ->
        val location = connection.getHeaderField("Location")
        if (connection.responseCode !in 300..399 || location == null) {
            throw IOException("GitHub did not identify the latest release")
        }
        URL(URL(latestUrl), location).toExternalForm()
    }
    val releasePrefix = "$PROJECT_URL/releases/tag/"
    if (!releaseUrl.startsWith(releasePrefix)) throw IOException("Unexpected GitHub release URL")
    val tag = releaseUrl.removePrefix(releasePrefix)
    val version = newerReleaseVersion(tag, installedVersion) ?: return UpdateCheck.UpToDate

    val notes = try {
        githubRequest("$PROJECT_URL/releases.atom") { connection ->
            connection.inputStream.use { readReleaseNotes(it, releaseUrl) }
        }
    } catch (_: IOException) {
        ReleaseNotes()
    } catch (_: XmlPullParserException) {
        ReleaseNotes()
    }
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
    return UpdateCheck.Available(version, notes, releaseUrl, apkUrl.takeIf { hasApk })
}

internal fun readReleaseNotes(input: InputStream, releaseUrl: String): ReleaseNotes {
    val parser = Xml.newPullParser().apply { setInput(input, null) }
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
            XmlPullParser.END_TAG -> if (parser.name == "entry" && entryUrl == releaseUrl) {
                return content
            }
        }
        parser.next()
    }
    return ReleaseNotes()
}

private val releaseVersion = Regex("""(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:\.(0|[1-9][0-9]*))?""")

private fun versionParts(version: String) = releaseVersion.matchEntire(version)?.let { match ->
    (1..3).map { match.groupValues[it].ifEmpty { "0" }.toBigInteger() }
} ?: throw IOException("Unsupported version: $version")

private fun newerReleaseVersion(tag: String, installedVersion: String): String? {
    if (!tag.startsWith("v")) throw IOException("Unsupported release tag: $tag")
    val version = tag.removePrefix("v")
    val installed = versionParts(installedVersion)
    val latest = versionParts(version)
    val firstDifference = latest.indices.firstOrNull { latest[it] != installed[it] } ?: return null
    return version.takeIf { latest[firstDifference] > installed[firstDifference] }
}

internal fun parseLatestRelease(release: JSONObject, installedVersion: String): UpdateCheck {
    if (release.optBoolean("draft") || release.optBoolean("prerelease")) return UpdateCheck.UpToDate
    val tag = release.getString("tag_name")
    val version = newerReleaseVersion(tag, installedVersion) ?: return UpdateCheck.UpToDate

    val apkName = "S5W2C-$tag.apk"
    val assets = release.optJSONArray("assets")
    val hasApk = assets != null && (0 until assets.length()).any { index ->
        val asset = assets.optJSONObject(index)
        asset?.optString("name") == apkName && asset.optString("state") == "uploaded"
    }
    return UpdateCheck.Available(
        version = version,
        notes = ReleaseNotes(if (release.isNull("body")) "" else release.optString("body").trim()),
        releaseUrl = "$PROJECT_URL/releases/tag/$tag",
        apkUrl = if (hasApk) "$PROJECT_URL/releases/download/$tag/$apkName" else null
    )
}
