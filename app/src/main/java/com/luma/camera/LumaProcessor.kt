package com.luma.camera

import android.graphics.Bitmap
import android.graphics.Color

object LumaProcessor {
    fun process(source: Bitmap, profile: LumaProfile): Bitmap {
        val w = source.width; val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val sat = profile.saturation; val contrast = profile.contrast; val warmth = profile.warmth
        for (i in pixels.indices) {
            val c = pixels[i]
            var r = Color.red(c) / 255f; var g = Color.green(c) / 255f; var b = Color.blue(c) / 255f
            r = shoulder(r); g = shoulder(g); b = shoulder(b)
            r = ((r - .5f) * contrast + .5f).coerceIn(0f, 1f)
            g = ((g - .5f) * contrast + .5f).coerceIn(0f, 1f)
            b = ((b - .5f) * contrast + .5f).coerceIn(0f, 1f)
            val y = .2126f*r + .7152f*g + .0722f*b
            r = (y + (r-y)*sat + warmth).coerceIn(0f, 1f)
            g = (y + (g-y)*sat).coerceIn(0f, 1f)
            b = (y + (b-y)*sat - warmth).coerceIn(0f, 1f)
            pixels[i] = Color.rgb((r*255).toInt(), (g*255).toInt(), (b*255).toInt())
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(pixels, 0, w, 0, 0, w, h) }
    }
    private fun shoulder(v: Float) = if (v > .82f) .82f + (v-.82f)*.72f else v
}
