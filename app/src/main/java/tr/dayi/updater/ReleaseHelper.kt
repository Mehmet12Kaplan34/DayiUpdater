package tr.dayi.updater

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object ReleaseHelper {

    data class AppInfo(
        val title: String,
        val packageName: String,
        val owner: String,
        val repo: String,
        val preferredApkNames: List<String>
    )

    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val downloadUrl: String,
        val apkName: String,
        val size: Long,
        val notes: String = ""
    )

    val apps = listOf(
        AppInfo(
            title = "Dayı Radyo",
            packageName = "tr.radyo.player",
            owner = "ozdek",
            repo = "radyo-turk",
            preferredApkNames = listOf("dayi-radyo.apk", "dayi-radyo-v")
        ),
        AppInfo(
            title = "Dayı Player",
            packageName = "app.dayiplayer",
            owner = "ozdek",
            repo = "dayi-player",
            preferredApkNames = listOf("Dayi-Player.apk", "Dayi-Player-", "Dayi-Player")
        )
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun fetchLatestRelease(app: AppInfo): ReleaseInfo {
        val url = "https://api.github.com/repos/${app.owner}/${app.repo}/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "DayiUpdater/1.0")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("GitHub API ${response.code}")
            val body = response.body?.string() ?: throw Exception("Boş yanıt")
            val json = JSONObject(body)
            val tagName = json.getString("tag_name")
            val versionName = tagName.removePrefix("v")
            val notesRaw = json.optString("body", "").orEmpty()
            val notes = cleanNotes(notesRaw)
            val assets = json.getJSONArray("assets")

            var chosenUrl: String? = null
            var chosenName: String? = null
            var chosenSize = 0L

            for (pref in app.preferredApkNames) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.getString("name")
                    if (name.endsWith(".apk") &&
                        name.contains(pref, ignoreCase = true) &&
                        !name.contains("fdroid", ignoreCase = true) &&
                        !name.contains("TVphile", ignoreCase = true)
                    ) {
                        chosenUrl = asset.getString("browser_download_url")
                        chosenName = name
                        chosenSize = asset.getLong("size")
                        break
                    }
                }
                if (chosenUrl != null) break
            }

            if (chosenUrl == null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.getString("name")
                    if (name.endsWith(".apk") && !name.contains("fdroid", ignoreCase = true)) {
                        chosenUrl = asset.getString("browser_download_url")
                        chosenName = name
                        chosenSize = asset.getLong("size")
                        break
                    }
                }
            }

            if (chosenUrl == null) throw Exception("${app.title}: APK bulunamadı")
            return ReleaseInfo(tagName, versionName, chosenUrl, chosenName!!, chosenSize, notes)
        }
    }

    /** GitHub markdown notlarını kısa düz metne çevirir. */
    private fun cleanNotes(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("[#*`>]+"), "")
            .replace(Regex("\\r\\n|\\r|\\n"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(280)
    }

    fun getInstalledVersion(context: Context, packageName: String): String? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            info.versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v")
            .split(Regex("[^0-9]+"))
            .filter { it.isNotEmpty() }
            .map { it.toIntOrNull() ?: 0 }
        val r = parts(remote)
        val l = parts(local)
        val max = maxOf(r.size, l.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv > lv) return true
            if (rv < lv) return false
        }
        return false
    }

    fun needsUpdate(context: Context, app: AppInfo, release: ReleaseInfo): Boolean {
        val installed = getInstalledVersion(context, app.packageName)
        return installed == null || isNewer(release.versionName, installed)
    }
}
