package com.cinevault.tv.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun versionComparisonHandlesStandardAndMultiDigitSemver() {
        assertTrue(AppVersionComparator.isNewerVersion("v1.0.9", "1.0.8"))
        assertTrue(AppVersionComparator.isNewerVersion("1.10.0", "1.9.9"))
        assertTrue(AppVersionComparator.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(AppVersionComparator.isNewerVersion("v1.0.8", "1.0.8"))
        assertFalse(AppVersionComparator.isNewerVersion("v1.0.7", "1.0.8"))
        assertFalse(AppVersionComparator.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun versionComparisonTreatsStableNewerThanSameCorePrerelease() {
        assertTrue(AppVersionComparator.isNewerVersion("v1.1.0", "1.1.0-beta1"))
        assertFalse(AppVersionComparator.isNewerVersion("v1.1.0-beta1", "1.1.0"))
    }

    @Test
    fun parseGitHubReleaseJsonSelectsReleaseApkAndMetadata() {
        val sampleJson = """
            {
              "tag_name": "v1.0.9",
              "name": "CineVault TV v1.0.9",
              "draft": false,
              "body": "Added in-app update checker.",
              "published_at": "2026-12-30T16:00:00Z",
              "html_url": "https://github.com/Debjoymon/Cinevault-Netflix-/releases/tag/v1.0.9",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://example.com/checksums.txt"
                },
                {
                  "name": "CineVault-AndroidTV-v1.0.9-debug.apk",
                  "size": 20000000,
                  "browser_download_url": "https://example.com/debug.apk"
                },
                {
                  "name": "CineVault-AndroidTV-v1.0.9-release.apk",
                  "size": 15000000,
                  "browser_download_url": "https://example.com/release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateChecker.parseGitHubReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.0.9", parsed!!.tagName)
        assertEquals("1.0.9", parsed.versionName)
        assertEquals("CineVault-AndroidTV-v1.0.9-release.apk", parsed.apkFileName)
        assertEquals("https://example.com/release.apk", parsed.apkDownloadUrl)
        assertEquals(15000000L, parsed.apkSizeBytes)
        assertEquals("Added in-app update checker.", parsed.releaseNotes)
    }

    @Test
    fun parseGitHubReleaseJsonRejectsDraftOrMissingApk() {
        val draftJson = """{"tag_name":"v1.0.9","draft":true,"assets":[{"name":"app.apk","browser_download_url":"https://example.com/app.apk"}]}"""
        assertNull(AppUpdateChecker.parseGitHubReleaseJson(draftJson))

        val noApkJson = """{"tag_name":"v1.0.9","draft":false,"assets":[{"name":"notes.txt","browser_download_url":"https://example.com/notes.txt"}]}"""
        assertNull(AppUpdateChecker.parseGitHubReleaseJson(noApkJson))
    }

    @Test
    fun parseLatestReleaseTagAndExpandedAssetsBypassApiLimits() {
        val webJson = """{"id":504175447,"tag_name":"v1.0.10","update_url":"/Debjoymon/Cinevault-Netflix-/releases/tag/v1.0.10"}"""
        assertEquals(
            "v1.0.10",
            AppUpdateChecker.parseLatestReleaseTag(webJson, "https://github.com/Debjoymon/Cinevault-Netflix-/releases/tag/v1.0.10")
        )
        assertEquals(
            "v1.0.10",
            AppUpdateChecker.parseLatestReleaseTag("", "https://github.com/Debjoymon/Cinevault-Netflix-/releases/tag/v1.0.10")
        )

        val expandedHtml = """
            <ul>
              <li><a href="/Debjoymon/Cinevault-Netflix-/releases/download/v1.0.10/CineVault-AndroidTV-v1.0.10-debug.apk">debug</a></li>
              <li><a href="/Debjoymon/Cinevault-Netflix-/releases/download/v1.0.10/CineVault-AndroidTV-v1.0.10-release.apk">release</a></li>
            </ul>
        """.trimIndent()
        assertEquals(
            "https://github.com/Debjoymon/Cinevault-Netflix-/releases/download/v1.0.10/CineVault-AndroidTV-v1.0.10-release.apk",
            AppUpdateChecker.parseExpandedAssetsApkUrl(expandedHtml)
        )
    }
}
