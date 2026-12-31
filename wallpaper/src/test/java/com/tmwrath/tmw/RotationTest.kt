package com.tmwrath.tmw
import org.junit.Test
import org.junit.Assert.*

class RotationTest {
    @Test fun halfMinuteIsDistinctFromLegacyMinutes() {
        assertEquals("30 seconds", Rotation.options[30])
        assertEquals(30_000L, Rotation.intervalMs(30, 1))
        assertEquals(60_000L, Rotation.intervalMs(null, 1))
        assertEquals(1_800_000L, Rotation.intervalMs(null, 30))
        assertEquals(86_400_000L, Rotation.intervalMs(null, 1440))
        assertEquals(3_600_000L, Rotation.intervalMs(0, 60))
    }
    @Test fun dissolveIsSmoothAndFinishes() {
        val alpha = (-1L..901L).map { Rotation.outgoingAlpha(it) }
        assertEquals(255, alpha.first())
        assertEquals(128, alpha[451])
        assertEquals(0, alpha.last())
        assertTrue(alpha.zipWithNext().all { (a,b) -> a-b in 0..1 })
        assertTrue(Rotation.outgoingAlpha(100) > 230)
    }
    private val mix = listOf("art", "photo:1", "tile")
    @Test fun wrapsAndRecovers() {
        assertEquals("photo:1", Rotation.next(mix,"art",false))
        assertEquals("art", Rotation.next(mix,"tile",false))
        assertEquals("art", Rotation.next(mix,"removed",false))
        assertNull(Rotation.next(emptyList(),null,true))
    }
    @Test fun shuffleNeverRepeats() {
        repeat(100) { assertTrue(Rotation.next(mix,"photo:1",true) in listOf("art","tile")) }
        assertEquals("art", Rotation.next(listOf("art"),"art",true))
    }
    @Test fun clockAndPause() {
        assertEquals(0L, Rotation.waitMs(500,500,100))
        assertEquals(0L, Rotation.waitMs(700,500,100))
        assertEquals(50L, Rotation.waitMs(450,500,100))
        assertEquals(100L, Rotation.waitMs(1,500,100))
    }
}
