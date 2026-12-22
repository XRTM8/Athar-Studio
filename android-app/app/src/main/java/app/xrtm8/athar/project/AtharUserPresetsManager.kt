package app.xrtm8.athar.project

import android.content.Context
import app.xrtm8.athar.model.FilmPreset
import app.xrtm8.athar.model.UserPhotoPreset
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local JSON storage for custom User Photo Presets (`filesDir/user_photo_presets.json`).
 * Safe against malformed JSON and non-finite floats.
 */
object AtharUserPresetsManager {
    private const val FILE_NAME = "user_photo_presets.json"
    private const val MAX_PRESETS = 60

    private fun getFile(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    private fun JSONObject.optFiniteFloat(key: String, default: Float, min: Float, max: Float): Float {
        val v = optDouble(key, default.toDouble()).toFloat()
        return if (v.isFinite()) v.coerceIn(min, max) else default
    }

    fun serializeList(presets: List<UserPhotoPreset>): String {
        val arr = JSONArray()
        presets.take(MAX_PRESETS).forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("created_at", p.createdAtMs)
                    put("film_preset", p.filmPreset.name)
                    put("film_intensity", p.filmPresetIntensity.toDouble())
                    put("brightness", p.brightness.toDouble())
                    put("contrast", p.contrast.toDouble())
                    put("saturation", p.saturation.toDouble())
                    put("highlights", p.highlights.toDouble())
                    put("shadows", p.shadows.toDouble())
                    put("temperature", p.temperature.toDouble())
                    put("vignette", p.vignette.toDouble())
                    put("dim", p.dim.toDouble())
                    put("grayscale", p.grayscale)
                    put("cg_enabled", p.colorGradingEnabled)
                    put("lift_r", p.liftRed.toDouble())
                    put("lift_g", p.liftGreen.toDouble())
                    put("lift_b", p.liftBlue.toDouble())
                    put("gamma_r", p.gammaRed.toDouble())
                    put("gamma_g", p.gammaGreen.toDouble())
                    put("gamma_b", p.gammaBlue.toDouble())
                    put("gain_r", p.gainRed.toDouble())
                    put("gain_g", p.gainGreen.toDouble())
                    put("gain_b", p.gainBlue.toDouble())
                    put("tone_blacks", p.toneBlacks.toDouble())
                    put("tone_shadows", p.toneShadows.toDouble())
                    put("tone_highlights", p.toneHighlights.toDouble())
                    put("tone_whites", p.toneWhites.toDouble())
                    put("film_grain", p.filmGrain.toDouble())
                    put("cinematic_glow", p.cinematicGlow.toDouble())
                }
            )
        }
        return arr.toString()
    }

    fun deserializeList(rawJson: String): List<UserPhotoPreset> {
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    if (id.isBlank()) continue
                    val name = o.optString("name", "").trim().ifBlank { "وصفة" }.take(40)
                    val film = runCatching { FilmPreset.valueOf(o.optString("film_preset", FilmPreset.NONE.name)) }
                        .getOrDefault(FilmPreset.NONE)
                    add(
                        UserPhotoPreset(
                            id = id,
                            name = name,
                            createdAtMs = o.optLong("created_at", 0L),
                            filmPreset = film,
                            filmPresetIntensity = o.optFiniteFloat("film_intensity", 1f, 0f, 1.5f),
                            brightness = o.optFiniteFloat("brightness", 0f, -1f, 1f),
                            contrast = o.optFiniteFloat("contrast", 1f, 0.2f, 2.5f),
                            saturation = o.optFiniteFloat("saturation", 1f, 0f, 2.5f),
                            highlights = o.optFiniteFloat("highlights", 0f, -1f, 1f),
                            shadows = o.optFiniteFloat("shadows", 0f, -1f, 1f),
                            temperature = o.optFiniteFloat("temperature", 0f, -1f, 1f),
                            vignette = o.optFiniteFloat("vignette", 0f, 0f, 1f),
                            dim = o.optFiniteFloat("dim", 0.25f, 0f, 0.95f),
                            grayscale = o.optBoolean("grayscale", false),
                            colorGradingEnabled = o.optBoolean("cg_enabled", false),
                            liftRed = o.optFiniteFloat("lift_r", 0f, -0.5f, 0.5f),
                            liftGreen = o.optFiniteFloat("lift_g", 0f, -0.5f, 0.5f),
                            liftBlue = o.optFiniteFloat("lift_b", 0f, -0.5f, 0.5f),
                            gammaRed = o.optFiniteFloat("gamma_r", 0f, -0.5f, 0.5f),
                            gammaGreen = o.optFiniteFloat("gamma_g", 0f, -0.5f, 0.5f),
                            gammaBlue = o.optFiniteFloat("gamma_b", 0f, -0.5f, 0.5f),
                            gainRed = o.optFiniteFloat("gain_r", 0f, -0.5f, 0.5f),
                            gainGreen = o.optFiniteFloat("gain_g", 0f, -0.5f, 0.5f),
                            gainBlue = o.optFiniteFloat("gain_b", 0f, -0.5f, 0.5f),
                            toneBlacks = o.optFiniteFloat("tone_blacks", 0f, -0.5f, 0.5f),
                            toneShadows = o.optFiniteFloat("tone_shadows", 0f, -0.5f, 0.5f),
                            toneHighlights = o.optFiniteFloat("tone_highlights", 0f, -0.5f, 0.5f),
                            toneWhites = o.optFiniteFloat("tone_whites", 0f, -0.5f, 0.5f),
                            filmGrain = o.optFiniteFloat("film_grain", 0f, 0f, 100f),
                            cinematicGlow = o.optFiniteFloat("cinematic_glow", 0f, 0f, 100f)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun loadPresets(context: Context): List<UserPhotoPreset> {
        val file = getFile(context)
        if (!file.exists()) return emptyList()
        return runCatching { deserializeList(file.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
    }

    fun savePreset(context: Context, preset: UserPhotoPreset): List<UserPhotoPreset> {
        val updated = (listOf(preset) + loadPresets(context).filterNot { it.id == preset.id }).take(MAX_PRESETS)
        writeAtomic(context, updated)
        return updated
    }

    fun deletePreset(context: Context, presetId: String): List<UserPhotoPreset> {
        val updated = loadPresets(context).filterNot { it.id == presetId }
        writeAtomic(context, updated)
        return updated
    }

    private fun writeAtomic(context: Context, presets: List<UserPhotoPreset>) {
        val dst = getFile(context)
        val tmp = File(dst.parentFile, "${dst.name}.tmp")
        tmp.writeText(serializeList(presets), Charsets.UTF_8)
        if (!tmp.renameTo(dst)) {
            dst.writeText(serializeList(presets), Charsets.UTF_8)
            tmp.delete()
        }
    }
}
