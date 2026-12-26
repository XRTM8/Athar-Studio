package app.xrtm8.athar.project

import android.content.Context
import android.net.Uri
import app.xrtm8.athar.model.CanvasState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Lightweight crash/process-death session recovery store.
 * Persists unsaved CanvasState JSON atomically so users never lose work if Android kills the process.
 */
object AtharSessionRecovery {

    private const val RECOVERY_FILE_NAME = "recovery_draft.json"

    data class RecoveredSession(
        val state: CanvasState,
        val projectId: String?,
        val savedAtMs: Long
    )

    private fun getRecoveryFile(context: Context): File = File(context.filesDir, RECOVERY_FILE_NAME)

    fun hasDraft(context: Context): Boolean {
        val f = getRecoveryFile(context)
        return f.exists() && f.length() > 16L
    }

    suspend fun saveDraft(
        context: Context,
        state: CanvasState,
        projectId: String?
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val file = getRecoveryFile(context)
            val tmp = File.createTempFile("rec-", ".part", context.filesDir)
            try {
                val json = JSONObject().apply {
                    put("saved_at", System.currentTimeMillis())
                    if (!projectId.isNullOrBlank()) put("project_id", projectId)
                    state.backgroundImageUri?.let { put("bg_uri", it.toString()) }
                    state.preservedMotionJson?.let { put("preserved_motion_json", it) }
                    put("canvas", AtharProjectSerializer.serializeCanvasState(state, state.backgroundImageUri != null))
                }
                tmp.writeText(json.toString(), Charsets.UTF_8)
                try {
                    Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    Files.move(tmp.toPath(), file.toPath(), REPLACE_EXISTING)
                }
            } finally {
                tmp.delete()
            }
        }
    }

    suspend fun loadDraft(context: Context): RecoveredSession? = withContext(Dispatchers.IO) {
        runCatching {
            val file = getRecoveryFile(context)
            if (!file.exists()) return@withContext null
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val savedAt = root.optLong("saved_at", 0L)
            val projectId = root.optString("project_id", "").takeIf { it.isNotBlank() }
            val bgUriStr = root.optString("bg_uri", "").takeIf { it.isNotBlank() }
            val bgUri = bgUriStr?.let { str ->
                runCatching {
                    val parsed = Uri.parse(str)
                    if (parsed.scheme == "file") {
                        if (AtharMediaStaging.isInternalPersistentUri(context, parsed) && parsed.path?.let { File(it).exists() } == true) parsed else null
                    } else parsed
                }.getOrNull()
            }
            val canvasJson = root.getJSONObject("canvas")
            val preservedMotion = if (root.has("preserved_motion_json") && !root.isNull("preserved_motion_json")) {
                root.optString("preserved_motion_json", "").takeIf { it.isNotBlank() }
            } else null
            val rawState = AtharProjectSerializer.deserializeCanvasState(canvasJson, bgUri)
                .copy(preservedMotionJson = preservedMotion)
            val validatedMaskUri = rawState.maskState.customMaskUri?.takeIf { uriStr ->
                val parsed = runCatching { Uri.parse(uriStr) }.getOrNull()
                if (parsed?.scheme == "file") AtharMediaStaging.isInternalPersistentUri(context, parsed) && parsed.path?.let { File(it).exists() } == true else true
            }
            val validatedCells = rawState.collageState.cells.map { cell ->
                val validCellUri = cell.imageUri?.takeIf { uri ->
                    if (uri.scheme == "file") AtharMediaStaging.isInternalPersistentUri(context, uri) && uri.path?.let { File(it).exists() } == true else true
                }
                if (validCellUri == cell.imageUri) cell else cell.copy(imageUri = validCellUri)
            }
            val validatedLayers = rawState.layers.map { layer ->
                val rawOverlay = layer.imageOverlayUri
                if (rawOverlay.isNullOrBlank()) {
                    layer
                } else {
                    val parsed = runCatching { Uri.parse(rawOverlay) }.getOrNull()
                    val isValid = when {
                        parsed == null -> false
                        parsed.scheme == "file" -> AtharMediaStaging.isInternalPersistentUri(context, parsed) && parsed.path?.let { File(it).exists() } == true
                        else -> true
                    }
                    if (isValid) layer else layer.copy(imageOverlayUri = null)
                }
            }
            val state = rawState.copy(
                layers = validatedLayers,
                maskState = rawState.maskState.copy(customMaskUri = validatedMaskUri),
                collageState = rawState.collageState.copy(cells = validatedCells)
            )
            RecoveredSession(state = state, projectId = projectId, savedAtMs = savedAt)
        }.getOrNull()
    }

    fun clearDraft(context: Context) {
        runCatching {
            val f = getRecoveryFile(context)
            if (f.exists()) f.delete()
        }
    }

    /**
     * Returns all local file paths referenced by an active recovery draft so
     * cache eviction never deletes images needed to restore an unsaved session.
     */
    fun getReferencedAssetPaths(context: Context): Set<String> = runCatching {
        val file = getRecoveryFile(context)
        if (!file.exists()) return@runCatching emptySet()
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val paths = LinkedHashSet<String>()

        fun addUriString(raw: String?) {
            if (raw.isNullOrBlank()) return
            runCatching {
                val parsed = Uri.parse(raw)
                if (parsed.scheme == "file" || parsed.scheme == null) {
                    parsed.path?.takeIf { it.isNotBlank() }?.let { paths.add(it) }
                }
            }
        }

        addUriString(root.optString("bg_uri", ""))
        val canvas = root.optJSONObject("canvas")
        if (canvas != null) {
            addUriString(canvas.optString("mask_custom_uri", ""))
            val cells = canvas.optJSONArray("collage_cells")
            if (cells != null) {
                for (i in 0 until cells.length()) {
                    val cellObj = cells.optJSONObject(i)
                    val uri = cellObj?.optString("uri", "")?.takeIf { it.isNotBlank() }
                        ?: cellObj?.optString("image_uri", "")
                    addUriString(uri)
                }
            }
            val layers = canvas.optJSONArray("layers")
            if (layers != null) {
                for (i in 0 until layers.length()) {
                    val layerObj = layers.optJSONObject(i)
                    addUriString(layerObj?.optString("image_overlay_uri", ""))
                }
            }
        }
        paths
    }.getOrDefault(emptySet())
}
