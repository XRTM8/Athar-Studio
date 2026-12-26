package app.xrtm8.athar.project

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.typography.AtharFontManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * File I/O and Archive Manager for Athar Projects (.athar format).
 * Projects are bundled as compressed zip containers containing JSON schema,
 * thumbnail preview, custom fonts, and background media assets.
 */
object AtharProjectManager {

    private const val PROJECTS_DIR_NAME = "athar_projects"
    private const val THUMBS_DIR_NAME = "athar_thumbs"
    private const val ASSETS_DIR_NAME = "athar_project_assets"
    private const val MANIFEST_ENTRY_NAME = "project.json"
    private const val THUMBNAIL_ENTRY_NAME = "thumbnail.png"
    private const val OVERLAY_ENTRY_NAME = "overlay.png"
    private const val BACKGROUND_ENTRY_NAME = "background.png"
    private const val MASK_ENTRY_NAME = "mask.png"
    internal const val CURRENT_SCHEMA_VERSION = 3
    private const val MAX_ZIP_ENTRIES = 64
    private const val MAX_MANIFEST_BYTES = 4L * 1024L * 1024L
    private const val MAX_ENTRY_BYTES = 50L * 1024L * 1024L
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 150L * 1024L * 1024L

    @Volatile
    private var activeSessionAssetDirs: Set<String> = emptySet()

    private fun copyStreamBounded(
        input: InputStream,
        output: java.io.OutputStream,
        maxEntryBytes: Long,
        remainingTotalBytes: LongArray
    ): Long {
        val buffer = ByteArray(16 * 1024)
        var entryBytes = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            entryBytes += read
            remainingTotalBytes[0] = remainingTotalBytes[0] - read
            if (entryBytes > maxEntryBytes || remainingTotalBytes[0] < 0L) {
                throw IllegalArgumentException("حجم المشروع أو أحد ملفاته يتجاوز الحد المسموح")
            }
            output.write(buffer, 0, read)
        }
        return entryBytes
    }

    private fun getProjectsDir(context: Context): File =
        File(context.filesDir, PROJECTS_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun getThumbsDir(context: Context): File =
        File(context.filesDir, THUMBS_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun getAssetsDir(context: Context): File =
        File(context.filesDir, ASSETS_DIR_NAME).apply { if (!exists()) mkdirs() }

    private val SAFE_PROJECT_ID_REGEX = Regex("^[a-zA-Z0-9._-]+$")

    private fun sanitizeProjectId(id: String?): String? {
        val clean = id?.trim() ?: return null
        if (clean.isEmpty() || clean.contains("..") || !SAFE_PROJECT_ID_REGEX.matches(clean)) return null
        return clean
    }

    private data class ExistingManifestMeta(val title: String?, val createdAt: Long?)

    private fun readExistingManifestMeta(projectFile: File): ExistingManifestMeta {
        if (!projectFile.exists()) return ExistingManifestMeta(null, null)
        return runCatching {
            ZipFile(projectFile).use { archive ->
                val manifest = archive.getEntry(MANIFEST_ENTRY_NAME) ?: return ExistingManifestMeta(null, null)
                val json = archive.getInputStream(manifest).bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
                val title = json.optString("title", "").takeIf { it.isNotBlank() }
                val createdAt = json.optLong("created_at", 0L).takeIf { it > 0L }
                ExistingManifestMeta(title, createdAt)
            }
        }.getOrDefault(ExistingManifestMeta(null, null))
    }

    @JvmOverloads
    suspend fun saveProject(
        context: Context,
        state: CanvasState,
        projectTitle: String? = null,
        existingProjectId: String? = null
    ): AtharProjectMeta = withContext(Dispatchers.IO) {
        val safeExistingId = sanitizeProjectId(existingProjectId)
        val projectsDir = getProjectsDir(context)
        val thumbsDir = getThumbsDir(context)

        val projId = safeExistingId ?: "athar_${UUID.randomUUID()}"
        val projectFile = File(projectsDir, "$projId.athar")
        val thumbFile = File(thumbsDir, "$projId.png")

        val existingMeta = if (safeExistingId != null) readExistingManifestMeta(projectFile) else ExistingManifestMeta(null, null)
        val resolvedExistingTitle = if (projectTitle == null) existingMeta.title else null
        val fallbackLayerText = state.rawText.ifBlank {
            state.layers.firstOrNull { it.rawText.isNotBlank() }?.rawText ?: ""
        }
        val dateShort = java.text.SimpleDateFormat("dd/MM", java.util.Locale.US).format(java.util.Date())
        val smartDefaultTitle = when {
            state.collageState.isEnabled -> "كولاج $dateShort"
            state.backgroundImageUri != null -> "تصميم صورة $dateShort"
            state.layers.any { it.shapeConfig.isShape } -> "تصميم أشكال $dateShort"
            else -> "مسودة $dateShort"
        }
        val title = (projectTitle ?: resolvedExistingTitle ?: fallbackLayerText.trim().replace("\n", " ").take(25))
            .ifBlank { smartDefaultTitle }

        val thumbBitmap = AtharProjectThumbnailRenderer.renderThumbnail(context, state)
        val thumbBytes = ByteArrayOutputStream().use { baos ->
            thumbBitmap.compress(Bitmap.CompressFormat.PNG, 90, baos)
            baos.toByteArray()
        }
        thumbBitmap.recycle()

        val hasVisibleOverlay = state.layers.any { it.isVisible && (it.displayText.isNotBlank() || it.shapeConfig.isShape || it.isImageOverlay) }
        val overlayBytes: ByteArray? = if (hasVisibleOverlay) {
            runCatching {
                val overlayBmp = app.xrtm8.athar.export.AtharExportManager.renderDesign(
                    context = context,
                    state = state,
                    width = 1080,
                    transparent = true
                )
                try {
                    ByteArrayOutputStream().use { baos ->
                        overlayBmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
                        baos.toByteArray()
                    }
                } finally {
                    if (!overlayBmp.isRecycled) overlayBmp.recycle()
                }
            }.getOrNull()
        } else {
            null
        }

        val hasBg = state.backgroundImageUri != null

        val bundledFonts = LinkedHashMap<String, File>()
        fun collectFontPath(path: String?) {
            val clean = path?.takeIf { it.isNotBlank() } ?: return
            val fontFile = AtharFontManager.resolveExistingCustomFile(context, clean) ?: return
            val safeName = fontFile.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            if (safeName.endsWith(".ttf", true) || safeName.endsWith(".otf", true)) {
                bundledFonts.putIfAbsent("fonts/$safeName", fontFile)
            }
        }
        state.layers.forEach { layer ->
            collectFontPath(layer.customFontPath)
            layer.textSpans.forEach { span -> collectFontPath(span.customFontPath) }
        }

        val nowMs = System.currentTimeMillis()
        val createdAtMs = existingMeta.createdAt ?: nowMs
        val json = JSONObject().apply {
            put("athar_schema_version", CURRENT_SCHEMA_VERSION)
            put("project_id", projId)
            put("title", title)
            put("created_at", createdAtMs)
            put("updated_at", nowMs)
            put("canvas", AtharProjectSerializer.serializeCanvasState(state, hasBg))
            state.preservedMotionJson?.let { rawMotion ->
                runCatching { JSONObject(rawMotion) }.getOrNull()?.let { put("motion", it) }
            }
        }

        val pending = File.createTempFile("save-", ".part", projectsDir)
        val pendingThumb = File.createTempFile("thumb-", ".part", thumbsDir)
        try {
            ZipOutputStream(pending.outputStream()).use { archive ->
                fun writeEntry(name: String, bytes: ByteArray, storeUncompressed: Boolean = false) {
                    val entry = if (storeUncompressed) {
                        val crc = CRC32().apply { update(bytes) }.value
                        ZipEntry(name).apply {
                            method = ZipEntry.STORED
                            size = bytes.size.toLong()
                            compressedSize = bytes.size.toLong()
                            this.crc = crc
                        }
                    } else {
                        ZipEntry(name)
                    }
                    archive.putNextEntry(entry)
                    archive.write(bytes)
                    archive.closeEntry()
                }
                var remainingWriteBytes = MAX_TOTAL_UNCOMPRESSED_BYTES
                fun writePhoto(name: String, uri: Uri, errorMessage: String) {
                    val stream = checkNotNull(context.contentResolver.openInputStream(uri)) { errorMessage }
                    stream.use { input ->
                        archive.putNextEntry(ZipEntry(name))
                        val buffer = ByteArray(64 * 1024)
                        var entryBytes = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            entryBytes += read
                            remainingWriteBytes -= read
                            require(entryBytes <= MAX_ENTRY_BYTES && remainingWriteBytes >= 0L) {
                                "حجم الصور داخل المشروع يتجاوز الحد المسموح"
                            }
                            archive.write(buffer, 0, read)
                        }
                        archive.closeEntry()
                    }
                }
                writeEntry(MANIFEST_ENTRY_NAME, json.toString(2).toByteArray(Charsets.UTF_8), storeUncompressed = false)
                writeEntry(THUMBNAIL_ENTRY_NAME, thumbBytes, storeUncompressed = true)
                overlayBytes?.let { writeEntry(OVERLAY_ENTRY_NAME, it, storeUncompressed = true) }
                state.backgroundImageUri?.let { writePhoto(BACKGROUND_ENTRY_NAME, it, "تعذرت قراءة صورة الخلفية") }
                state.maskState.customMaskUri?.takeIf { it.isNotBlank() }?.let { customUriStr ->
                    writePhoto(MASK_ENTRY_NAME, Uri.parse(customUriStr), "تعذرت قراءة صورة القناع المخصص")
                }
                state.collageState.cells.forEachIndexed { index, cell ->
                    cell.imageUri?.let { writePhoto("collage/$index", it, "تعذرت قراءة صورة الكولاج") }
                }
                state.layers.forEachIndexed { index, layer ->
                    layer.imageOverlayUri?.takeIf { it.isNotBlank() }?.let { overlayUriStr ->
                        writePhoto("overlays/$index", Uri.parse(overlayUriStr), "تعذرت قراءة صورة الطبقة")
                    }
                }
                bundledFonts.forEach { (entryName, fontFile) ->
                    if (fontFile.exists() && fontFile.canRead()) {
                        fontFile.inputStream().use { input ->
                            archive.putNextEntry(ZipEntry(entryName))
                            input.copyTo(archive, bufferSize = 64 * 1024)
                            archive.closeEntry()
                        }
                    }
                }
            }
            pendingThumb.writeBytes(thumbBytes)
            moveReplacing(pendingThumb.toPath(), thumbFile.toPath())
            moveReplacing(pending.toPath(), projectFile.toPath())
        } catch (e: Exception) {
            if (safeExistingId == null) {
                thumbFile.delete()
            }
            throw e
        } finally {
            pending.delete()
            pendingThumb.delete()
        }

        val resultMeta = AtharProjectMeta(
            id = projId,
            title = title,
            lastModified = nowMs,
            thumbnailPath = thumbFile.absolutePath,
            fileSizeBytes = projectFile.length()
        )
        upsertProjectIndexEntry(projectsDir, resultMeta, projectFile.lastModified())
        resultMeta
    }

    private val indexLock = Any()

    private fun moveReplacing(src: java.nio.file.Path, dst: java.nio.file.Path) {
        try {
            Files.move(src, dst, ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(src, dst, REPLACE_EXISTING)
        }
    }

    private fun getIndexFile(projectsDir: File): File = File(projectsDir, "projects_index.json")

    private fun readProjectIndex(projectsDir: File): MutableMap<String, JSONObject> = synchronized(indexLock) {
        val map = LinkedHashMap<String, JSONObject>()
        val idxFile = getIndexFile(projectsDir)
        if (!idxFile.exists()) return@synchronized map
        runCatching {
            val root = JSONObject(idxFile.readText(Charsets.UTF_8))
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                root.optJSONObject(id)?.let { map[id] = it }
            }
        }
        return@synchronized map
    }

    private fun writeProjectIndex(projectsDir: File, map: Map<String, JSONObject>) = synchronized(indexLock) {
        runCatching {
            val root = JSONObject()
            map.forEach { (id, obj) -> root.put(id, obj) }
            val tmp = File.createTempFile("idx-", ".part", projectsDir)
            try {
                tmp.writeText(root.toString(), Charsets.UTF_8)
                moveReplacing(tmp.toPath(), getIndexFile(projectsDir).toPath())
            } finally {
                tmp.delete()
            }
        }
    }

    private fun upsertProjectIndexEntry(projectsDir: File, meta: AtharProjectMeta, fileMtime: Long) = synchronized(indexLock) {
        val map = readProjectIndex(projectsDir)
        map[meta.id] = JSONObject().apply {
            put("title", meta.title)
            put("last_modified", meta.lastModified)
            put("file_size", meta.fileSizeBytes)
            put("file_mtime", fileMtime)
        }
        writeProjectIndex(projectsDir, map)
    }

    private fun removeProjectIndexEntry(projectsDir: File, projectId: String) = synchronized(indexLock) {
        val map = readProjectIndex(projectsDir)
        if (map.remove(projectId) != null) {
            writeProjectIndex(projectsDir, map)
        }
    }

    suspend fun listProjects(context: Context): List<AtharProjectMeta> = withContext(Dispatchers.IO) {
        cleanOldCache(context)
        val projectsDir = getProjectsDir(context)
        val thumbsDir = getThumbsDir(context)

        val files = projectsDir.listFiles { _, name -> name.endsWith(".athar", ignoreCase = true) } ?: emptyArray()
        val indexMap = readProjectIndex(projectsDir)
        var indexDirty = false
        val seenIds = HashSet<String>(files.size)

        val list = files.mapNotNull { file ->
            try {
                val projId = file.nameWithoutExtension
                seenIds.add(projId)
                val thumbFile = File(thumbsDir, "$projId.png")
                val fileSize = file.length()
                val fileMtime = file.lastModified()

                val cached = indexMap[projId]
                if (cached != null &&
                    cached.optLong("file_size", -1L) == fileSize &&
                    cached.optLong("file_mtime", -1L) == fileMtime &&
                    thumbFile.exists()
                ) {
                    return@mapNotNull AtharProjectMeta(
                        id = projId,
                        title = cached.optString("title", projId),
                        lastModified = cached.optLong("last_modified", fileMtime),
                        thumbnailPath = thumbFile.absolutePath,
                        fileSizeBytes = fileSize
                    )
                }

                var title = projId
                var createdAt = fileMtime

                ZipFile(file).use { archive ->
                    val manifest = archive.getEntry(MANIFEST_ENTRY_NAME) ?: return@mapNotNull null
                    val manifestOut = ByteArrayOutputStream()
                    archive.getInputStream(manifest).use { input ->
                        copyStreamBounded(input, manifestOut, MAX_MANIFEST_BYTES, longArrayOf(MAX_MANIFEST_BYTES))
                    }
                    val json = JSONObject(manifestOut.toString(Charsets.UTF_8.name()))
                    title = json.optString("title", title)
                    val updatedAt = json.optLong("updated_at", 0L)
                    createdAt = if (updatedAt > 0L) updatedAt else json.optLong("created_at", createdAt)
                    if (!thumbFile.exists()) {
                        archive.getEntry(THUMBNAIL_ENTRY_NAME)?.let { thumbnail ->
                            val pendingThumb = File.createTempFile("thumb-list-", ".part", thumbsDir)
                            try {
                                archive.getInputStream(thumbnail).use { input ->
                                    pendingThumb.outputStream().use { out ->
                                        copyStreamBounded(input, out, MAX_ENTRY_BYTES, longArrayOf(MAX_ENTRY_BYTES))
                                    }
                                }
                                Files.move(pendingThumb.toPath(), thumbFile.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                            } finally {
                                pendingThumb.delete()
                            }
                        }
                    }
                }

                val meta = AtharProjectMeta(
                    id = projId,
                    title = title,
                    lastModified = createdAt,
                    thumbnailPath = thumbFile.absolutePath,
                    fileSizeBytes = fileSize
                )
                indexMap[projId] = JSONObject().apply {
                    put("title", title)
                    put("last_modified", createdAt)
                    put("file_size", fileSize)
                    put("file_mtime", fileMtime)
                }
                indexDirty = true
                meta
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.lastModified }

        val staleKeys = indexMap.keys.filter { it !in seenIds }
        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { indexMap.remove(it) }
            indexDirty = true
        }
        if (indexDirty) {
            writeProjectIndex(projectsDir, indexMap)
        }
        list
    }

    @JvmOverloads
    suspend fun loadProjectFromStream(
        context: Context,
        inputStream: InputStream,
        assetScopePrefix: String? = null
    ): CanvasState = withContext(Dispatchers.IO) {
        var manifest: JSONObject? = null
        val photos = mutableMapOf<String, File>()
        val restoredFonts = mutableMapOf<String, String>()
        val assetsRoot = getAssetsDir(context)
        val safePrefix = sanitizeProjectId(assetScopePrefix) ?: "import"
        val sessionDir = File(assetsRoot, "proj_${safePrefix}_${UUID.randomUUID()}").apply { mkdirs() }

        try {
            val remainingTotal = longArrayOf(MAX_TOTAL_UNCOMPRESSED_BYTES)
            var entryCount = 0
            ZipInputStream(inputStream).use { archive ->
                var entry = archive.nextEntry
                while (entry != null) {
                    entryCount++
                    require(entryCount <= MAX_ZIP_ENTRIES) { "عدد ملفات المشروع يتجاوز الحد المسموح" }
                    val name = entry.name
                    if (name == MANIFEST_ENTRY_NAME) {
                        val manifestOut = ByteArrayOutputStream()
                        copyStreamBounded(archive, manifestOut, MAX_MANIFEST_BYTES, remainingTotal)
                        manifest = JSONObject(manifestOut.toString(Charsets.UTF_8.name()))
                    } else if (
                        name == BACKGROUND_ENTRY_NAME ||
                        name == MASK_ENTRY_NAME ||
                        name.matches(Regex("collage/[0-9]+")) ||
                        name.matches(Regex("overlays/[0-9]+"))
                    ) {
                        require(name !in photos) { "صورة مكررة في المشروع" }
                        val photo = File.createTempFile("photo-", ".img", sessionDir)
                        photos[name] = photo
                        photo.outputStream().use { copyStreamBounded(archive, it, MAX_ENTRY_BYTES, remainingTotal) }
                    } else if (name.startsWith("fonts/")) {
                        val rawFontName = name.substringAfter("fonts/")
                        require(
                            rawFontName.isNotBlank() &&
                                !rawFontName.contains('/') &&
                                !rawFontName.contains('\\') &&
                                !rawFontName.contains("..") &&
                                (rawFontName.endsWith(".ttf", true) || rawFontName.endsWith(".otf", true))
                        ) { "ملف خط غير صالح في المشروع" }
                        val tmpFont = File.createTempFile("font-", ".part", sessionDir)
                        try {
                            tmpFont.outputStream().use { copyStreamBounded(archive, it, MAX_ENTRY_BYTES, remainingTotal) }
                            AtharFontManager.importFontFileForProject(context, tmpFont, rawFontName)?.let { imported ->
                                restoredFonts[rawFontName] = imported.filePath
                            }
                        } finally {
                            tmpFont.delete()
                        }
                    }
                    entry = archive.nextEntry
                }
            }
            val rootManifest = requireNotNull(manifest) { "الملف المختار ليس مشروع أثر صالحًا" }
            val schemaVersion = rootManifest.optInt("athar_schema_version", 1)
            require(schemaVersion in 1..CURRENT_SCHEMA_VERSION) {
                "يتطلب هذا المشروع إصدارًا أحدث من تطبيق أثر (schema v$schemaVersion)"
            }
            val canvas = rootManifest.optJSONObject("canvas") ?: rootManifest
            sanitizeImportedCanvasJson(
                canvas = canvas,
                restoredFonts = restoredFonts,
                extractedPhotoUris = photos.mapValues { Uri.fromFile(it.value).toString() },
                resolveLocalFont = { path -> AtharFontManager.resolveExistingCustomFile(context, path)?.absolutePath }
            )
            if (photos.isEmpty()) {
                sessionDir.deleteRecursively()
            } else {
                activeSessionAssetDirs = setOf(sessionDir.absolutePath)
            }
            val preservedMotion = rootManifest.optJSONObject("motion")?.toString()
            AtharProjectSerializer.deserializeCanvasState(canvas, photos[BACKGROUND_ENTRY_NAME]?.let { Uri.fromFile(it) })
                .copy(preservedMotionJson = preservedMotion)
        } catch (e: Exception) {
            sessionDir.deleteRecursively()
            throw e
        }
    }

    internal fun sanitizeImportedCanvasJson(
        canvas: JSONObject,
        restoredFonts: Map<String, String>,
        extractedPhotoUris: Map<String, String>,
        resolveLocalFont: (String) -> String?
    ) {
        fun remapFontField(obj: JSONObject, key: String) {
            val oldPath = obj.optString(key, "")
            if (oldPath.isBlank()) return
            val oldFileName = oldPath.substringAfterLast('/').substringAfterLast('\\')
            val remapped = restoredFonts[oldFileName] ?: resolveLocalFont(oldPath)
            if (!remapped.isNullOrBlank()) {
                obj.put(key, remapped)
            } else {
                obj.remove(key)
            }
        }
        fun remapLayerAndSpans(layerObj: JSONObject) {
            remapFontField(layerObj, "custom_font_path")
            val spansArr = layerObj.optJSONArray("text_spans") ?: return
            for (sIdx in 0 until spansArr.length()) {
                spansArr.optJSONObject(sIdx)?.let { remapFontField(it, "cfp") }
            }
        }
        remapLayerAndSpans(canvas)
        val layersArr = canvas.optJSONArray("layers")
        if (layersArr != null) {
            for (index in 0 until layersArr.length()) {
                val layerObj = layersArr.optJSONObject(index) ?: continue
                remapLayerAndSpans(layerObj)
                val extractedOverlay = extractedPhotoUris["overlays/$index"]
                if (extractedOverlay != null) {
                    layerObj.put("image_overlay_uri", extractedOverlay)
                } else if (layerObj.has("image_overlay_uri")) {
                    layerObj.remove("image_overlay_uri")
                }
            }
        }
        val cells = canvas.optJSONArray("collage_cells")
        if (cells != null) {
            for (index in 0 until cells.length()) {
                val cellObj = cells.optJSONObject(index) ?: continue
                val extracted = extractedPhotoUris["collage/$index"]
                if (extracted != null) {
                    cellObj.put("uri", extracted)
                } else {
                    cellObj.remove("uri")
                }
            }
        }
        val extractedMask = extractedPhotoUris[MASK_ENTRY_NAME]
        if (extractedMask != null) {
            canvas.put("mask_custom_uri", extractedMask)
        } else {
            canvas.remove("mask_custom_uri")
        }
    }

    suspend fun loadProjectById(context: Context, projectId: String): CanvasState {
        val safeId = sanitizeProjectId(projectId) ?: throw IllegalArgumentException("معرف المشروع غير صالح")
        val projectsDir = getProjectsDir(context)
        val file = File(projectsDir, "$safeId.athar")
        if (!file.exists()) throw IllegalArgumentException("المشروع غير موجود")
        return FileInputStream(file).use { loadProjectFromStream(context, it, assetScopePrefix = safeId) }
    }

    suspend fun deleteProject(context: Context, projectId: String): Boolean = withContext(Dispatchers.IO) {
        val safeId = sanitizeProjectId(projectId) ?: return@withContext false
        val projectsDir = getProjectsDir(context)
        val thumbsDir = getThumbsDir(context)
        val assetsDir = getAssetsDir(context)
        val file = File(projectsDir, "$safeId.athar")
        val thumb = File(thumbsDir, "$safeId.png")

        assetsDir.listFiles { _, name ->
            name == safeId || name.startsWith("${safeId}_") || name.startsWith("proj_${safeId}_")
        }?.forEach { entry ->
            entry.deleteRecursively()
        }

        val deletedFile = !file.exists() || file.delete()
        val deletedThumb = !thumb.exists() || thumb.delete()
        if (deletedFile) removeProjectIndexEntry(projectsDir, safeId)
        deletedFile && deletedThumb
    }

    suspend fun renameProject(context: Context, projectId: String, newTitle: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val safeId = sanitizeProjectId(projectId) ?: return@withContext false
            val projectsDir = getProjectsDir(context)
            val file = File(projectsDir, "$safeId.athar")
            if (!file.exists()) return@withContext false

            val dateShort = java.text.SimpleDateFormat("dd/MM", java.util.Locale.US).format(java.util.Date())
            val cleanTitle = newTitle.trim().take(40).ifBlank { "تصميم $dateShort" }
            val tempFile = File.createTempFile("rename-", ".part", projectsDir)
            try {
                var updated = false
                val remainingTotal = longArrayOf(MAX_TOTAL_UNCOMPRESSED_BYTES)
                var entryCount = 0
                ZipInputStream(FileInputStream(file)).use { zis ->
                    ZipOutputStream(FileOutputStream(tempFile)).use { zos ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            entryCount++
                            require(entryCount <= MAX_ZIP_ENTRIES) { "عدد ملفات المشروع يتجاوز الحد المسموح" }
                            val eName = entry.name
                            require(!eName.contains("..") && !eName.startsWith("/") && !eName.contains("\\")) { "اسم ملف غير صالح" }
                            if (eName == MANIFEST_ENTRY_NAME) {
                                val manifestOut = ByteArrayOutputStream()
                                copyStreamBounded(zis, manifestOut, MAX_MANIFEST_BYTES, remainingTotal)
                                val json = JSONObject(manifestOut.toString(Charsets.UTF_8.name()))
                                json.put("title", cleanTitle)
                                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY_NAME))
                                zos.write(json.toString(2).toByteArray(Charsets.UTF_8))
                                zos.closeEntry()
                                updated = true
                            } else {
                                zos.putNextEntry(ZipEntry(eName))
                                copyStreamBounded(zis, zos, MAX_ENTRY_BYTES, remainingTotal)
                                zos.closeEntry()
                            }
                            entry = zis.nextEntry
                        }
                    }
                }

                if (updated) {
                    moveReplacing(tempFile.toPath(), file.toPath())
                    val existingIdx = readProjectIndex(projectsDir)[safeId]
                    val lastMod = existingIdx?.optLong("last_modified", file.lastModified()) ?: file.lastModified()
                    upsertProjectIndexEntry(
                        projectsDir,
                        AtharProjectMeta(safeId, cleanTitle, lastMod, File(getThumbsDir(context), "$safeId.png").absolutePath, file.length()),
                        file.lastModified()
                    )
                }
                updated
            } finally {
                tempFile.delete()
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            var size = 0L
            dir.listFiles()?.forEach { file ->
                size += if (file.isDirectory) dirSize(file) else file.length()
            }
            return size
        }
        dirSize(context.cacheDir)
    }

    suspend fun clearAppCache(context: Context): Long = withContext(Dispatchers.IO) {
        val before = getCacheSizeBytes(context)
        fun deleteRecursively(dir: File?) {
            if (dir == null || !dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.isDirectory) deleteRecursively(file)
                file.delete()
            }
        }
        deleteRecursively(context.cacheDir)
        val recoveryPaths = AtharSessionRecovery.getReferencedAssetPaths(context)
        pruneStaleExtractedAssets(context, maxAgeMs = 0L, activeAssetPaths = recoveryPaths)
        val after = getCacheSizeBytes(context)
        (before - after).coerceAtLeast(0L)
    }

    suspend fun pruneOldCache(context: Context, maxAgeMs: Long = 24L * 60L * 60L * 1000L) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        fun pruneDir(dir: File?) {
            if (dir == null || !dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    pruneDir(file)
                } else if (file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
        pruneDir(context.cacheDir)
        val recoveryPaths = AtharSessionRecovery.getReferencedAssetPaths(context)
        pruneStaleExtractedAssets(context, maxAgeMs = maxAgeMs, activeAssetPaths = recoveryPaths)
    }

    suspend fun getExportableProjectFile(context: Context, projectId: String, title: String): File = withContext(Dispatchers.IO) {
        val safeId = sanitizeProjectId(projectId) ?: throw IllegalArgumentException("معرف المشروع غير صالح")
        val projectsDir = getProjectsDir(context)
        val srcFile = File(projectsDir, "$safeId.athar")
        require(srcFile.exists()) { "ملف المشروع غير موجود" }
        val exportDir = File(context.getExternalFilesDir(null), "exported_projects")
        if (!exportDir.exists()) exportDir.mkdirs()

        val cleanTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(60).let {
            if (it.isBlank() || it == "." || it == "..") "athar_project" else it
        }
        val dstFile = File(exportDir, "$cleanTitle.athar")
        srcFile.copyTo(dstFile, overwrite = true)
        dstFile
    }

    /**
     * Deletes extracted temporary assets in filesDir/athar_project_assets older than [maxAgeMs]
     * that are not in [activeAssetPaths].
     */
    fun pruneStaleExtractedAssets(
        context: Context,
        maxAgeMs: Long = 24L * 3600L * 1000L,
        activeAssetPaths: Set<String> = emptySet()
    ) {
        runCatching {
            val now = System.currentTimeMillis()
            val assetsDir = getAssetsDir(context)
            val mergedActive = activeAssetPaths + activeSessionAssetDirs
            assetsDir.listFiles()?.forEach { entry ->
                val entryPath = entry.absolutePath
                val entryPrefix = entryPath + File.separator
                val isReferenced = mergedActive.any { path ->
                    path == entryPath || path.startsWith(entryPrefix) || entryPath.startsWith(path + File.separator)
                }
                if (!isReferenced && (maxAgeMs <= 0L || (now - entry.lastModified() > maxAgeMs))) {
                    entry.deleteRecursively()
                }
            }
        }
    }

    /**
     * Automated Cache Eviction Policy.
     * Deletes temporary files older than 24 hours in cacheDir/exports, cacheDir/updates,
     * and stale extracted asset sessions in athar_project_assets.
     */
    fun cleanOldCache(context: Context) {
        try {
            val now = System.currentTimeMillis()
            val oneDayMs = 24L * 3600L * 1000L

            val exportDir = File(context.cacheDir, "exports")
            if (exportDir.exists()) {
                exportDir.listFiles()?.forEach { f ->
                    if (now - f.lastModified() > oneDayMs) f.delete()
                }
            }

            val updatesDir = File(context.cacheDir, "updates")
            if (updatesDir.exists()) {
                updatesDir.listFiles()?.forEach { f ->
                    if (now - f.lastModified() > oneDayMs) f.delete()
                }
            }

            val recoveryPaths = AtharSessionRecovery.getReferencedAssetPaths(context)
            pruneStaleExtractedAssets(context, maxAgeMs = oneDayMs, activeAssetPaths = recoveryPaths)
            AtharMediaStaging.pruneOldSessionMedia(context, activePaths = recoveryPaths)
        } catch (_: Exception) {
            // Safe ignore
        }
    }
}
