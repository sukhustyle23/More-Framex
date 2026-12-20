package com.thewayyer.moreframex.data.update

import com.thewayyer.moreframex.domain.AppVersionUtils
import com.thewayyer.moreframex.domain.UpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpToDate(val manifest: UpdateManifest) : UpdateCheckResult()
    data class UpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Checks a configurable HTTPS JSON release manifest endpoint.
 * Never downloads or executes code automatically without Android user consent.
 */
object UpdateChecker {
    suspend fun check(endpointUrl: String, currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val trimmed = endpointUrl.trim()
        if (!trimmed.startsWith("https://")) {
            return@withContext UpdateCheckResult.Error("Only HTTPS update endpoints are allowed.")
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL(trimmed)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("Server responded with HTTP $code.")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val version = json.optString("version", "").trim()
            if (version.isEmpty()) {
                return@withContext UpdateCheckResult.Error("Release manifest missing required 'version' field.")
            }
            val notesArray = json.optJSONArray("releaseNotes")
            val notes = buildList {
                if (notesArray != null) {
                    for (i in 0 until notesArray.length()) {
                        add(notesArray.optString(i))
                    }
                }
            }
            val dl = json.optString("downloadUrl", "").takeIf { it.startsWith("https://") }
            val manifest = UpdateManifest(
                version = version.removePrefix("v").removePrefix("V"),
                releaseDate = json.optString("releaseDate", "Unknown"),
                releaseNotes = notes,
                downloadUrl = dl
            )
            if (AppVersionUtils.compareSemver(currentVersion, manifest.version) < 0) {
                UpdateCheckResult.UpdateAvailable(manifest)
            } else {
                UpdateCheckResult.UpToDate(manifest)
            }
        } catch (t: Throwable) {
            UpdateCheckResult.Error(t.message ?: "Unable to reach update endpoint.")
        } finally {
            conn?.disconnect()
        }
    }
}
