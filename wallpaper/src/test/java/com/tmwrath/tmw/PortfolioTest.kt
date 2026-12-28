package com.tmwrath.tmw

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PortfolioTest {
    @Test fun showcaseIsLimitedToSelectedGitHubProjects() {
        assertEquals(listOf("Elysium Home", "EvoKB", "Spire", "edenAudio"), githubProjects.map { it.first })
    }

    @Test fun projectLinksOpenRepositoryRoots() {
        assertEquals(listOf(
            "https://github.com/TMWrath/Elysium-Home",
            "https://github.com/TMWrath/EvoKB",
            "https://github.com/TMWrath/Spire",
            "https://github.com/TMWrath/edenAudio-releases"
        ), githubProjects.map { (name, _) -> catalog.single { it.name == name }.githubUrl })
    }

    @Test fun edenUsesPublicBinariesAndOnlyTheOfficialSigner() {
        val app = catalog.single { it.id == "com.tmwrath.edenaudio" }
        assertEquals("edenAudio", app.name)
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("<package android:name=\"${app.id}\""))
        assertTrue(allowed(app.repo, "${app.githubUrl}/releases/download/v0.9.18/edenAudio.apk"))
        assertFalse(allowed(app.repo, "https://github.com/TMWrath/edenAudio/releases/download/v0.9.18/edenAudio.apk"))
        assertTrue(app.acceptsSigner("4e3b4ea83c19566c596d612d0e7c74f2f5eb5b6712664ccbaa6e01ffbe94e973"))
        assertFalse(app.acceptsSigner(null))
        assertFalse(app.acceptsSigner("0".repeat(64)))
    }

    @Test fun launcherAndSystemSettingsAreSeparate() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val launcher = manifest.substringBefore("android.intent.category.LAUNCHER").substringAfterLast("<activity ")
        assertTrue(launcher.contains(".HomeActivity"))
        assertTrue(File("src/main/res/xml/elysium_wallpaper.xml").readText().contains("com.tmwrath.tmw.WallpaperSettingsActivity"))
    }
    @Test fun menuDestinationsMatchRegisteredScreens() {
        assertEquals(listOf("Home", "Projects", "Wallpapers", "Writings", "Music", "App updates"), Section.values().map { it.label })
        val manifest = File("src/main/AndroidManifest.xml").readText()
        Section.values().forEach { assertTrue(manifest.contains("." + it.screen.simpleName + "\"")) }
        assertEquals(6, Section.values().map { it.screen }.distinct().size)
    }
}
