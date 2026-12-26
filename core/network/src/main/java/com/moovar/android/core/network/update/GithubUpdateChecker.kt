package com.moovar.android.core.network.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class GithubUpdateChecker @Inject constructor(
    @Named("UpdateOkHttpClient") private val okHttpClient: OkHttpClient,
    private val json: Json
) {

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/nicodiaz101/MoovAR/releases/latest"
        private const val ALLOWED_RELEASE_PREFIX = "https://github.com/"
    }

    suspend fun checkForUpdate(currentVersion: String): AppUpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "MoovAR-Android")
                .get()
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string()
                if (body.isNullOrBlank()) return@withContext null
                parseAndEvaluateRelease(body, currentVersion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseAndEvaluateRelease(responseBody: String, currentVersion: String): AppUpdateInfo? {
        return try {
            val dto = json.decodeFromString<GithubReleaseDto>(responseBody)
            if (dto.draft || dto.prerelease) return null
            if (dto.tagName.isBlank()) return null
            if (!dto.htmlUrl.startsWith(ALLOWED_RELEASE_PREFIX)) return null
            if (!VersionComparator.isNewerVersion(dto.tagName, currentVersion)) return null

            val normalizedLatest = VersionComparator.normalizeVersionName(dto.tagName)
            AppUpdateInfo(
                latestVersion = normalizedLatest,
                releaseName = dto.name?.takeIf { it.isNotBlank() } ?: "MoovAR $normalizedLatest",
                releaseNotes = dto.body?.trim().orEmpty(),
                releaseUrl = dto.htmlUrl
            )
        } catch (_: Exception) {
            null
        }
    }
}
