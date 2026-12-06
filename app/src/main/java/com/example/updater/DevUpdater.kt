package com.example.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class RemoteBuildInfo(
    val versionCode: Int,
    val versionName: String,
    val commitSha: String,
    val assetName: String
)

object DevUpdater {
    private const val REPO_SLUG = "Rajkumar-bo/Chronosync"
    private const val TAG_NAME = "latest-dev"

    private fun buildAssetEndpoint(fileName: String): String {
        val host = "github.com"
        return "https://$host/$REPO_SLUG/releases/download/$TAG_NAME/$fileName"
    }

    suspend fun fetchRemoteBuild(): RemoteBuildInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(buildAssetEndpoint("version.json")).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            RemoteBuildInfo(
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", ""),
                commitSha = json.optString("commitSha", ""),
                assetName = json.optString("assetName", "ChronoSync-latest.apk")
            )
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadApk(context: Context, assetName: String): File? = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(outDir, "ChronoSync-latest.apk")
        val safeName = assetName.ifBlank { "ChronoSync-latest.apk" }
        val conn = (URL(buildAssetEndpoint(safeName)).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            conn.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (apkFile.exists() && apkFile.length() > 0) apkFile else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun trySilentShizukuInstall(context: Context, apkFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val stagedApk = File("/data/local/tmp/ChronoSync-update.apk")
            apkFile.copyTo(stagedApk, overwrite = true)
            stagedApk.setReadable(true, false)
            val rishCandidates = listOf(
                "/data/data/com.termux/files/usr/bin/rish",
                "/system/bin/rish"
            )
            val rishBin = rishCandidates.firstOrNull { File(it).canExecute() } ?: return@withContext false
            val cmd = "pm install -r -t -d '${stagedApk.absolutePath}' && am force-stop '${context.packageName}' && monkey -p '${context.packageName}' -c android.intent.category.LAUNCHER 1"
            val proc = ProcessBuilder(rishBin, "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(25, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return@withContext false
            }
            proc.exitValue() == 0
        } catch (_: Exception) {
            false
        }
    }

    fun launchSystemInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
