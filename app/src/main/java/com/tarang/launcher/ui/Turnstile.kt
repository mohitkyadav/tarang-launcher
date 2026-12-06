package com.tarang.launcher.ui

import android.graphics.Matrix
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The turnstile transition, ported 1:1 from the reference demo (turnstile-phone.html, "Feather"):
//
//   out: rotateY(0 -> -80deg), 260ms cubic-bezier(.7, 0, .84, 0); opacity holds 1 to 60%, then -> 0
//   in:  rotateY(80deg -> 0), 380ms cubic-bezier(.1, .9, .2, 1);  opacity 0 -> 1 by 20%
//   back reverses the angles: out 0 -> 80deg, in -80deg -> 0.
//   Each visible tile starts 40ms after the one before it (top to bottom, then left to right). The
//   tapped tile goes last, with 70ms more. Every tile hinges on the SCREEN's left edge, and all of
//   them share one camera at the screen centre.
//
// The easing is on the whole animation (as in the Web Animations API), and the keyframes interpolate
// linearly in that eased progress.
private const val OUT_MS = 260f
private const val IN_MS = 380f
private const val STAGGER_MS = 40f
private const val TAP_EXTRA_MS = 70f
private const val SWING_DEG = 80f
private val OutEasing = CubicBezierEasing(0.7f, 0f, 0.84f, 0f)
private val InEasing = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)

// The demo uses `perspective: 1000px` on a 360px-wide screen. Keep the same ratio to the screen width,
// so a tile at the right edge of the TV swings with the same depth as one at the right edge of the phone.
private const val PERSPECTIVE_PER_WIDTH = 1000f / 360f

/** Forward goes into an app; back returns from one. */
enum class TurnDirection { FORWARD, BACK }

private enum class Phase { OUT, IN }

/** One tile: its place on screen (root px) and its own matrix buffers, so a frame allocates nothing. */
class TurnstileSlot(val key: String) {
    internal var x = 0f
    internal var y = 0f
    internal var w = 0f
    internal var h = 0f

    /** Start delay in the running phase. Negative: the tile is not part of the phase. */
    internal var delayMs = -1f
    internal val src = FloatArray(8)
    internal val dst = FloatArray(8)
    internal val matrix = Matrix()
}

/**
 * Drives the turnstile for a set of tiles. The tiles read the state only at draw time (see
 * [turnstileTile]), so an animation frame redraws the tiles and recomposes nothing.
 *
 * [timeScale] is the duration scale (1 = normal; the system animator scale times the user's speed
 * setting). With 0, the caller must skip the
 * animation.
 */
@Stable
class Turnstile(timeScale: Float = 1f) {
    /** The duration scale. A change applies to the next animation. */
    var timeScale: Float = timeScale
    private val slots = HashMap<String, TurnstileSlot>()

    private var phase by mutableStateOf<Phase?>(null)
    private var started by mutableStateOf(false)
    private var elapsed by mutableFloatStateOf(0f)
    private var direction = TurnDirection.FORWARD

    internal var screenW = 0f
    internal var screenH = 0f

    /** True while a phase runs, or while the tiles wait hidden. The home ignores input then. */
    val busy: Boolean get() = phase != null

    /**
     * Adds a tile's own [slot]. A tile that moves in the layout is composed again with a new slot, so
     * the newest slot for a key replaces the older one.
     */
    internal fun attach(slot: TurnstileSlot) {
        slots[slot.key] = slot
    }

    /**
     * Removes [slot] only when it is still the slot for its key. The old copy of a moved tile can be
     * removed after the new copy attached, and it must not remove the new slot.
     */
    internal fun release(slot: TurnstileSlot) {
        if (slots[slot.key] === slot) slots.remove(slot.key)
    }

    /**
     * Hides every tile at the first frame of an "in" phase, before it starts. Call it before the home
     * shows (first composition, or when the activity stops) so the tiles never flash at rest.
     */
    fun holdHidden(dir: TurnDirection) {
        for (s in slots.values) s.delayMs = -1f
        direction = dir
        elapsed = 0f
        started = false
        phase = Phase.IN
    }

    /** Swings the visible tiles out. [tappedKey] leaves last. The tiles stay hidden at the end. */
    suspend fun playOut(dir: TurnDirection, tappedKey: String?) = play(Phase.OUT, dir, tappedKey)

    /** Swings the visible tiles in. The tiles are at rest at the end. */
    suspend fun playIn(dir: TurnDirection) {
        play(Phase.IN, dir, null)
        phase = null
        started = false
        for (s in slots.values) s.delayMs = -1f
    }

    /** Shows the tiles at rest at once (no animation). */
    fun reset() {
        phase = null
        started = false
        for (s in slots.values) s.delayMs = -1f
    }

    private suspend fun play(which: Phase, dir: TurnDirection, tappedKey: String?) {
        val total = order(tappedKey) + (if (which == Phase.OUT) OUT_MS else IN_MS) * timeScale
        direction = dir
        elapsed = 0f
        phase = which
        started = true
        var start = -1L
        while (true) {
            val done = withFrameMillis { now ->
                if (start < 0) start = now
                elapsed = (now - start).toFloat()
                elapsed >= total
            }
            if (done) break
        }
        elapsed = total // land exactly on the last keyframe
    }

    /** Gives each visible tile its start delay, as the demo's targets() and order() do. Returns the last delay. */
    private fun order(tappedKey: String?): Float {
        val visible = ArrayList<TurnstileSlot>(slots.size)
        for (s in slots.values) {
            s.delayMs = -1f
            val onScreen = s.x + s.w > 1f && s.x < screenW - 1f && s.y + s.h > 1f && s.y < screenH - 1f
            if (onScreen) visible.add(s)
        }
        visible.sortWith(compareBy<TurnstileSlot>({ it.y.roundToInt() }, { it.x }))
        val tapped = visible.indexOfFirst { it.key == tappedKey }
        if (tapped >= 0) visible.add(visible.removeAt(tapped))
        var last = 0f
        visible.forEachIndexed { i, s ->
            var d = i * STAGGER_MS
            if (tapped >= 0 && i == visible.lastIndex && visible.size > 1) d += TAP_EXTRA_MS
            s.delayMs = d * timeScale
            last = s.delayMs
        }
        return last
    }

    /** The tile's rotateY angle (degrees) and opacity in the current frame. */
    internal fun pose(slot: TurnstileSlot, out: FloatArray) {
        val which = phase
        if (which == null) {
            out[0] = 0f; out[1] = 1f; return
        }
        if (slot.delayMs < 0f) {
            // Not part of the phase: hidden until an "in" phase starts, otherwise at rest.
            out[0] = 0f; out[1] = if (which == Phase.IN && !started) 0f else 1f; return
        }
        val dur = (if (which == Phase.OUT) OUT_MS else IN_MS) * timeScale
        val t = ((elapsed - slot.delayMs) / dur).coerceIn(0f, 1f)
        val back = direction == TurnDirection.BACK
        if (which == Phase.OUT) {
            val e = OutEasing.transform(t)
            val a1 = if (back) SWING_DEG else -SWING_DEG
            out[0] = a1 * e
            out[1] = if (e < 0.6f) 1f else 1f - (e - 0.6f) / 0.4f
        } else {
            val e = InEasing.transform(t)
            val a0 = if (back) -SWING_DEG else SWING_DEG
            out[0] = a0 * (1f - e)
            out[1] = if (e < 0.2f) e / 0.2f else 1f
        }
    }

    /**
     * Maps the tile's rectangle to where the 3D rotation puts it on screen: rotateY about the screen's
     * left edge, then a perspective divide about the screen centre (CSS `perspective` maths). A planar
     * rectangle under that projection is exactly a 2D projective map, so four corners define it.
     */
    internal fun matrix(slot: TurnstileSlot, angleDeg: Float, w: Float, h: Float): Matrix {
        val rad = Math.toRadians(angleDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val p = PERSPECTIVE_PER_WIDTH * screenW
        val ox = screenW / 2f
        val oy = screenH / 2f
        val src = slot.src
        val dst = slot.dst
        src[0] = 0f; src[1] = 0f
        src[2] = w; src[3] = 0f
        src[4] = w; src[5] = h
        src[6] = 0f; src[7] = h
        var i = 0
        while (i < 8) {
            val x = slot.x + src[i] // distance from the hinge (the screen's left edge)
            val y = slot.y + src[i + 1]
            val z = -x * s // CSS rotateY: x' = x cos, z' = -x sin (positive z comes toward the viewer)
            val k = p / (p - z)
            dst[i] = ox + (x * c - ox) * k - slot.x
            dst[i + 1] = oy + (y - oy) * k - slot.y
            i += 2
        }
        slot.matrix.setPolyToPoly(src, 0, dst, 0, 4)
        return slot.matrix
    }
}

/**
 * Makes this tile take part in [turnstile] under [key]. Put it first in the tile's modifier chain, so
 * the transform covers everything the tile draws (its focus outline too).
 *
 * The opacity uses [CompositingStrategy.ModulateAlpha]: no offscreen buffer, so the swung tile is not
 * clipped to its layout bounds, and a fade costs nothing extra.
 */
fun Modifier.turnstileTile(turnstile: Turnstile, slot: TurnstileSlot): Modifier {
    val pose = FloatArray(2)
    return this
        // Globally positioned, not placed: a scroll moves the tile without placing it again.
        .onGloballyPositioned { c ->
            val p = c.positionInRoot()
            slot.x = p.x
            slot.y = p.y
            slot.w = c.size.width.toFloat()
            slot.h = c.size.height.toFloat()
        }
        .graphicsLayer {
            turnstile.pose(slot, pose)
            alpha = pose[1]
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .drawWithContent {
            turnstile.pose(slot, pose)
            val angle = pose[0]
            if (angle == 0f || pose[1] == 0f) {
                if (pose[1] > 0f) drawContent()
            } else {
                drawRotated(turnstile.matrix(slot, angle, size.width, size.height))
            }
        }
}

private fun ContentDrawScope.drawRotated(m: Matrix) {
    val canvas = drawContext.canvas.nativeCanvas
    val save = canvas.save()
    canvas.concat(m)
    drawContent()
    canvas.restoreToCount(save)
}
