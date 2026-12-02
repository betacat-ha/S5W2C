package com.h4ckm310n.s5w2c

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppUpdatesTest {
    @Test
    fun findsNewerReleaseAndUsesItsSignedApkAndNotes() {
        val release = release("v2.10").put("body", "What's new").put("assets", JSONArray().put(
            JSONObject().put("name", "S5W2C-v2.10.apk").put("state", "uploaded")
        ))

        assertEquals(
            UpdateCheck.Available(
                "2.10", ReleaseNotes("What's new"), "$PROJECT_URL/releases/tag/v2.10",
                "$PROJECT_URL/releases/download/v2.10/S5W2C-v2.10.apk"
            ),
            parseLatestRelease(release, "2.9.4")
        )
    }

    @Test
    fun skipsEqualOlderAndPrereleaseVersions() {
        assertEquals(UpdateCheck.UpToDate, parseLatestRelease(release("v2.0.0"), "2.0"))
        assertEquals(UpdateCheck.UpToDate, parseLatestRelease(release("v1.9"), "2.0"))
        val prerelease = release("v2.1").put("prerelease", true)
        assertEquals(UpdateCheck.UpToDate, parseLatestRelease(prerelease, "2.0"))
    }

    @Test
    fun keepsReleasePageWithoutTheExpectedApk() {
        val release = release("v2.0.1").put("body", JSONObject.NULL)
        val update = parseLatestRelease(release, "2.0") as UpdateCheck.Available
        assertEquals(ReleaseNotes(), update.notes)
        assertEquals("$PROJECT_URL/releases/tag/v2.0.1", update.releaseUrl)
        assertNull(update.apkUrl)
    }

    @Test
    fun preservesTheHtmlOfTheSelectedReleaseNotesFromTheFeed() {
        val feed = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <link rel="alternate" href="$PROJECT_URL/releases/tag/v3.0-beta"/>
                <content type="html">&lt;p&gt;Preview notes&lt;/p&gt;</content>
              </entry>
              <entry>
                <link rel="alternate" href="$PROJECT_URL/releases/tag/v2.1"/>
                <content type="html">&lt;h2&gt;Stable notes&lt;/h2&gt;&lt;ul&gt;&lt;li&gt;&lt;strong&gt;Fix&lt;/strong&gt;&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        assertEquals(
            ReleaseNotes("<h2>Stable notes</h2><ul><li><strong>Fix</strong></li></ul>", isHtml = true),
            readReleaseNotes(feed.byteInputStream(), "$PROJECT_URL/releases/tag/v2.1")
        )
        assertEquals(ReleaseNotes(), readReleaseNotes(feed.byteInputStream(), "$PROJECT_URL/releases/tag/v2.0"))
    }

    private fun release(tag: String) = JSONObject().put("tag_name", tag)
}
