package app.xrtm8.athar.project

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.UUID

/**
 * Persists user-picked `content://` and temporary cache URIs into internal `filesDir/session_media`
 * so picked background, collage, and mask images survive process death, PhotoPicker token expiry,
 * and cache cleanups.
 */
object AtharMediaStaging {

    private const val MEDIA_DIR_NAME = "session_media"
    private const val MAX_MEDIA_BYTES = 50L * 1024L * 1024L

    fun getMediaDir(context: Context): File =
        File(context.filesDir, MEDIA_DIR_NAME).apply { if (!exists()) mkdirs() }

    fun createCropOutputFile(context: Context): File =
        File(getMediaDir(context), "crop_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")

    fun isInternalPersistentUri(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        val canonicalPath = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
        val mediaRoot = runCatching { getMediaDir(context).canonicalPath + File.separator }.getOrNull() ?: return false
        val assetsRoot = runCatching { File(context.filesDir, "athar_project_assets").canonicalPath + File.separator }.getOrNull() ?: return false
        return canonicalPath.startsWith(mediaRoot) || canonicalPath.startsWith(assetsRoot)
    }

    suspend fun persistUriIfNeeded(context: Context, uri: Uri): Uri = withContext(Dispatchers.IO) {
        if (isInternalPersistentUri(context, uri)) return@withContext uri
        // Reject untrusted file:// URIs pointing outside our managed media/assets directories
        if (uri.scheme == "file") return@withContext uri
        runCatching {
            val dir = getMediaDir(context)
            val tmp = File.createTempFile("stage-", ".part", dir)
            try {
                val stream = context.contentResolver.openInputStream(uri) ?: return@withContext uri
                stream.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    tmp.outputStream().use { out ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > MAX_MEDIA_BYTES) return@withContext uri
                            out.write(buffer, 0, read)
                        }
                    }
                }
                val dst = File(dir, "media_${UUID.randomUUID()}.img")
                try {
                    Files.move(tmp.toPath(), dst.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    Files.move(tmp.toPath(), dst.toPath(), REPLACE_EXISTING)
                }
                Uri.fromFile(dst)
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }.getOrDefault(uri)
    }

    fun pruneOldSessionMedia(
        context: Context,
        activePaths: Set<String> = emptySet(),
        maxAgeMs: Long = 7L * 24L * 3600L * 1000L
    ) {
        runCatching {
            val dir = getMediaDir(context)
            val cutoff = System.currentTimeMillis() - maxAgeMs
            dir.listFiles()?.forEach { f ->
                if (f.absolutePath !in activePaths && f.lastModified() < cutoff) {
                    f.delete()
                }
            }
        }
    }
}
