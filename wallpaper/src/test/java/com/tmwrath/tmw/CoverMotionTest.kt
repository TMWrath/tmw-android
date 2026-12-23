package com.tmwrath.tmw

import org.junit.Assert.*
import org.junit.Test

class CoverMotionTest {
    @Test fun coverLeadsThenControlsThenLyrics() {
        assertEquals(CoverFrame(0f,1f,0f,0f), coverFrame(0f))
        assertEquals(CoverFrame(1f,0f,1f,1f), coverFrame(1f))
        assertTrue(coverFrame(.2f).travel > 0f && coverFrame(.2f).panel == 0f)
        assertTrue(coverFrame(.5f).panel > 0f && coverFrame(.5f).words == 0f)
        val frames = (0..100).map { coverFrame(it / 100f) }
        frames.zipWithNext().forEach { (a,b) ->
            assertTrue(a.travel <= b.travel && a.grid >= b.grid && a.panel <= b.panel && a.words <= b.words)
        }
    }
}
