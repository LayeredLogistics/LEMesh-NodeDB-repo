package us.lemesh.nodedb.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import us.lemesh.nodedb.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val apkUrl: String,
    val releaseNotes: String
) {
    val isNewer: Boolean get() = latestVersionCode > BuildConfig.VERSION_CODE
}

object AppUpdateChecker {
    const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/LayeredLogistics/LEMesh-NodeDB-repo/releases/tags/latest"
    const val LATEST_APK_ASSET_NAME = "LEMesh-Horizon-latest.apk"

    fun fetchLatest(): Result<AppUpdateInfo> = runCatching {
        val body = httpGet(LATEST_RELEASE_URL)
        parseRelease(body)
    }

    fun parseRelease(body: String): AppUpdateInfo {
        val json = JSONObject(body)
        val assets = json.optJSONArray("assets")
        var apkUrl = ""
        var numberedBuild: Int? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.equals(LATEST_APK_ASSET_NAME, ignoreCase = true) && url.isNotBlank()) {
                    apkUrl = url
                }
                val numbered = Regex("""LEMesh-Horizon-b(\d+)\.apk""", RegexOption.IGNORE_CASE)
                    .find(name)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
                if (numbered != null) {
                    numberedBuild = numbered
                }
            }
        }
        val versionCode = numberedBuild?.let { 1000 + it }
            ?: json.optString("name").filter { it.isDigit() }.toIntOrNull()
            ?: 0
        return AppUpdateInfo(
            latestVersionCode = versionCode,
            latestVersionName = json.optString("name").ifBlank { "Latest" },
            apkUrl = apkUrl,
            releaseNotes = json.optString("body")
        )
    }

    fun downloadApk(context: Context, apkUrl: String): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val dest = File(dir, "Mesh-Horizon-update.apk")
        val connection = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("User-Agent", "MeshHorizon/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("Could not download the update.")
            }
            connection.inputStream.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }
        return dest
    }

    fun installApk(context: Context, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun httpGet(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MeshHorizon/${BuildConfig.VERSION_NAME}")
        }
        try {
            val stream = if (connection.responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (connection.responseCode !in 200..299) {
                error("Update check failed.")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}
