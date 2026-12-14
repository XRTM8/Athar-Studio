package app.xrtm8.athar.ui.viewmodel

import android.content.Context
import app.xrtm8.athar.project.AtharAppPreferences
import app.xrtm8.athar.project.AtharAppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns theme state and persisted user preferences for Athar Studio.
 */
class StudioPreferencesController {

    private val _isAmoledWhite = MutableStateFlow(false)
    val isAmoledWhite: StateFlow<Boolean> = _isAmoledWhite.asStateFlow()

    private val _appPrefs = MutableStateFlow(AtharAppPreferences())
    val appPrefs: StateFlow<AtharAppPreferences> = _appPrefs.asStateFlow()

    fun init(context: Context) {
        runCatching {
            val sp = context.getSharedPreferences("athar_prefs", Context.MODE_PRIVATE)
            _isAmoledWhite.value = sp.getBoolean("pref_amoled_white", false)
            _appPrefs.value = AtharAppSettings.load(context)
        }
    }

    fun refresh(context: Context) {
        runCatching { _appPrefs.value = AtharAppSettings.load(context) }
    }

    fun toggleAmoledWhite(context: Context) {
        val next = !_isAmoledWhite.value
        _isAmoledWhite.value = next
        runCatching {
            context.getSharedPreferences("athar_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("pref_amoled_white", next).apply()
        }
    }
}
