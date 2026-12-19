package com.luma.camera

// Conservative colour profiles: restrained saturation, neutral white balance,
// and moderate contrast rather than the exaggerated punch of a vivid filter.
enum class LumaProfile(val label: String, val saturation: Float, val contrast: Float, val warmth: Float) {
    NATURAL("Natural", 1.02f, 0.99f, 0.001f),
    SOFT("Soft", 0.97f, 0.96f, 0.002f),
    VIVID("Vivid", 1.10f, 1.02f, 0.000f)
}
