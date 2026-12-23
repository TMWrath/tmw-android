package com.tmwrath.tmw

import org.junit.Assert.*
import org.junit.Test

class WallpaperFlightTest {
    @Test fun movingCropIsFilledWithoutStretchingPortraitOrFoldablePreviews() {
        for ((w,h) in listOf(144 to 300, 275 to 300, 480 to 300)) {
            for (step in 0..100) {
                val t = coverFrame(step / 100f).travel
                val width = 162f + (w - 162) * t
                val height = 184f + (h - 184) * t
                for ((vw,vh) in listOf(162 to 184, w to h)) {
                    val scale = flightScale(width,height,vw,vh)
                    assertTrue(scale * vw >= width - .001f && scale * vh >= height - .001f)
                    if ((step == 0 && vh == 184) || (step == 100 && vh == h)) assertEquals(1f,scale,0f)
                }
            }
        }
    }
}
