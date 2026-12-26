package com.ahmed.mahfuz

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// تحديث ذاتي: فحص عند كل دخول/عودة، تنزيل داخل البرنامج، تثبيت منه بلا متصفح.
object Updater {
    const val CURRENT_CODE = 2
    private const val API = "https://api.github.com/repos/ahmed15500/mahfuz/releases/latest"

    data class Release(val code: Int, val name: String, val apkUrl: String, val apkName: String)

    // tag v2 / v2.1 → code 2 ; asset Mahfuz-v2.apk
    fun parse(json: String): Release? {
        val o = JSONObject(json)
        val tag = o.optString("tag_name").trim().removePrefix("v").removePrefix("V")
        val code = tag.substringBefore('.').toIntOrNull() ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            if (name.endsWith(".apk", true)) {
                val url = a.optString("browser_download_url")
                if (url.startsWith("https://")) return Release(code, o.optString("name", tag), url, name)
            }
        }
        return null
    }

    fun check(): Release? = try {
        val c = URL(API).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Mahfuz-Android")
        c.connectTimeout = 8000; c.readTimeout = 8000
        if (c.responseCode != 200) null
        else parse(c.inputStream.bufferedReader().readText())
            ?.takeIf { it.code > CURRENT_CODE }
    } catch (e: Exception) { null }

    fun download(ctx: Context, rel: Release, onProgress: (Int) -> Unit): File? { return try {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, rel.apkName)
        var url = rel.apkUrl
        var hops = 0
        while (true) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Mahfuz-Android")
            c.connectTimeout = 10000; c.readTimeout = 30000
            val code = c.responseCode
            if (code in 300..399 && hops < 5) {
                url = c.getHeaderField("Location") ?: return null; hops++; continue
            }
            if (code != 200) return null
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024); var done = 0L; var n: Int
                    while (input.read(buf).also { n = it } > 0) {
                        output.write(buf, 0, n); done += n
                        if (total > 0) onProgress((done * 100 / total).toInt())
                    }
                }
            }
            break
        }
        if (out.length() > 0) out else null
    } catch (e: Exception) { null } }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${ctx.packageName}"))

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
