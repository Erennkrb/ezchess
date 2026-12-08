package de.ezchess

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A move to draw: from/to chess squares (0..63) and ARGB colour (alpha = opacity). */
data class Arrow(val from: Int, val to: Int, val color: Int)

/**
 * Arrows rendered by us, pixel by pixel, into a non-premultiplied ARGB layer anchored at (ox, oy).
 * Because we know every pixel's colour and alpha exactly, we can remove the arrows from a
 * screenshot again ([unblend]) instead of hiding them while reading the board — no blinking.
 */
class ArrowLayer(val ox: Int, val oy: Int, val w: Int, val h: Int, val argb: IntArray)

object ArrowRaster {
    /** Opacity of the arrow overlay window (Android lets touches pass only if <= 0.8). */
    const val WINDOW_ALPHA = 0.8f

    const val BEST = (200 shl 24) or (40 shl 16) or (200 shl 8) or 90       // your best move (green)
    const val OPPONENT = (190 shl 24) or (235 shl 16) or (60 shl 8) or 60   // opponent's expected move (red)

    fun center(r: BoardRect, s: Int, wb: Boolean): FloatArray {
        val f = s % 8; val rk = s / 8
        val col = if (wb) f else 7 - f
        val row = if (wb) 7 - rk else rk
        return floatArrayOf(r.x + (col + 0.5f) * r.sq, r.y + (row + 0.5f) * r.sq)
    }

    /** Convex polygons (x0,y0,x1,y1,...) in counter-clockwise-agnostic order making up one arrow. */
    fun polygons(r: BoardRect, a: Arrow, wb: Boolean): List<FloatArray> {
        val p0 = center(r, a.from, wb); val p1 = center(r, a.to, wb)
        val w = r.sq * 0.16f
        val head = r.sq * 0.42f
        val out = ArrayList<FloatArray>()
        val df = abs(a.from % 8 - a.to % 8); val dr = abs(a.from / 8 - a.to / 8)
        if ((df == 1 && dr == 2) || (df == 2 && dr == 1)) {
            val corner = if (abs(p1[0] - p0[0]) > abs(p1[1] - p0[1])) floatArrayOf(p1[0], p0[1]) else floatArrayOf(p0[0], p1[1])
            out.add(shaft(p0, corner, w, 0f, w / 2, 0f))
            out.add(shaft(corner, p1, w, head, 0f, w / 2))
            out.add(head(corner, p1, w, head))
        } else {
            out.add(shaft(p0, p1, w, head, 0f, 0f))
            out.add(head(p0, p1, w, head))
        }
        return out
    }

    private fun shaft(a: FloatArray, b: FloatArray, w: Float, head: Float, extendEnd: Float, startBack: Float): FloatArray {
        val len = hypot(b[0] - a[0], b[1] - a[1])
        val ux = (b[0] - a[0]) / len; val uy = (b[1] - a[1]) / len
        val nx = -uy * w / 2; val ny = ux * w / 2
        val sx = a[0] - ux * startBack; val sy = a[1] - uy * startBack
        val e = len - head + extendEnd + 1f // +1px overlap with the head, no seam
        val ex = a[0] + ux * e; val ey = a[1] + uy * e
        return floatArrayOf(sx + nx, sy + ny, ex + nx, ey + ny, ex - nx, ey - ny, sx - nx, sy - ny)
    }

    private fun head(a: FloatArray, b: FloatArray, w: Float, head: Float): FloatArray {
        val len = hypot(b[0] - a[0], b[1] - a[1])
        val ux = (b[0] - a[0]) / len; val uy = (b[1] - a[1]) / len
        val nx = -uy * w * 1.6f; val ny = ux * w * 1.6f
        val bx = b[0] - ux * head; val by = b[1] - uy * head
        return floatArrayOf(b[0], b[1], bx + nx, by + ny, bx - nx, by - ny)
    }

    /** Anti-aliased coverage (0..1) of a convex polygon at pixel centre (px, py). */
    private fun coverage(poly: FloatArray, px: Float, py: Float, ccw: Float): Float {
        var m = Float.MAX_VALUE
        val n = poly.size / 2
        for (i in 0 until n) {
            val x0 = poly[2 * i]; val y0 = poly[2 * i + 1]
            val x1 = poly[(2 * i + 2) % poly.size]; val y1 = poly[(2 * i + 3) % poly.size]
            val ex = x1 - x0; val ey = y1 - y0
            val len = hypot(ex, ey)
            if (len < 1e-3f) continue
            // signed distance, positive inside
            val d = ccw * ((px - x0) * ey - (py - y0) * ex) / len
            if (d < m) m = d
        }
        return (m + 0.5f).coerceIn(0f, 1f)
    }

    private fun orientation(poly: FloatArray): Float {
        var s = 0f
        val n = poly.size / 2
        for (i in 0 until n) {
            val x0 = poly[2 * i]; val y0 = poly[2 * i + 1]
            val x1 = poly[(2 * i + 2) % poly.size]; val y1 = poly[(2 * i + 3) % poly.size]
            s += x0 * y1 - x1 * y0
        }
        return if (s > 0) -1f else 1f
    }

    fun render(r: BoardRect, wb: Boolean, arrows: List<Arrow>): ArrowLayer? {
        if (arrows.isEmpty()) return null
        val ox = floor(r.x).toInt(); val oy = floor(r.y).toInt()
        val w = ceil(r.size).toInt() + 2; val h = w
        val argb = IntArray(w * h)
        val cov = FloatArray(w * h)
        for (a in arrows) {
            java.util.Arrays.fill(cov, 0f)
            var minX = w; var maxX = -1; var minY = h; var maxY = -1
            for (poly in polygons(r, a, wb)) {
                val ccw = orientation(poly)
                var bx0 = Float.MAX_VALUE; var bx1 = -Float.MAX_VALUE; var by0 = Float.MAX_VALUE; var by1 = -Float.MAX_VALUE
                for (i in poly.indices step 2) { bx0 = min(bx0, poly[i]); bx1 = max(bx1, poly[i]); by0 = min(by0, poly[i + 1]); by1 = max(by1, poly[i + 1]) }
                val x0 = max(0, floor(bx0).toInt() - ox - 1); val x1 = min(w - 1, ceil(bx1).toInt() - ox + 1)
                val y0 = max(0, floor(by0).toInt() - oy - 1); val y1 = min(h - 1, ceil(by1).toInt() - oy + 1)
                for (y in y0..y1) for (x in x0..x1) {
                    val c = coverage(poly, ox + x + 0.5f, oy + y + 0.5f, ccw)
                    val i = y * w + x
                    if (c > cov[i]) cov[i] = c
                }
                minX = min(minX, x0); maxX = max(maxX, x1); minY = min(minY, y0); maxY = max(maxY, y1)
            }
            val ca = ((a.color ushr 24) and 255) / 255f
            val cr = (a.color shr 16) and 255; val cg = (a.color shr 8) and 255; val cb = a.color and 255
            for (y in minY..maxY) for (x in minX..maxX) {
                val i = y * w + x
                val sa = cov[i] * ca
                if (sa <= 0f) continue
                // source-over onto what earlier arrows left (non-premultiplied)
                val d = argb[i]
                val da = ((d ushr 24) and 255) / 255f
                val oa = sa + da * (1 - sa)
                fun ch(s: Int, dc: Int) = ((s * sa + dc * da * (1 - sa)) / oa).roundToInt().coerceIn(0, 255)
                val a8 = (oa * 255).roundToInt().coerceIn(0, 255)
                argb[i] = (a8 shl 24) or (ch(cr, (d shr 16) and 255) shl 16) or (ch(cg, (d shr 8) and 255) shl 8) or ch(cb, d and 255)
            }
        }
        return ArrowLayer(ox, oy, w, h, argb)
    }

    /** What the screen shows: the layer composited over [img] with the window alpha (used by tests). */
    fun blend(img: Img, layer: ArrowLayer) = apply(img, layer, forward = true)

    /** Removes the arrows from a screenshot in place by inverting the alpha blend. */
    fun unblend(img: Img, layer: ArrowLayer) = apply(img, layer, forward = false)

    private fun apply(img: Img, layer: ArrowLayer, forward: Boolean) {
        for (y in 0 until layer.h) {
            val sy = layer.oy + y
            if (sy < 0 || sy >= img.h) continue
            for (x in 0 until layer.w) {
                val sx = layer.ox + x
                if (sx < 0 || sx >= img.w) continue
                val c = layer.argb[y * layer.w + x]
                val a8 = (c ushr 24) and 255
                if (a8 == 0) continue
                val a = a8 / 255f * WINDOW_ALPHA
                val o = img.px[sy * img.w + sx]
                fun ch(sh: Int): Int {
                    val oc = (o shr sh) and 255; val cc = (c shr sh) and 255
                    val v = if (forward) cc * a + oc * (1 - a) else (oc - cc * a) / (1 - a)
                    return v.roundToInt().coerceIn(0, 255)
                }
                img.px[sy * img.w + sx] = (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
            }
        }
    }
}
