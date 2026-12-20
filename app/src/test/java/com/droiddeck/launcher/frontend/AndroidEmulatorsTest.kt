package com.droiddeck.launcher.frontend

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.droiddeck.launcher.session.SessionPrefs
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AndroidEmulatorsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var roms: File

    @Before fun setUp() {
        roms = Files.createTempDirectory("roms").toFile()
        File(roms, "gc").mkdirs()
        File(roms, "gc/Chibi-Robo (USA).rvz").writeText("")
        File(roms, "ps2").mkdirs()
        File(roms, "ps2/Burnout 3 (USA).chd").writeText("")
        SessionPrefs.setRomsDir(context, roms.path)
        install("org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity")
        install("xyz.aethersx2.android", "xyz.aethersx2.android.EmulationActivity")
    }

    @Test fun anInstalledLinuxEmulatorKeepsItsGamesUntilAnotherIsChosen() {
        val linuxDolphin = { id: String -> id == "dolphin" }
        assertEquals(listOf("Chibi-Robo"), games(linuxDolphin, "dolphin"))
        assertEquals(emptyList<String>(), games(linuxDolphin, "android-dolphin"))

        SessionPrefs.setRomEmulator(context, "gc", "android-dolphin")
        assertEquals(emptyList<String>(), games(linuxDolphin, "dolphin"))
        assertEquals(listOf("Chibi-Robo"), games(linuxDolphin, "android-dolphin"))
    }

    @Test fun androidEmulatorsTakeSystemsNoInstalledLinuxEmulatorCovers() {
        val none = { _: String -> false }
        assertEquals(listOf("Chibi-Robo"), games(none, "android-dolphin"))
        assertEquals(listOf("Burnout 3"), games(none, "android-nethersx2"))
    }

    @Test fun netherSx2GetsThePathItCanOpen() {
        val emulator = Library.emulators(context) { false }.first { it.id == "android-nethersx2" }
        val intent = AndroidEmulators.launchIntent(context, emulator.app!!, emulator.games.single())
        assertEquals(ComponentName("xyz.aethersx2.android", "xyz.aethersx2.android.EmulationActivity"), intent.component)
        assertEquals(File(roms, "ps2/Burnout 3 (USA).chd").path, intent.getStringExtra("bootPath"))
    }

    @Test fun retroArchGetsTheCoreForTheSystem() {
        install("com.retroarch.aarch64", "com.retroarch.browser.retroactivity.RetroActivityFuture")
        File(roms, "gb").mkdirs()
        File(roms, "gb/Tetris (World).gb").writeText("")
        val emulator = Library.emulators(context) { false }.first { it.id == AndroidEmulators.RETROARCH }
        val intent = AndroidEmulators.launchIntent(context, emulator.app!!, emulator.games.single())
        assertEquals(File(roms, "gb/Tetris (World).gb").path, intent.getStringExtra("ROM"))
        assertTrue(intent.getStringExtra("LIBRETRO")!!.endsWith("/com.retroarch.aarch64/cores/gambatte_libretro_android.so"))
    }

    private fun games(installed: (String) -> Boolean, emulatorId: String): List<String> =
        Library.emulators(context, installed).first { it.id == emulatorId }.games.map { it.name }

    private fun install(packageName: String, activity: String) {
        val app = ApplicationInfo().apply { this.packageName = packageName }
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { this.packageName = packageName; applicationInfo = app })
        shadowOf(context.packageManager).addOrUpdateActivity(ActivityInfo().apply { this.packageName = packageName; name = activity; applicationInfo = app })
    }
}
