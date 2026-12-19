package com.luma.camera

enum class LumaProfile(val label: String, val saturation: Float, val contrast: Float, val warmth: Float) {
    NATURAL("Natural", 0.96f, 1.02f, 0.005f),
    SOFT("Soft", 0.93f, 0.98f, 0.008f),
    VIVID("Vivid", 1.08f, 1.06f, 0.002f)
}
