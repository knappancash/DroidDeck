package com.droiddeck.launcher.frontend

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import java.io.File

class RomProvider : FileProvider()

object AndroidEmulators {
    const val RETROARCH = "android-retroarch"
    private const val ICON_PX = 192

    class Platform(val id: String, val name: String, val folders: Set<String>, val exts: Set<String>, val thumbnails: String? = null)

    class App(
        val id: String, val packages: List<String>, val activity: String, platforms: List<String> = emptyList(),
        val action: String? = null, val romExtra: String? = null, val byPath: Boolean = false, val cores: Map<String, String> = emptyMap(),
    ) {
        val platforms: List<String> = platforms + cores.keys
    }

    class Installed(val app: App, val packageName: String, val label: String, val icon: Bitmap?)

    val platforms = listOf(
        Platform("gc", "GameCube", setOf("gc", "gamecube"), setOf("iso", "rvz", "gcz", "ciso"), "Nintendo_-_GameCube"),
        Platform("wii", "Wii", setOf("wii"), setOf("iso", "rvz", "gcz", "wbfs", "ciso"), "Nintendo_-_Wii"),
        Platform("ps2", "PlayStation 2", setOf("ps2"), setOf("iso", "chd", "cso", "gz"), "Sony_-_PlayStation_2"),
        Platform("psp", "PSP", setOf("psp"), setOf("iso", "cso", "pbp", "chd"), "Sony_-_PlayStation_Portable"),
        Platform("3ds", "3DS", setOf("3ds", "n3ds"), setOf("3ds", "cci", "cxi", "3dsx", "zcci", "zcxi", "z3dsx"), "Nintendo_-_Nintendo_3DS"),
        Platform("switch", "Switch", setOf("switch"), setOf("nsp", "xci", "nro")),
        Platform("psx", "PlayStation", setOf("psx", "ps1"), setOf("cue", "chd", "pbp", "iso", "bin", "img", "ecm", "m3u"), "Sony_-_PlayStation"),
        Platform("nes", "NES", setOf("nes", "famicom"), setOf("nes", "fds", "unf", "unif", "zip", "7z"), "Nintendo_-_Nintendo_Entertainment_System"),
        Platform("snes", "SNES", setOf("snes", "sfc"), setOf("sfc", "smc", "zip", "7z"), "Nintendo_-_Super_Nintendo_Entertainment_System"),
        Platform("n64", "Nintendo 64", setOf("n64"), setOf("z64", "n64", "v64", "zip", "7z"), "Nintendo_-_Nintendo_64"),
        Platform("gb", "Game Boy", setOf("gb"), setOf("gb", "zip", "7z"), "Nintendo_-_Game_Boy"),
        Platform("gbc", "Game Boy Color", setOf("gbc"), setOf("gbc", "gb", "zip", "7z"), "Nintendo_-_Game_Boy_Color"),
        Platform("gba", "Game Boy Advance", setOf("gba"), setOf("gba", "zip", "7z"), "Nintendo_-_Game_Boy_Advance"),
        Platform("genesis", "Genesis", setOf("genesis", "megadrive"), setOf("md", "gen", "smd", "bin", "zip", "7z"), "Sega_-_Mega_Drive_-_Genesis"),
    )

    // Actions and extras follow ES-DE's Android launch commands; RetroArch cores are ES-DE's defaults.
    val apps = listOf(
        App("android-dolphin", listOf("org.dolphinemu.dolphinemu"), "org.dolphinemu.dolphinemu.ui.main.MainActivity",
            listOf("gc", "wii"), Intent.ACTION_MAIN, romExtra = "AutoStartFile"),
        App("android-nethersx2", listOf("xyz.aethersx2.android"), "xyz.aethersx2.android.EmulationActivity",
            listOf("ps2"), Intent.ACTION_MAIN, romExtra = "bootPath", byPath = true),
        App("android-ppsspp", listOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold"), "org.ppsspp.ppsspp.PpssppActivity",
            listOf("psp"), Intent.ACTION_VIEW),
        App("android-azahar", listOf("org.azahar_emu.azahar", "io.github.lime3ds.android"), "org.citra.citra_emu.activities.EmulationActivity",
            listOf("3ds")),
        App("android-eden", listOf("dev.eden.eden_emulator", "dev.legacy.eden_emulator", "dev.eden.eden_emulator.nightly", "dev.legacy.eden_emulator.nightly"),
            "org.yuzu.yuzu_emu.activities.EmulationActivity", listOf("switch"), Intent.ACTION_VIEW),
        App(RETROARCH, listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32"), "com.retroarch.browser.retroactivity.RetroActivityFuture",
            cores = mapOf(
                "nes" to "mesen", "snes" to "snes9x", "n64" to "mupen64plus_next_gles3", "gb" to "gambatte", "gbc" to "gambatte",
                "gba" to "mgba", "genesis" to "genesis_plus_gx", "psx" to "mednafen_psx",
            )),
    )

    fun platform(id: String?): Platform? = platforms.firstOrNull { it.id == id }

    fun installed(context: Context): List<Installed> {
        val pm = context.packageManager
        return apps.mapNotNull { app ->
            val pkg = app.packages.firstOrNull { runCatching { pm.getActivityInfo(ComponentName(it, app.activity), 0) }.isSuccess }
                ?: return@mapNotNull null
            val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
            Installed(app, pkg, pm.getApplicationLabel(info).toString(), runCatching { pm.getApplicationIcon(info).toBitmap(ICON_PX, ICON_PX) }.getOrNull())
        }
    }

    fun openIntent(context: Context, packageName: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(packageName) ?: context.packageManager.getLeanbackLaunchIntentForPackage(packageName)

    fun launchIntent(context: Context, emulator: Installed, rom: Library.Rom): Intent {
        val app = emulator.app
        val pkg = emulator.packageName
        val intent = Intent(app.action).setClassName(pkg, app.activity)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        app.cores[rom.platform]?.let { core ->
            // RetroArch opens content by path with its legacy storage access and loads cores from its own data folder.
            @Suppress("DEPRECATION")
            val storage = Environment.getExternalStorageDirectory()
            return intent.putExtra("ROM", rom.hostPath.path)
                .putExtra("LIBRETRO", "${File(context.applicationInfo.dataDir).parent}/$pkg/cores/${core}_libretro_android.so")
                .putExtra("CONFIGFILE", "$storage/Android/data/$pkg/files/retroarch.cfg")
        }
        // NetherSX2 stats the file with document columns that FileProvider does not serve.
        if (app.byPath) return intent.putExtra(app.romExtra, rom.hostPath.path)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.roms", rom.hostPath)
        if (app.romExtra != null) intent.putExtra(app.romExtra, uri.toString()) else intent.setDataAndType(uri, "application/octet-stream")
        // A grant on the clip covers the URI even when the app reads it from an extra.
        intent.clipData = ClipData.newRawUri(null, uri)
        return intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
