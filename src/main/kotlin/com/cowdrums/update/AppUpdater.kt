package com.cowdrums.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Properties

data class ReleaseUpdateInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val assetName: String?,
    val downloadUrl: String?,
    val assetSizeBytes: Long
)

object DesktopAppUpdater {
    private const val REPO_OWNER = "OmgItsThecow"
    private const val REPO_NAME = "CowDrums-Desktop"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"

    private val json = Json { ignoreUnknownKeys = true }

    val currentVersion: String by lazy {
        runCatching {
            val props = Properties()
            DesktopAppUpdater::class.java.getResourceAsStream("/cowdrums-version.properties")?.use {
                props.load(it)
            }
            props.getProperty("version")?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "1.1.0"
    }

    private fun prefsFile(): File {
        val dir = File(System.getProperty("user.home"), ".cowdrums")
        dir.mkdirs()
        return File(dir, "updater.properties")
    }

    private fun loadPrefs(): Properties {
        val props = Properties()
        val f = prefsFile()
        if (f.exists()) {
            runCatching { f.inputStream().use { props.load(it) } }
        }
        return props
    }

    private fun savePrefs(props: Properties) {
        runCatching {
            prefsFile().outputStream().use { props.store(it, "CowDrums Auto-Updater Preferences") }
        }
    }

    fun isAutoCheckEnabled(): Boolean =
        loadPrefs().getProperty("autoCheck", "true").toBooleanStrictOrNull() ?: true

    fun setAutoCheckEnabled(enabled: Boolean) {
        val props = loadPrefs()
        props.setProperty("autoCheck", enabled.toString())
        savePrefs(props)
    }

    fun getSkippedVersion(): String? =
        loadPrefs().getProperty("skippedVersion")?.takeIf { it.isNotBlank() }

    fun setSkippedVersion(version: String?) {
        val props = loadPrefs()
        if (version.isNullOrBlank()) props.remove("skippedVersion")
        else props.setProperty("skippedVersion", version)
        savePrefs(props)
    }

    /**
     * Compares semantic versions like "v1.1.12" vs "1.1.0". Returns true if remote > current.
     */
    fun isNewerVersion(remote: String, current: String = currentVersion): Boolean {
        val rParts = parseVersionParts(remote)
        val cParts = parseVersionParts(current)
        val len = maxOf(rParts.size, cParts.size)
        for (i in 0 until len) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        return cleaned.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    /**
     * Queries GitHub Releases API for the newest CowDrums Desktop release.
     * Returns ReleaseUpdateInfo if a newer version exists, or null if already up to date.
     */
    fun checkForUpdate(includeSkipped: Boolean = false): Result<ReleaseUpdateInfo?> = runCatching {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "CowDrums-Desktop/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code == 404) return@runCatching null // No release published yet
            if (code !in 200..299) {
                error("Update check returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = json.parseToJsonElement(body).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.content ?: return@runCatching null
            val cleanVer = tag.removePrefix("v").removePrefix("V")

            if (!isNewerVersion(cleanVer, currentVersion)) {
                return@runCatching null
            }
            if (!includeSkipped && getSkippedVersion() == cleanVer) {
                return@runCatching null
            }

            val title = root["name"]?.jsonPrimitive?.content?.ifBlank { "CowDrums Desktop $tag" } ?: "CowDrums Desktop $tag"
            val notes = root["body"]?.jsonPrimitive?.content ?: ""
            val htmlUrl = root["html_url"]?.jsonPrimitive?.content ?: RELEASES_PAGE_URL

            val os = System.getProperty("os.name").lowercase()
            val desiredExt = when {
                os.contains("win") -> ".msi"
                os.contains("mac") -> ".dmg"
                else -> ".deb"
            }

            var assetName: String? = null
            var downloadUrl: String? = null
            var assetSize = 0L

            val assets = root["assets"]?.jsonArray.orEmpty()
            for (el in assets) {
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content ?: continue
                if (name.lowercase().endsWith(desiredExt)) {
                    assetName = name
                    downloadUrl = obj["browser_download_url"]?.jsonPrimitive?.content
                    assetSize = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    break
                }
            }

            ReleaseUpdateInfo(
                version = cleanVer,
                tagName = tag,
                title = title,
                notes = notes,
                htmlUrl = htmlUrl,
                assetName = assetName,
                downloadUrl = downloadUrl,
                assetSizeBytes = assetSize
            )
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Streams the release installer (.msi or .deb) to a temp folder with progress callbacks.
     */
    fun downloadInstaller(
        info: ReleaseUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = runCatching {
        val urlStr = info.downloadUrl ?: error("No installer found for this OS in release ${info.tagName}")
        val fileName = info.assetName ?: "CowDrums-Update-${info.version}"
        val outDir = File(System.getProperty("java.io.tmpdir"), "CowDrums-Updates").apply { mkdirs() }
        val outFile = File(outDir, fileName)

        var currentUrl = urlStr
        var redirects = 0
        var conn: HttpURLConnection
        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 30000
                setRequestProperty("User-Agent", "CowDrums-Desktop/$currentVersion")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects < 6) {
                val loc = conn.getHeaderField("Location") ?: error("Redirect missing Location header")
                conn.disconnect()
                currentUrl = loc
                redirects++
            } else {
                break
            }
        }

        try {
            if (conn.responseCode !in 200..299) {
                error("Download failed with HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.assetSizeBytes
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastReport = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 80L || downloaded == total) {
                            lastReport = now
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            outFile
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Launches the downloaded OS installer (.msi on Windows, .deb on Linux).
     * Returns true if the installer process was started and the app should exit to complete upgrade.
     */
    fun launchInstaller(installerFile: File): Result<Boolean> = runCatching {
        val os = System.getProperty("os.name").lowercase()
        when {
            os.contains("win") -> {
                // Launches Windows MSI upgrade cleanly (UpgradeCode upgrades in-place)
                ProcessBuilder("msiexec", "/i", installerFile.absolutePath, "/passive").start()
                true
            }
            os.contains("linux") -> {
                // Try graphical elevation via pkexec apt-get install; fallback to system package opener
                val launched = runCatching {
                    ProcessBuilder("pkexec", "apt-get", "install", "-y", installerFile.absolutePath).start()
                    true
                }.getOrDefault(false)
                if (!launched) {
                    ProcessBuilder("xdg-open", installerFile.absolutePath).start()
                }
                true
            }
            else -> {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(installerFile)
                }
                false
            }
        }
    }

    fun openReleasePage(url: String = RELEASES_PAGE_URL) {
        runCatching {
            val os = System.getProperty("os.name").lowercase()
            when {
                Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE) ->
                    Desktop.getDesktop().browse(URI(url))
                os.contains("win") -> ProcessBuilder("cmd", "/c", "start", url).start()
                else -> ProcessBuilder("xdg-open", url).start()
            }
        }
    }
}
