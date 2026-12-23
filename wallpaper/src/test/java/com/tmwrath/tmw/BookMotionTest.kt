package com.tmwrath.tmw

import org.junit.Assert.*
import org.junit.Test

class BookMotionTest {
    @Test fun hingeOpensAsPageExpands() {
        assertEquals(BookPose(0f, 0f, 1f, 0f), bookPose(0f))
        assertEquals(BookPose(180f, 1f, 0f, 1f), bookPose(1f))
        val poses = (0..100).map { bookPose(it / 100f) }
        poses.zipWithNext().forEach { (a,b) ->
            assertTrue(a.angle <= b.angle && a.growth <= b.growth)
            assertTrue(a.shelf >= b.shelf && a.text <= b.text)
        }
        assertTrue(poses[50].angle > 90f && poses[50].growth < 1f)
    }
    @Test fun uniformZoomFillsBothPortraitAndLandscapeWithoutStretching() {
        for ((w,h) in listOf(390 to 740, 673 to 610, 900 to 290)) {
            assertEquals(1f, pageZoom(w,h,w.toFloat(),h.toFloat()),0f)
            for (step in 0..100) {
                val p = bookPose(step/100f).growth
                val cw = 168 + (w-168)*p
                val ch = 252 + (h-252)*p
                val scale = pageZoom(w,h,cw,ch)
                assertTrue(scale*w >= cw-.001f && scale*h >= ch-.001f)
            }
        }
    }
}
