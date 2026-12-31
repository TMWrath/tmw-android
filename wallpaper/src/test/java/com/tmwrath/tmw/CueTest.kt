package com.tmwrath.tmw
import org.junit.Test
import org.junit.Assert.assertEquals
import java.io.File
class CueTest {
    @Test fun boundariesAndSeeking() {
        val starts = File("src/main/assets/books/read-along.txt").readLines().map(String::toInt).toIntArray()
        assertEquals(745, starts.size)
        assertEquals(-1, cueAt(starts,-1))
        assertEquals(744, cueAt(starts,336000))
        for (i in starts.indices.reversed()) {
            assertEquals(i,cueAt(starts,starts[i]))
            assertEquals(i-1,cueAt(starts,starts[i]-1))
        }
    }
}
