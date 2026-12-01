package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches the latest published GitHub Release for this repository so APKs installed on
 * physical devices automatically detect new pushes built by GitHub Actions and offer a
 * one-tap APK download update.
 */
object GitHubReleaseUpdater {
    private val VERSION_CODE_MARKER = Regex("<!--\\s*versionCode\\s*:\\s*(\\d+)\\s*-->")
    private val SEMVER_BUILD_TAG = Regex("v?\\d+\\.\\d+\\.(\\d+)")
    private val SIMPLE_VERSION_TAG = Regex("v?(\\d+)")
    private val HTML_COMMENT_REGEX = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)

    suspend fun fetchLatestRelease(githubRepo: String): AppUpdateConfig? = withContext(Dispatchers.IO) {
        val cleanRepo = githubRepo.trim().trim('/')
        if (cleanRepo.isBlank() || !cleanRepo.contains('/')) return@withContext null

        var connection: HttpURLConnection? = null
        try {
            val url = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "NearBid-Android-Updater")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }
            val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
            parseReleaseJson(bodyText)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun parseReleaseJson(jsonText: String): AppUpdateConfig? {
        return try {
            val root = JSONObject(jsonText)
            if (root.optBoolean("draft", false)) return null

            val tagName = root.optString("tag_name", "").trim()
            val releaseTitle = root.optString("name", "").trim()
            val rawBody = root.optString("body", "")
            val htmlUrl = root.optString("html_url", "").trim()

            // Prefer direct .apk release asset download URL so Android opens the APK installer directly
            var apkDownloadUrl: String? = null
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val downloadUrl = asset.optString("browser_download_url", "").trim()
                    if (name.endsWith(".apk", ignoreCase = true) && AppUpdateChecker.isSafeDownloadUrl(downloadUrl)) {
                        apkDownloadUrl = downloadUrl
                        break
                    }
                }
            }
            val finalDownloadUrl = apkDownloadUrl
                ?: htmlUrl.takeIf { AppUpdateChecker.isSafeDownloadUrl(it) }
                ?: ""

            val versionCode = extractVersionCode(tagName = tagName, body = rawBody)
            if (versionCode <= 0L) return null

            val cleanNotes = HTML_COMMENT_REGEX.replace(rawBody, "").trim()
            val versionLabel = tagName.ifBlank { "v$versionCode" }

            AppUpdateConfig(
                latestVersionCode = versionCode,
                latestVersionName = versionLabel,
                minSupportedVersionCode = 1L,
                forceUpdate = false,
                title = if (releaseTitle.isNotBlank()) "Update Available ($releaseTitle)" else "Update Available",
                releaseNotes = cleanNotes.ifBlank { "A newer NearBid build ($versionLabel) is ready to install." },
                downloadUrl = finalDownloadUrl
            )
        } catch (_: Exception) {
            null
        }
    }

    fun extractVersionCode(tagName: String, body: String): Long {
        VERSION_CODE_MARKER.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
        SEMVER_BUILD_TAG.find(tagName)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { runNum ->
            return 100L + runNum
        }
        SIMPLE_VERSION_TAG.find(tagName)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
        return 0L
    }

    /**
     * Merges Firestore appConfig/android with the latest GitHub Release config.
     * Picks the newer versionCode while preserving Firestore forceUpdate / minSupportedVersionCode rules.
     */
    fun mergeUpdateConfigs(
        firestoreConfig: AppUpdateConfig?,
        githubConfig: AppUpdateConfig?
    ): AppUpdateConfig? {
        if (firestoreConfig == null) return githubConfig
        if (githubConfig == null) return firestoreConfig

        return if (githubConfig.latestVersionCode > firestoreConfig.latestVersionCode) {
            githubConfig.copy(
                minSupportedVersionCode = maxOf(
                    firestoreConfig.minSupportedVersionCode,
                    githubConfig.minSupportedVersionCode
                ),
                forceUpdate = firestoreConfig.forceUpdate
            )
        } else {
            firestoreConfig
        }
    }
}
