package com.tmwrath.tmw

internal data class CoverFrame(val travel: Float, val grid: Float, val panel: Float, val words: Float)

internal fun coverFrame(time: Float): CoverFrame {
    fun ease(start: Float, end: Float): Float {
        val t = ((time - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    return CoverFrame(ease(0f, .82f), 1f - ease(0f, .42f), ease(.34f, .83f), ease(.54f, 1f))
}
