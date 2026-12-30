package com.example.data.network

import com.example.data.model.AppReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class GitHubUpdateClient(
    private val httpClient: OkHttpClient,
) {
    suspend fun fetchLatestRelease(repoInput: String): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val slug = normalizeRepoSlug(repoInput)
                ?: throw IllegalArgumentException("Enter a valid GitHub repository (owner/repo).")

            val listRequest = Request.Builder()
                .url("https://api.github.com/repos/$slug/releases?per_page=10")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "LunaMusic-Android")
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .get()
                .build()

            val releasesFromList = httpClient.newCall(listRequest).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (response.code == 404) {
                    throw IllegalStateException("No published GitHub releases found for $slug yet.")
                }
                if (!response.isSuccessful) {
                    val apiMessage = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                    val detail = if (apiMessage.isNotBlank()) " ($apiMessage)" else ""
                    throw IllegalStateException("GitHub API HTTP ${response.code}$detail")
                }
                val arr = org.json.JSONArray(raw)
                val parsed = mutableListOf<AppReleaseInfo>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    parseReleaseJson(obj, slug)?.let { parsed.add(it) }
                }
                parsed
            }

            if (releasesFromList.isNotEmpty()) {
                val withApk = releasesFromList.filter { it.apkDownloadUrl != null }
                val pool = withApk.ifEmpty { releasesFromList }
                var best = pool.first()
                for (candidate in pool.drop(1)) {
                    if (isNewerVersion(candidate.versionName, best.versionName)) {
                        best = candidate
                    }
                }
                return@runCatching best
            }

            val latestRequest = Request.Builder()
                .url("https://api.github.com/repos/$slug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "LunaMusic-Android")
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .get()
                .build()

            httpClient.newCall(latestRequest).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (response.code == 404) {
                    throw IllegalStateException("No published GitHub releases found for $slug yet.")
                }
                if (!response.isSuccessful) {
                    val apiMessage = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                    val detail = if (apiMessage.isNotBlank()) " ($apiMessage)" else ""
                    throw IllegalStateException("GitHub API HTTP ${response.code}$detail")
                }
                parseReleaseJson(JSONObject(raw), slug)
                    ?: throw IllegalStateException("Latest release for $slug has no version tag.")
            }
        }
    }

    private fun parseReleaseJson(json: JSONObject, slug: String): AppReleaseInfo? {
        val tagName = json.optString("tag_name").trim()
        if (tagName.isBlank()) return null

        val versionName = normalizeVersion(tagName)
        val releaseName = json.optString("name").trim().ifBlank { "Luna Music $tagName" }
        val changelog = json.optString("body").trim()
        val releaseUrl = json.optString("html_url").trim()
            .ifBlank { "https://github.com/$slug/releases/tag/$tagName" }
        val publishedAt = json.optString("published_at").trim()

        val assets = json.optJSONArray("assets")
        var releaseApkUrl: String? = null
        var fallbackApkUrl: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name").trim()
                val downloadUrl = asset.optString("browser_download_url").trim()
                if (assetName.endsWith(".apk", ignoreCase = true) && downloadUrl.startsWith("https://")) {
                    if (assetName.contains("release", ignoreCase = true)) {
                        if (releaseApkUrl == null) releaseApkUrl = downloadUrl
                    } else if (fallbackApkUrl == null) {
                        fallbackApkUrl = downloadUrl
                    }
                }
            }
        }

        return AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseName = releaseName,
            changelog = changelog,
            releaseUrl = releaseUrl,
            apkDownloadUrl = releaseApkUrl ?: fallbackApkUrl,
            publishedAt = publishedAt,
        )
    }

    companion object {
        private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

        fun normalizeRepoSlug(raw: String): String? {
            var trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            trimmed = trimmed
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trim('/')
                .removeSuffix(".git")
            val parts = trimmed.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            val candidate = "${parts[0]}/${parts[1]}"
            return candidate.takeIf { REPO_SLUG_REGEX.matches(it) }
        }

        fun normalizeVersion(version: String): String =
            version.trim().removePrefix("v").removePrefix("V").trim()

        fun isNewerVersion(remoteRaw: String, currentRaw: String): Boolean {
            val remote = normalizeVersion(remoteRaw)
            val current = normalizeVersion(currentRaw)
            if (remote.isBlank() || current.isBlank() || remote.equals(current, ignoreCase = true)) {
                return false
            }

            val remoteCore = remote.substringBefore('-').substringBefore('+')
            val currentCore = current.substringBefore('-').substringBefore('+')

            val rParts = remoteCore.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val cParts = currentCore.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val maxLen = maxOf(rParts.size, cParts.size)

            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }

            // Equal numeric cores: stable (no suffix) is newer than a pre-release (-beta, -rc, etc.)
            val remoteIsPre = remote.contains('-')
            val currentIsPre = current.contains('-')
            if (currentIsPre && !remoteIsPre) return true
            return false
        }
    }
}
