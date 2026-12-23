package com.tmwrath.tmw

import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import kotlin.math.max

internal fun flightScale(cropWidth: Float, cropHeight: Float, width: Int, height: Int) =
    max(cropWidth / width, cropHeight / height)

/** Draw both live renderers in one moving crop, without stretching either aspect ratio. */
internal class WallpaperFlight(private val host: FrameLayout, private val tile: View, private val preview: View) : View(host.context) {
    private fun bounds(v: View): RectF {
        val offset = IntArray(2).also { host.getLocationInWindow(it) }
        val point = IntArray(2).also { v.getLocationInWindow(it) }
        val x = (point[0] - offset[0]).toFloat()
        val y = (point[1] - offset[1]).toFloat()
        return RectF(x, y, x + v.width, y + v.height)
    }
    private val from = bounds(tile)
    private val to = bounds(preview)
    private val crop = RectF()
    var travel = 0f
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        fun blend(a: Float, b: Float) = a + travel * (b - a)
        crop.set(blend(from.left,to.left), blend(from.top,to.top), blend(from.right,to.right), blend(from.bottom,to.bottom))
        fun drawFrame(view: View, opacity: Float) {
            if (opacity <= 0f || view.width == 0 || view.height == 0) return
            val save = if (opacity < 1f) canvas.saveLayerAlpha(crop, (255 * opacity).toInt()) else canvas.save()
            canvas.clipRect(crop)
            canvas.translate(crop.centerX(), crop.centerY())
            val scale = flightScale(crop.width(), crop.height(), view.width, view.height)
            canvas.scale(scale, scale)
            canvas.translate(-view.width/2f, -view.height/2f)
            view.draw(canvas)
            canvas.restoreToCount(save)
        }
        if (travel < 1f) drawFrame(tile, 1f)
        drawFrame(preview, travel)
    }
}
