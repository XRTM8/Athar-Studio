package app.xrtm8.athar.model

enum class DetailEnhancerPreset(val labelAr: String) {
    NONE("بدون"),
    CLARITY("وضوح التفاصيل"),
    SURFACE_CLEAN("تنعيم نظيف"),
    HDR_POP("توازن HDR"),
    CRISP_SHARPEN("حدة ذكية"),
    DRAMATIC_BW("أبيض وأسود درامي")
}

data class DetailEnhancerState(
    val preset: DetailEnhancerPreset = DetailEnhancerPreset.NONE,
    val intensity: Float = 0.65f
) {
    val isEnabled: Boolean get() = preset != DetailEnhancerPreset.NONE && intensity > 0.01f
}
