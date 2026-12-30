package com.cinevault.tv.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cinevault.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val publishedAt: String,
    val htmlUrl: String
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String? = null) : AppUpdateCheckResult
    data class Error(val message: String) : AppUpdateCheckResult
}

sealed interface AppUpdateDownloadState {
    data object Idle : AppUpdateDownloadState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : AppUpdateDownloadState
    data class Error(val message: String) : AppUpdateDownloadState
}

object AppVersionComparator {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('+').trim()

    private fun parseSegments(raw: String): Pair<List<Int>, String?> {
        val cleaned = normalize(raw)
        val dashIdx = cleaned.indexOf('-')
        val core = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val preRelease = if (dashIdx >= 0) cleaned.substring(dashIdx + 1).trim().takeIf { it.isNotEmpty() } else null
        val nums = core.split('.').mapNotNull { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull()
        }
        return nums to preRelease
    }

    /**
     * Returns true strictly when [remoteTag] represents a newer release than [currentVersion].
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val (remoteNums, remotePre) = parseSegments(remoteTag)
        val (currentNums, currentPre) = parseSegments(currentVersion)
        if (remoteNums.isEmpty() || currentNums.isEmpty()) return false

        val maxLen = maxOf(remoteNums.size, currentNums.size)
        for (i in 0 until maxLen) {
            val r = remoteNums.getOrElse(i) { 0 }
            val c = currentNums.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        // Same numeric core: stable release is newer than a pre-release (e.g. 1.1.0 > 1.1.0-beta)
        if (remotePre == null && currentPre != null) return true
        return false
    }
}

object AppUpdateChecker {
    const val DEFAULT_GITHUB_REPO = "Debjoymon/Cinevault-Netflix-"
    private const val UPDATES_CACHE_SUBDIR = "updates"
    private val json = Json { ignoreUnknownKeys = true }

    private val APK_HREF_REGEX = Regex("href=\"([^\"]+\\.apk)\"", RegexOption.IGNORE_CASE)

    internal fun parseLatestReleaseTag(rawJson: String, finalUrl: String): String? {
        val fromJson = runCatching {
            json.parseToJsonElement(rawJson).jsonObject["tag_name"]?.jsonPrimitive?.contentOrNull?.trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }
        if (fromJson != null) return fromJson

        val tagMarker = "/releases/tag/"
        val idx = finalUrl.indexOf(tagMarker)
        if (idx >= 0) {
            return finalUrl.substring(idx + tagMarker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim()
                .takeIf { it.isNotEmpty() }
        }
        return null
    }

    internal fun parseExpandedAssetsApkUrl(html: String): String? {
        val hrefs = APK_HREF_REGEX.findAll(html)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (hrefs.isEmpty()) return null
        val preferred = hrefs.firstOrNull { href ->
            href.contains("release", ignoreCase = true) && !href.contains("debug", ignoreCase = true)
        } ?: hrefs.first()
        return if (preferred.startsWith("http://", ignoreCase = true) || preferred.startsWith("https://", ignoreCase = true)) {
            preferred
        } else {
            "https://github.com${if (preferred.startsWith('/')) preferred else "/$preferred"}"
        }
    }

    internal fun parseGitHubReleaseJson(rawJson: String): AppUpdateInfo? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        if (root["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
        val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (tagName.isEmpty()) return null

        val assets = root["assets"]?.jsonArray.orEmpty().mapNotNull { element ->
            runCatching { element.jsonObject }.getOrNull()
        }
        val apkAsset = selectPreferredApkAsset(assets) ?: return null
        val downloadUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (downloadUrl.isEmpty()) return null
        val fileName = apkAsset["name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "CineVault-AndroidTV-$tagName.apk"
        val sizeBytes = apkAsset["size"]?.jsonPrimitive?.longOrNull ?: 0L

        val title = root["name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "CineVault TV $tagName"
        val notes = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        return AppUpdateInfo(
            tagName = tagName,
            versionName = AppVersionComparator.normalize(tagName),
            releaseTitle = title,
            releaseNotes = notes,
            apkDownloadUrl = downloadUrl,
            apkFileName = sanitizeFileName(fileName),
            apkSizeBytes = sizeBytes,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl
        )
    }

    private fun selectPreferredApkAsset(assets: List<JsonObject>): JsonObject? {
        val apkAssets = assets.filter { asset ->
            val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()
        }
        if (apkAssets.isEmpty()) return null
        return apkAssets.firstOrNull { asset ->
            val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            name.contains("release", ignoreCase = true) && !name.contains("debug", ignoreCase = true)
        } ?: apkAssets.first()
    }

    private fun sanitizeFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
        val safe = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (safe.endsWith(".apk", ignoreCase = true)) safe else "$safe.apk"
    }

    /**
     * Checks for updates using GitHub's rate-limit-free web endpoint (`github.com/<repo>/releases/latest`)
     * first so users on shared ISP / CGNAT IPs never hit `api.github.com`'s 60 req/hr unauthenticated cap.
     * When a newer release exists, enriches release notes & size from the API if available, seamlessly
     * falling back to `expanded_assets` and direct release APK URLs if the API is rate-limited.
     */
    suspend fun checkForUpdate(
        client: OkHttpClient,
        currentVersion: String = BuildConfig.VERSION_NAME,
        repo: String = DEFAULT_GITHUB_REPO
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val webLatestUrl = "https://github.com/$repo/releases/latest"
        val webRequest = Request.Builder()
            .url(webLatestUrl)
            .header("Accept", "application/json")
            .header("User-Agent", "CineVault-TV/$currentVersion")
            .get()
            .build()

        runCatching {
            val latestTag = client.newCall(webRequest).execute().use { response ->
                when (response.code) {
                    200 -> {
                        val body = response.body?.string().orEmpty()
                        parseLatestReleaseTag(body, response.request.url.toString())
                    }
                    404 -> return@withContext AppUpdateCheckResult.Error(
                        "Release feed unavailable (private repo or no published release)."
                    )
                    else -> null
                }
            }

            if (latestTag == null) {
                return@withContext checkViaApiFallback(client, currentVersion, repo)
            }

            if (!AppVersionComparator.isNewerVersion(latestTag, currentVersion)) {
                return@withContext AppUpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestTag = latestTag
                )
            }

            // A newer version is available! Try API for rich release notes + exact file size,
            // and fall back to rate-limit-free expanded_assets HTML if API quota is exhausted.
            val apiInfo = fetchTagFromApi(client, currentVersion, repo, latestTag)
            if (apiInfo != null) {
                return@withContext AppUpdateCheckResult.UpdateAvailable(apiInfo)
            }

            val apkUrl = fetchApkUrlFromExpandedAssets(client, currentVersion, repo, latestTag)
                ?: "https://github.com/$repo/releases/download/$latestTag/CineVault-AndroidTV-$latestTag-release.apk"
            val fileName = sanitizeFileName(apkUrl.substringAfterLast('/'))
            AppUpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    tagName = latestTag,
                    versionName = AppVersionComparator.normalize(latestTag),
                    releaseTitle = "CineVault TV $latestTag",
                    releaseNotes = "A newer version of CineVault TV ($latestTag) is ready to install.",
                    apkDownloadUrl = apkUrl,
                    apkFileName = fileName,
                    apkSizeBytes = 0L,
                    publishedAt = "",
                    htmlUrl = "https://github.com/$repo/releases/tag/$latestTag"
                )
            )
        }.getOrElse { err ->
            AppUpdateCheckResult.Error(err.localizedMessage ?: "Network error while checking updates.")
        }
    }

    private fun fetchTagFromApi(
        client: OkHttpClient,
        currentVersion: String,
        repo: String,
        tagName: String
    ): AppUpdateInfo? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/tags/$tagName")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "CineVault-TV/$currentVersion")
            .get()
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (response.code == 200) {
                    parseGitHubReleaseJson(response.body?.string().orEmpty())
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun fetchApkUrlFromExpandedAssets(
        client: OkHttpClient,
        currentVersion: String,
        repo: String,
        tagName: String
    ): String? {
        val request = Request.Builder()
            .url("https://github.com/$repo/releases/expanded_assets/$tagName")
            .header("User-Agent", "CineVault-TV/$currentVersion")
            .get()
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (response.code == 200) {
                    parseExpandedAssetsApkUrl(response.body?.string().orEmpty())
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun checkViaApiFallback(
        client: OkHttpClient,
        currentVersion: String,
        repo: String
    ): AppUpdateCheckResult {
        val url = "https://api.github.com/repos/$repo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "CineVault-TV/$currentVersion")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            when (response.code) {
                200 -> {
                    val body = response.body?.string().orEmpty()
                    val info = parseGitHubReleaseJson(body)
                        ?: return AppUpdateCheckResult.Error("No release APK found.")
                    if (AppVersionComparator.isNewerVersion(info.tagName, currentVersion)) {
                        AppUpdateCheckResult.UpdateAvailable(info)
                    } else {
                        AppUpdateCheckResult.UpToDate(
                            currentVersion = currentVersion,
                            latestTag = info.tagName
                        )
                    }
                }
                404 -> AppUpdateCheckResult.Error("Release feed unavailable (private repo or no published release).")
                403, 429 -> AppUpdateCheckResult.Error("GitHub rate limit reached. Try again later.")
                else -> AppUpdateCheckResult.Error("Update check failed (HTTP ${response.code}).")
            }
        }
    }

    suspend fun downloadApk(
        client: OkHttpClient,
        info: AppUpdateInfo,
        cacheDir: File,
        onProgress: (progressPercent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(cacheDir, UPDATES_CACHE_SUBDIR).apply { mkdirs() }
        // Keep cache clean by removing older downloaded APKs / partial files
        updatesDir.listFiles()?.forEach { file ->
            if (file.name != info.apkFileName) {
                runCatching { file.delete() }
            }
        }
        val finalFile = File(updatesDir, info.apkFileName)
        if (finalFile.exists() && info.apkSizeBytes > 0L && finalFile.length() == info.apkSizeBytes) {
            onProgress(100, info.apkSizeBytes, info.apkSizeBytes)
            return@withContext finalFile
        }

        val partFile = File(updatesDir, "${info.apkFileName}.part")
        if (partFile.exists()) runCatching { partFile.delete() }

        val request = Request.Builder()
            .url(info.apkDownloadUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "CineVault-TV/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("Empty download response")
            val totalBytes = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
            var downloaded = 0L
            var lastReportedPct = -1

            body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val pct = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        if (pct != lastReportedPct) {
                            lastReportedPct = pct
                            onProgress(pct, downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }
        }

        if (finalFile.exists()) runCatching { finalFile.delete() }
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            runCatching { partFile.delete() }
        }
        val finalSize = finalFile.length()
        onProgress(100, finalSize, finalSize)
        finalFile
    }

    /**
     * Launches the Android system package installer for [apkFile].
     * Returns `true` if the installer was launched, or `false` if the user was redirected to
     * grant "Install unknown apps" permission first.
     */
    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(permIntent) }
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}
