package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.GitHubReleaseUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("NearBid", appName)
  }

  @Test
  fun `github release updater parses apk asset json`() {
    val sampleJson = """
      {
        "tag_name": "v1.0.14",
        "name": "NearBid v1.0.14",
        "draft": false,
        "html_url": "https://github.com/user/Nearbid/releases/tag/v1.0.14",
        "body": "Fixed Google Sign-In and map view\n\n<!-- versionCode:114 -->",
        "assets": [
          {
            "name": "NearBid-v1.0.14.apk",
            "browser_download_url": "https://github.com/user/Nearbid/releases/download/v1.0.14/NearBid-v1.0.14.apk"
          }
        ]
      }
    """.trimIndent()

    val parsed = GitHubReleaseUpdater.parseReleaseJson(sampleJson)
    assertNotNull(parsed)
    assertEquals(114L, parsed!!.latestVersionCode)
    assertEquals("v1.0.14", parsed.latestVersionName)
    assertEquals("Fixed Google Sign-In and map view", parsed.releaseNotes)
    assertEquals(
      "https://github.com/user/Nearbid/releases/download/v1.0.14/NearBid-v1.0.14.apk",
      parsed.downloadUrl
    )
  }
}
