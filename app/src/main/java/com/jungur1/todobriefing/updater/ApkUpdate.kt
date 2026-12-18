package com.jungur1.todobriefing.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.jungur1.todobriefing.model.BriefingSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateAsset internal constructor(val url: String, val size: Long, val digest: String)

internal fun findUpdateAsset(json: JSONObject, tag: String): UpdateAsset? {
    if (!isPublishedVersion(tag)) return null
    val assets = json.optJSONArray("assets") ?: return null
    val name = "todo-briefing-$tag.apk"
    val url = "https://github.com/${BriefingSettings.DEFAULT_GITHUB_REPO}/releases/download/$tag/$name"
    for (i in 0 until assets.length()) {
        val item = assets.optJSONObject(i) ?: continue
        if (item.optString("name") != name || item.optString("browser_download_url") != url) continue
        val size = item.optLong("size")
        val digest = item.optString("digest")
        if (size in 1L..134217728L && digest.matches(Regex("sha256:[a-f0-9]{64}"))) {
            return UpdateAsset(url, size, digest)
        }
    }
    return null
}

internal fun copyVerified(input: InputStream, output: OutputStream, asset: UpdateAsset, progress: (Int) -> Unit) {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(65536)
    var total = 0L
    var last = -1
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        require(total <= asset.size)
        hash.update(buffer, 0, count)
        output.write(buffer, 0, count)
        val percent = (100 * total / asset.size).toInt()
        if (percent != last) progress(percent)
        last = percent
    }
    require(total == asset.size && asset.digest == "sha256:" + hash.digest().joinToString("") { "%02x".format(it) })
}

private fun download(asset: UpdateAsset, file: File, progress: (Int) -> Unit) {
    var url = URL(asset.url)
    repeat(4) {
        require(url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443))
        require(url.host == "github.com" || url.host == "release-assets.githubusercontent.com")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            when (connection.responseCode) {
                301, 302, 303, 307, 308 -> url = URL(url, requireNotNull(connection.getHeaderField("Location")))
                200 -> {
                    connection.inputStream.use { input ->
                        file.outputStream().use { copyVerified(input, it, asset, progress) }
                    }
                    return
                }
                else -> error("Download failed")
            }
        } finally {
            connection.disconnect()
        }
    }
    error("Too many redirects")
}

internal suspend fun prepareInstaller(context: Context, release: ReleaseInfo, progress: (Int) -> Unit): Intent =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates")
        check(dir.isDirectory || dir.mkdirs())
        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }?.forEach { it.delete() }
        val file = File.createTempFile("update-", ".apk", dir)
        try {
            download(requireNotNull(release.asset), file) { ensureActive(); progress(it) }
            val pm = context.packageManager
            val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            val installed = pm.getPackageInfo(context.packageName, flags)
            val apk = requireNotNull(pm.getPackageArchiveInfo(file.absolutePath, flags))
            require(apk.packageName == context.packageName && apk.versionName == release.versionName)
            require(apk.longVersionCode > installed.longVersionCode)
            val signers = requireNotNull(installed.signingInfo).apkContentsSigners.toSet()
            require(signers.isNotEmpty() && requireNotNull(apk.signingInfo).apkContentsSigners.toSet() == signers)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
