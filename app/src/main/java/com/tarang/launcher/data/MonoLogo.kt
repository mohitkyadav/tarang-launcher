package com.tarang.launcher.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.sqrt

/**
 * Makes white logos for the Metro see-through tiles (the Windows Phone 8.1 look). Each result is a
 * white image with the logo shape in its alpha, cropped to the logo.
 */
internal object MonoLogo {
    // A pixel this far (RGB distance) from the background colour is fully logo. Nearer pixels fade
    // out, which keeps the logo edges smooth.
    private const val EDGE_FROM = 28f
    private const val EDGE_TO = 90f

    // The banner background must be one flat colour on most of the border. Otherwise the banner is a
    // photo or a gradient, and a cut-out would look rough.
    private const val MIN_FLAT_BORDER = 0.8f
    private const val FLAT_DISTANCE = 40f

    // A cut-out that covers most of the image is not a logo.
    private const val MAX_INK = 0.5f

    /** Cuts the logo out of a banner with a flat background colour. Null for other banners. */
    fun fromBanner(banner: Drawable, w: Int, h: Int): ImageBitmap? {
        val bmp = banner.toBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        // The background is the most frequent colour on the border.
        val border = IntArray((w + h) * 2)
        var n = 0
        for (x in 0 until w) {
            border[n++] = px[x]
            border[n++] = px[(h - 1) * w + x]
        }
        for (y in 0 until h) {
            border[n++] = px[y * w]
            border[n++] = px[y * w + w - 1]
        }
        val counts = HashMap<Int, Int>()
        for (c in border) counts.merge(quantize(c), 1, Int::plus)
        val modeKey = counts.maxByOrNull { it.value }?.key ?: return null
        var r = 0L
        var g = 0L
        var b = 0L
        var m = 0
        for (c in border) if (quantize(c) == modeKey) {
            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; m++
        }
        val bg = (0xFF shl 24) or ((r / m).toInt() shl 16) or ((g / m).toInt() shl 8) or (b / m).toInt()
        val flat = border.count { distance(it, bg) <= FLAT_DISTANCE }.toFloat() / border.size
        if (flat < MIN_FLAT_BORDER) return null

        for (i in px.indices) {
            val c = px[i]
            val a = if ((c ushr 24) < 128) 0f else ((distance(c, bg) - EDGE_FROM) / (EDGE_TO - EDGE_FROM)).coerceIn(0f, 1f)
            px[i] = ((a * 255f).toInt() shl 24) or 0xFFFFFF
        }
        return cropToInk(px, w, h)
    }

    /**
     * The shape of an adaptive icon, from its monochrome layer (Android 13 and later) or else its
     * foreground layer. Null for an icon that is not adaptive.
     */
    fun fromIcon(icon: Drawable, size: Int): ImageBitmap? {
        if (icon !is AdaptiveIconDrawable) return null
        val layer = (if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null) ?: icon.foreground ?: return null
        return fromShape(layer, size)
    }

    /** The shape of any drawable (its alpha) in white, cropped. */
    fun fromShape(layer: Drawable, size: Int): ImageBitmap? {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        layer.setBounds(0, 0, size, size)
        layer.draw(Canvas(bmp))
        val px = IntArray(size * size)
        bmp.getPixels(px, 0, size, 0, 0, size, size)
        for (i in px.indices) px[i] = (px[i] and 0xFF000000.toInt()) or 0xFFFFFF
        return cropToInk(px, size, size)
    }

    /** Crops the white image to the logo, with a small margin. Null when it is empty or not a logo. */
    private fun cropToInk(px: IntArray, w: Int, h: Int): ImageBitmap? {
        var x0 = w
        var y0 = h
        var x1 = -1
        var y1 = -1
        var ink = 0
        for (y in 0 until h) for (x in 0 until w) {
            val a = px[y * w + x] ushr 24
            if (a > 40) {
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
            if (a > 128) ink++
        }
        if (x1 < 0 || ink.toFloat() / (w * h) > MAX_INK) return null
        val pad = 2
        x0 = (x0 - pad).coerceAtLeast(0)
        y0 = (y0 - pad).coerceAtLeast(0)
        x1 = (x1 + pad).coerceAtMost(w - 1)
        y1 = (y1 + pad).coerceAtMost(h - 1)
        val full = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createBitmap(full, x0, y0, x1 - x0 + 1, y1 - y0 + 1).asImageBitmap()
    }

    private fun quantize(c: Int): Int = (((c shr 16) and 0xF0) shl 4) or ((c shr 8) and 0xF0) or ((c and 0xF0) shr 4)

    private fun distance(c1: Int, c2: Int): Float {
        val dr = ((c1 shr 16) and 0xFF) - ((c2 shr 16) and 0xFF)
        val dg = ((c1 shr 8) and 0xFF) - ((c2 shr 8) and 0xFF)
        val db = (c1 and 0xFF) - (c2 and 0xFF)
        return sqrt((dr * dr + dg * dg + db * db).toFloat())
    }
}
