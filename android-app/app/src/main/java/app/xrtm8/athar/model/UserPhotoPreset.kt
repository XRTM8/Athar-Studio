package app.xrtm8.athar.model

import java.util.UUID

/**
 * Reusable photo editing recipe (User Preset) that captures looks, adjustments,
 * tone curve, color grading wheels, grain, and glow so users can apply their style in one tap.
 */
data class UserPhotoPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val filmPreset: FilmPreset = FilmPreset.NONE,
    val filmPresetIntensity: Float = 1.0f,
    val brightness: Float = 0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val temperature: Float = 0f,
    val vignette: Float = 0f,
    val dim: Float = 0.25f,
    val grayscale: Boolean = false,
    val colorGradingEnabled: Boolean = false,
    val liftRed: Float = 0f,
    val liftGreen: Float = 0f,
    val liftBlue: Float = 0f,
    val gammaRed: Float = 0f,
    val gammaGreen: Float = 0f,
    val gammaBlue: Float = 0f,
    val gainRed: Float = 0f,
    val gainGreen: Float = 0f,
    val gainBlue: Float = 0f,
    val toneBlacks: Float = 0f,
    val toneShadows: Float = 0f,
    val toneHighlights: Float = 0f,
    val toneWhites: Float = 0f,
    val filmGrain: Float = 0f,
    val cinematicGlow: Float = 0f
) {
    companion object {
        fun fromCanvasState(name: String, state: CanvasState): UserPhotoPreset = UserPhotoPreset(
            name = name.trim().ifBlank { "وصفة مخصصة" }.take(40),
            filmPreset = state.filmPreset,
            filmPresetIntensity = state.filmPresetIntensity,
            brightness = state.backgroundBrightness,
            contrast = state.backgroundContrast,
            saturation = state.backgroundSaturation,
            highlights = state.backgroundHighlights,
            shadows = state.backgroundShadows,
            temperature = state.backgroundTemperature,
            vignette = state.backgroundVignette,
            dim = state.backgroundDim,
            grayscale = state.backgroundGrayscale,
            colorGradingEnabled = state.colorGradingEnabled,
            liftRed = state.liftRed,
            liftGreen = state.liftGreen,
            liftBlue = state.liftBlue,
            gammaRed = state.gammaRed,
            gammaGreen = state.gammaGreen,
            gammaBlue = state.gammaBlue,
            gainRed = state.gainRed,
            gainGreen = state.gainGreen,
            gainBlue = state.gainBlue,
            toneBlacks = state.toneCurveState.blacks,
            toneShadows = state.toneCurveState.shadows,
            toneHighlights = state.toneCurveState.highlights,
            toneWhites = state.toneCurveState.whites,
            filmGrain = state.filmGrainState.grain,
            cinematicGlow = state.cinematicGlowState.glow
        )
    }

    fun applyTo(state: CanvasState): CanvasState = state.copy(
        filmPreset = filmPreset,
        filmPresetIntensity = filmPresetIntensity.coerceIn(0f, 1.5f),
        backgroundBrightness = brightness.coerceIn(-1f, 1f),
        backgroundContrast = contrast.coerceIn(0.2f, 2.5f),
        backgroundSaturation = saturation.coerceIn(0f, 2.5f),
        backgroundHighlights = highlights.coerceIn(-1f, 1f),
        backgroundShadows = shadows.coerceIn(-1f, 1f),
        backgroundTemperature = temperature.coerceIn(-1f, 1f),
        backgroundVignette = vignette.coerceIn(0f, 1f),
        backgroundDim = dim.coerceIn(0f, 0.95f),
        backgroundGrayscale = grayscale,
        colorGradingEnabled = colorGradingEnabled,
        liftRed = liftRed.coerceIn(-0.5f, 0.5f),
        liftGreen = liftGreen.coerceIn(-0.5f, 0.5f),
        liftBlue = liftBlue.coerceIn(-0.5f, 0.5f),
        gammaRed = gammaRed.coerceIn(-0.5f, 0.5f),
        gammaGreen = gammaGreen.coerceIn(-0.5f, 0.5f),
        gammaBlue = gammaBlue.coerceIn(-0.5f, 0.5f),
        gainRed = gainRed.coerceIn(-0.5f, 0.5f),
        gainGreen = gainGreen.coerceIn(-0.5f, 0.5f),
        gainBlue = gainBlue.coerceIn(-0.5f, 0.5f),
        toneCurveState = state.toneCurveState.copy(
            blacks = toneBlacks.coerceIn(-0.5f, 0.5f),
            shadows = toneShadows.coerceIn(-0.5f, 0.5f),
            highlights = toneHighlights.coerceIn(-0.5f, 0.5f),
            whites = toneWhites.coerceIn(-0.5f, 0.5f)
        ),
        filmGrainState = state.filmGrainState.copy(grain = filmGrain.coerceIn(0f, 100f)),
        cinematicGlowState = state.cinematicGlowState.copy(glow = cinematicGlow.coerceIn(0f, 100f))
    )
}
