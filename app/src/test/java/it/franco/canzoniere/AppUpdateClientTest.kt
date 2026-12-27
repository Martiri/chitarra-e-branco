package it.franco.canzoniere

import it.franco.canzoniere.util.AppUpdateClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateClientTest {

    @Test
    fun isRemoteNewer_comparesNumericSegmentsCorrectly() {
        assertTrue(AppUpdateClient.isRemoteNewer("1.4.1", "1.4.2"))
        assertTrue(AppUpdateClient.isRemoteNewer("1.4.1", "1.5.0"))
        assertTrue(AppUpdateClient.isRemoteNewer("1.4.1", "2.0.0"))
        assertTrue(AppUpdateClient.isRemoteNewer("2.1.2", "2.1.10"))
        assertTrue(AppUpdateClient.isRemoteNewer("v1.4.1", "v1.4.2"))
        assertTrue(AppUpdateClient.isRemoteNewer("1.4", "1.4.1"))
        assertTrue(AppUpdateClient.isRemoteNewer("1.4.1-beta", "1.4.2"))

        assertFalse(AppUpdateClient.isRemoteNewer("1.4.1", "1.4.1"))
        assertFalse(AppUpdateClient.isRemoteNewer("1.4.2", "1.4.1"))
        assertFalse(AppUpdateClient.isRemoteNewer("2.1.10", "2.1.2"))
        assertFalse(AppUpdateClient.isRemoteNewer("1.4.1", ""))
        assertFalse(AppUpdateClient.isRemoteNewer("1.4.1", "invalid"))
    }

    @Test
    fun parseReleaseJson_prefersVersionedCanzoniereApk() {
        val json = """
            {
              "tag_name": "v1.5.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Martiri/chitarra-e-branco/releases/tag/v1.5.0",
              "body": "### Chitarra e Branco v1.5.0\n\n- R8 enabled\n- Auto update",
              "assets": [
                {
                  "name": "chitarra-e-branco-release.apk",
                  "browser_download_url": "https://github.com/Martiri/chitarra-e-branco/releases/download/v1.5.0/chitarra-e-branco-release.apk"
                },
                {
                  "name": "Chitarra_e_Branco_v1.5.0.apk",
                  "browser_download_url": "https://github.com/Martiri/chitarra-e-branco/releases/download/v1.5.0/Chitarra_e_Branco_v1.5.0.apk"
                }
              ]
            }
        """.trimIndent()

        val result = AppUpdateClient.parseReleaseJson(json, "1.4.2")
        assertNotNull(result)
        assertEquals("1.5.0", result?.latestVersion)
        assertEquals(
            "https://github.com/Martiri/chitarra-e-branco/releases/download/v1.5.0/Chitarra_e_Branco_v1.5.0.apk",
            result?.downloadUrl
        )
        assertEquals("https://github.com/Martiri/chitarra-e-branco/releases/tag/v1.5.0", result?.releasePageUrl)
        assertEquals("Chitarra e Branco v1.5.0\n- R8 enabled\n- Auto update", result?.releaseNotes)
    }

    @Test
    fun parseReleaseJson_fallsBackToHtmlUrlWhenNoApkAsset() {
        val json = """
            {
              "tag_name": "v1.5.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Martiri/chitarra-e-branco/releases/tag/v1.5.0",
              "body": "",
              "assets": []
            }
        """.trimIndent()

        val result = AppUpdateClient.parseReleaseJson(json, "1.4.2")
        assertNotNull(result)
        assertEquals("https://github.com/Martiri/chitarra-e-branco/releases/tag/v1.5.0", result?.downloadUrl)
    }

    @Test
    fun parseReleaseJson_ignoresDraftPrereleaseAndOlderVersions() {
        val draftJson = """{"tag_name":"v9.0.0","draft":true,"prerelease":false,"assets":[]}"""
        val preJson = """{"tag_name":"v9.0.0","draft":false,"prerelease":true,"assets":[]}"""
        val sameJson = """{"tag_name":"v1.4.2","draft":false,"prerelease":false,"assets":[]}"""
        val olderJson = """{"tag_name":"v1.4.1","draft":false,"prerelease":false,"assets":[]}"""

        assertNull(AppUpdateClient.parseReleaseJson(draftJson, "1.4.2"))
        assertNull(AppUpdateClient.parseReleaseJson(preJson, "1.4.2"))
        assertNull(AppUpdateClient.parseReleaseJson(sameJson, "1.4.2"))
        assertNull(AppUpdateClient.parseReleaseJson(olderJson, "1.4.2"))
    }
}
