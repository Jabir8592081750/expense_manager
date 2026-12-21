package com.moneytrack.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A release found on GitHub that is newer than what is installed. */
data class AppRelease(val versionCode: Long, val versionName: String, val apkUrl: String, val notes: String)

/**
 * Checks the project's public GitHub Releases for a newer signed APK and installs it.
 * No account or token needed because the repository is public.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/Jabir8592081750/expense_manager/releases/latest"

    fun currentVersionCode(ctx: Context): Long = try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    } catch (e: PackageManager.NameNotFoundException) {
        0L
    }

    fun currentVersionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }

    /** The latest release, or null if there are none / on network error. */
    suspend fun latestRelease(): AppRelease? = withContext(Dispatchers.IO) {
        val json = httpGet(LATEST) ?: return@withContext null
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return@withContext null
        val tag = o.optString("tag_name")            // e.g. "v1.0.42"
        val code = Regex("(\\d+)\\s*$").find(tag)?.groupValues?.get(1)?.toLongOrNull() ?: return@withContext null
        val assets = o.optJSONArray("assets") ?: return@withContext null
        var apkUrl = ""
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk", ignoreCase = true)) { apkUrl = a.optString("browser_download_url"); break }
        }
        if (apkUrl.isBlank()) return@withContext null
        val notes = if (o.isNull("body")) "" else o.optString("body").trim().let { if (it == "null") "" else it }
        AppRelease(code, tag.removePrefix("v"), apkUrl, notes)
    }

    /** Returns a newer release than the installed one, or null if already up to date. */
    suspend fun updateAvailable(ctx: Context): AppRelease? {
        val latest = latestRelease() ?: return null
        return if (latest.versionCode > currentVersionCode(ctx)) latest else null
    }

    /** Downloads the APK to the app's cache. Returns the file, or null on failure. */
    suspend fun download(ctx: Context, release: AppRelease): File? = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "MoneyTracker-${release.versionCode}.apk")
        runCatching {
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 60_000
                setRequestProperty("User-Agent", "MoneyTracker")
                instanceFollowRedirects = true
            }
            conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
            conn.disconnect()
            out
        }.getOrNull()
    }

    /** Opens the system installer for the downloaded APK (user confirms the install). */
    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    private fun httpGet(urlStr: String): String? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("User-Agent", "MoneyTracker")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }
        conn.disconnect()
        if (code in 200..299) text else null
    }.getOrNull()
}
