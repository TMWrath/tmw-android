package com.tmwrath.tmw
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class HiddenGardenTest {
    @Test fun gardenIsSelectableOriginalArtwork() {
        val item = WallpaperGalleryCatalog.presets.single { it.title == "Hidden Garden" }
        val choice = WallpaperGalleryCatalog.selectionFor(item)
        assertEquals("android.resource://com.tmwrath.tmw/drawable/wallpaper_wrath_hidden_garden", choice.uri)
        assertFalse(choice.tileEnabled)
        assertTrue(File("src/main/res/drawable-nodpi/${item.drawableName}.png").isFile)
    }
}
