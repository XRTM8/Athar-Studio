package app.xrtm8.athar.ui.viewmodel

import app.xrtm8.athar.model.CanvasState
import app.xrtm8.athar.model.TextLayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.ArrayDeque

sealed interface StudioUiEvent {
    data class ShareFile(
        val file: File,
        val mimeType: String,
        val chooserTitle: String
    ) : StudioUiEvent

    data class SendToUpscale(val file: File) : StudioUiEvent
}

/**
 * Thread-safe undo/redo history and dirty-session state holder for the studio editor.
 */
internal class StudioHistoryController {
    private val lock = Any()
    private val _canvasState = MutableStateFlow(CanvasState())
    val canvasState: StateFlow<CanvasState> = _canvasState.asStateFlow()

    private val undoStack = ArrayDeque<CanvasState>()
    private val redoStack = ArrayDeque<CanvasState>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var sliderDragInitialState: CanvasState? = null
    @Volatile
    var isDirty: Boolean = false
        private set

    fun current(): CanvasState = synchronized(lock) { _canvasState.value }

    fun markSaved() {
        synchronized(lock) { isDirty = false }
    }

    fun markSliderChange() {
        synchronized(lock) {
            if (sliderDragInitialState == null) {
                sliderDragInitialState = _canvasState.value
            }
        }
    }

    fun commitCheckpoint() {
        synchronized(lock) {
            val initial = sliderDragInitialState
            val current = _canvasState.value
            if (initial != null && initial != current) {
                undoStack.addLast(initial)
                if (undoStack.size > 100) undoStack.removeFirst()
                redoStack.clear()
                _canUndo.value = true
                _canRedo.value = false
                isDirty = true
            }
            sliderDragInitialState = null
        }
    }

    fun pushHistory(newState: CanvasState) {
        synchronized(lock) {
            if (sliderDragInitialState != null) {
                commitCheckpoint()
            }
            if (_canvasState.value != newState) {
                undoStack.addLast(_canvasState.value)
                if (undoStack.size > 100) undoStack.removeFirst()
                redoStack.clear()
                _canUndo.value = true
                _canRedo.value = false
                _canvasState.value = newState
                isDirty = true
            }
        }
    }

    fun resetSession(newState: CanvasState) {
        synchronized(lock) {
            _canvasState.value = newState
            sliderDragInitialState = null
            undoStack.clear()
            redoStack.clear()
            _canUndo.value = false
            _canRedo.value = false
            isDirty = false
        }
    }

    fun updateState(markDirty: Boolean = true, transform: (CanvasState) -> CanvasState) {
        synchronized(lock) {
            _canvasState.update(transform)
            if (markDirty) isDirty = true
        }
    }

    fun updateActiveLayer(markDirty: Boolean = true, transform: (TextLayer) -> TextLayer) {
        synchronized(lock) {
            val current = _canvasState.value
            val activeId = current.activeLayer.id
            val updatedLayers = current.layers.map { layer ->
                if (layer.id == activeId) transform(layer) else layer
            }
            _canvasState.value = current.copy(layers = updatedLayers)
            if (markDirty) isDirty = true
        }
    }

    fun pushActiveLayerHistory(transform: (TextLayer) -> TextLayer) {
        synchronized(lock) {
            val current = _canvasState.value
            val activeId = current.activeLayer.id
            val updatedLayers = current.layers.map { layer ->
                if (layer.id == activeId) transform(layer) else layer
            }
            pushHistory(current.copy(layers = updatedLayers))
        }
    }

    fun undo() {
        synchronized(lock) {
            sliderDragInitialState = null
            if (undoStack.isNotEmpty()) {
                val previous = undoStack.removeLast()
                redoStack.addLast(_canvasState.value)
                _canvasState.value = previous
                _canUndo.value = undoStack.isNotEmpty()
                _canRedo.value = true
                isDirty = true
            }
        }
    }

    fun redo() {
        synchronized(lock) {
            sliderDragInitialState = null
            if (redoStack.isNotEmpty()) {
                val next = redoStack.removeLast()
                undoStack.addLast(_canvasState.value)
                _canvasState.value = next
                _canUndo.value = undoStack.isNotEmpty()
                _canRedo.value = redoStack.isNotEmpty()
                isDirty = true
            }
        }
    }

    /**
     * Replaces a transient picker URI with its staged persistent URI across undo/redo history
     * so Undo never reverts to an expired temporary content:// URI.
     */
    fun replaceUriAcrossHistory(oldUri: android.net.Uri, newUri: android.net.Uri) {
        if (oldUri == newUri) return
        val oldStr = oldUri.toString()
        val newStr = newUri.toString()
        fun rewrite(s: CanvasState): CanvasState {
            var changed = false
            val bg = if (s.backgroundImageUri == oldUri) { changed = true; newUri } else s.backgroundImageUri
            val mask = if (s.maskState.customMaskUri == oldStr) {
                changed = true
                s.maskState.copy(customMaskUri = newStr)
            } else s.maskState
            val cells = s.collageState.cells.map { c ->
                if (c.imageUri == oldUri) { changed = true; c.copy(imageUri = newUri) } else c
            }
            val collage = if (changed && cells != s.collageState.cells) s.collageState.copy(cells = cells) else s.collageState
            val layers = s.layers.map { l ->
                if (l.imageOverlayUri == oldStr) { changed = true; l.copy(imageOverlayUri = newStr) } else l
            }
            return if (changed) s.copy(layers = layers, backgroundImageUri = bg, maskState = mask, collageState = collage) else s
        }
        synchronized(lock) {
            val undoList = undoStack.map(::rewrite)
            undoStack.clear(); undoStack.addAll(undoList)
            val redoList = redoStack.map(::rewrite)
            redoStack.clear(); redoStack.addAll(redoList)
            sliderDragInitialState = sliderDragInitialState?.let(::rewrite)
        }
    }
}
