package com.example.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

data class WorkflowRunInfo(
    val runNumber: Int,
    val status: String,
    val conclusion: String,
    val headSha: String,
    val htmlUrl: String,
    val updatedAt: String
) {
    fun displayLabel(): String {
        val shortSha = headSha.take(7)
        val statusText = when {
            status.equals("in_progress", ignoreCase = true) -> "Building now"
            status.equals("queued", ignoreCase = true) -> "Queued"
            conclusion.equals("success", ignoreCase = true) -> "Build passed"
            conclusion.equals("failure", ignoreCase = true) -> "Build failed"
            conclusion.isNotBlank() -> conclusion.replaceFirstChar { it.uppercase() }
            status.isNotBlank() -> status.replaceFirstChar { it.uppercase() }
            else -> "Checked"
        }
        return buildString {
            append("Workflow #$runNumber • $statusText")
            if (shortSha.isNotBlank()) append(" ($shortSha)")
        }
    }
}

data class GitHubUpdateCheckResult(
    val localVersionCode: Int,
    val localVersionName: String,
    val remoteBuild: RemoteBuildInfo?,
    val workflowRun: WorkflowRunInfo?,
    val updateAvailable: Boolean,
    val checkedAtMillis: Long,
    val statusMessage: String
)

object DevUpdater {
    const val REPO_SLUG = "Rajkumar-bo/Chronosync"
    private const val TAG_NAME = "latest-dev"
    private const val WORKFLOW_FILE = "release-dev.yml"

    private fun buildAssetEndpoint(fileName: String): String {
        val host = "github.com"
        return "https://$host/$REPO_SLUG/releases/download/$TAG_NAME/$fileName"
    }

    private fun buildWorkflowRunsEndpoint(): String {
        return "https://api.github.com/repos/$REPO_SLUG/actions/workflows/$WORKFLOW_FILE/runs?per_page=1"
    }

    fun getInstalledVersionInfo(context: Context): Pair<Int, String> {
        return try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            val name = pInfo.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
            code to name
        } catch (_: Exception) {
            1 to "1.0"
        }
    }

    internal fun parseRemoteBuildJson(rawBody: String): RemoteBuildInfo? {
        if (rawBody.isBlank()) return null
        val parsedViaOrgJson = runCatching {
            val json = JSONObject(rawBody)
            val versionCode = json.optInt("versionCode", 0)
            val versionName = json.optString("versionName", "")
            val commitSha = json.optString("commitSha", "")
            val assetName = json.optString("assetName", "ChronoSync-latest.apk")
            if (versionCode == 0 && versionName.isBlank() && commitSha.isBlank()) null
            else RemoteBuildInfo(
                versionCode = versionCode,
                versionName = versionName,
                commitSha = commitSha,
                assetName = assetName.ifBlank { "ChronoSync-latest.apk" }
            )
        }.getOrNull()
        if (parsedViaOrgJson != null) return parsedViaOrgJson

        val versionCode = extractJsonInt(rawBody, "versionCode") ?: return null
        return RemoteBuildInfo(
            versionCode = versionCode,
            versionName = extractJsonString(rawBody, "versionName").orEmpty(),
            commitSha = extractJsonString(rawBody, "commitSha").orEmpty(),
            assetName = extractJsonString(rawBody, "assetName")?.takeIf { it.isNotBlank() }
                ?: "ChronoSync-latest.apk"
        )
    }

    internal fun parseLatestWorkflowRunJson(rawBody: String): WorkflowRunInfo? {
        if (rawBody.isBlank()) return null
        val parsedViaOrgJson = runCatching {
            val root = JSONObject(rawBody)
            val runs = root.optJSONArray("workflow_runs") ?: return@runCatching null
            if (runs.length() == 0) return@runCatching null
            val latest = runs.getJSONObject(0)
            WorkflowRunInfo(
                runNumber = latest.optInt("run_number", 0),
                status = latest.optString("status", ""),
                conclusion = latest.optString("conclusion", ""),
                headSha = latest.optString("head_sha", ""),
                htmlUrl = latest.optString("html_url", ""),
                updatedAt = latest.optString("updated_at", "")
            )
        }.getOrNull()
        if (parsedViaOrgJson != null) return parsedViaOrgJson

        val runsStart = rawBody.indexOf("\"workflow_runs\"")
        if (runsStart < 0) return null
        val firstObjStart = rawBody.indexOf('{', rawBody.indexOf('[', runsStart).coerceAtLeast(runsStart))
        if (firstObjStart < 0) return null
        val slice = rawBody.substring(firstObjStart)
        val runNumber = extractJsonInt(slice, "run_number") ?: return null
        return WorkflowRunInfo(
            runNumber = runNumber,
            status = extractJsonString(slice, "status").orEmpty(),
            conclusion = extractJsonString(slice, "conclusion").orEmpty(),
            headSha = extractJsonString(slice, "head_sha").orEmpty(),
            htmlUrl = extractJsonString(slice, "html_url").orEmpty(),
            updatedAt = extractJsonString(slice, "updated_at").orEmpty()
        )
    }

    private fun extractJsonInt(json: String, key: String): Int? {
        val regex = Regex(""""$key"\s*:\s*(-?\d+)""")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractJsonString(json: String, key: String): String? {
        val regex = Regex(""""$key"\s*:\s*"([^"\\]*(?:\\.[^"\\]*)*)"""")
        return regex.find(json)?.groupValues?.getOrNull(1)
    }

    suspend fun fetchRemoteBuild(): RemoteBuildInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(buildAssetEndpoint("version.json")).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            instanceFollowRedirects = true
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "ChronoSync-Android")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseRemoteBuildJson(body)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchLatestWorkflowRun(): WorkflowRunInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(buildWorkflowRunsEndpoint()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "ChronoSync-Android")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseLatestWorkflowRunJson(body)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun checkForWorkflowUpdate(
        localVersionCode: Int,
        localVersionName: String
    ): GitHubUpdateCheckResult = coroutineScope {
        val remoteDeferred = async { fetchRemoteBuild() }
        val workflowDeferred = async { fetchLatestWorkflowRun() }

        val remote = remoteDeferred.await()
        val workflow = workflowDeferred.await()
        val now = System.currentTimeMillis()
        val hasUpdate = remote != null &&
            AutoSyncAndUpdatePreferences.isUpdateAvailable(localVersionCode, remote.versionCode)

        val message = when {
            hasUpdate && remote != null ->
                "Update available: ${remote.versionName.ifBlank { "v${remote.versionCode}" }} (v${remote.versionCode})"
            remote != null ->
                "Up to date (local v$localVersionCode • latest v${remote.versionCode})"
            workflow != null && workflow.status.equals("in_progress", ignoreCase = true) ->
                "GitHub workflow #${workflow.runNumber} is building a new APK..."
            workflow != null ->
                "${workflow.displayLabel()} • waiting for release metadata"
            else ->
                "Could not reach GitHub workflow right now (will retry automatically)"
        }

        GitHubUpdateCheckResult(
            localVersionCode = localVersionCode,
            localVersionName = localVersionName,
            remoteBuild = remote,
            workflowRun = workflow,
            updateAvailable = hasUpdate,
            checkedAtMillis = now,
            statusMessage = message
        )
    }

    suspend fun downloadApk(context: Context, assetName: String): File? = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(outDir, "ChronoSync-latest.apk")
        val safeName = assetName.ifBlank { "ChronoSync-latest.apk" }
        val conn = (URL(buildAssetEndpoint(safeName)).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ChronoSync-Android")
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

    fun openGitHubWorkflowReleases(context: Context, customUrl: String? = null) {
        val target = customUrl?.takeIf { it.startsWith("https://") }
            ?: "https://github.com/$REPO_SLUG/releases/tag/$TAG_NAME"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
