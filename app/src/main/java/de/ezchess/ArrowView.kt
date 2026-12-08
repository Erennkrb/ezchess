package de.ezchess

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View

/**
 * Full-screen, click-through view that shows the arrow layer pixel-exactly
 * (1:1, no scaling or filtering), so the service knows precisely what it put on screen.
 */
class ArrowView(ctx: Context) : View(ctx) {
    private var layer: ArrowLayer? = null
    private var bmp: Bitmap? = null
    private val loc = IntArray(2)

    fun setLayer(l: ArrowLayer?) {
        layer = l
        bmp?.recycle()
        bmp = l?.let { Bitmap.createBitmap(it.argb, it.w, it.h, Bitmap.Config.ARGB_8888) }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val l = layer ?: return
        val b = bmp ?: return
        getLocationOnScreen(loc)
        canvas.drawBitmap(b, (l.ox - loc[0]).toFloat(), (l.oy - loc[1]).toFloat(), null)
    }
}
