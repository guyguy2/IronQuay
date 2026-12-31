package com.happypuppy.ironquay.sim

import com.happypuppy.ironquay.InMemoryPreferencesStore
import com.happypuppy.ironquay.data.IronQuayRepository
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IronQuaySaveAndGuardTest {

    @Test
    fun saveCodecRoundTripsAllFieldsAndRejectsTamperedChecksum() {
        val original = IronQuaySaveData(
            bestWave = 5,
            bestScore = 4320,
            victories = 2,
            runsPlayed = 5,
            selectedMapIndex = 2,
            settings = IronQuaySettings(
                sfxEnabled = false,
                musicEnabled = true,
                voiceEnabled = false,
                hapticsEnabled = false,
                reducedMotion = true,
                tapPlaceWalls = true,
                reticleAiming = true,
                leftHandedDock = true,
            ),
        )

        val encoded = IronQuaySaveCodec.encode(original)
        assertTrue(encoded.startsWith("${IronQuaySaveCodec.MAGIC_V1}\n"))
        assertTrue(encoded.contains("crc="))

        val decoded = IronQuaySaveCodec.decode(encoded)
        assertEquals(original, decoded)

        val tampered = encoded.replace("4320", "9999")
        assertNull(IronQuaySaveCodec.decodeOrNull(tampered, requireValidChecksum = true))
        assertEquals(IronQuaySaveData(), IronQuaySaveCodec.decode(tampered))

        assertEquals(IronQuaySaveData(), IronQuaySaveCodec.decode(""))
        assertEquals(IronQuaySaveData(), IronQuaySaveCodec.decode("BADMAGIC\nfoo=bar\n"))

        // Legacy IRONQUAY1 payload without `voice=` must decode cleanly with voiceEnabled=true.
        val legacyBody = buildString {
            append("bestWave=2\n")
            append("bestScore=750\n")
            append("victories=0\n")
            append("runsPlayed=1\n")
            append("selectedMap=0\n")
            append("sfx=true\n")
            append("music=true\n")
            append("haptics=true\n")
            append("reducedMotion=false\n")
            append("tapPlaceWalls=false\n")
            append("reticleAiming=false\n")
            append("leftHandedDock=false\n")
        }
        val legacyPayload = "${IronQuaySaveCodec.MAGIC_V1}\n${legacyBody}crc=${IronQuaySaveCodec.fnv1a32Hex(legacyBody)}\n"
        val legacyDecoded = IronQuaySaveCodec.decode(legacyPayload)
        assertEquals(750, legacyDecoded.bestScore)
        assertTrue(legacyDecoded.settings.voiceEnabled)
    }

    @Test
    fun saveCodecAtomicWriteRecoversFromBackupWhenPrimaryCorrupted() {
        val tempDir = Files.createTempDirectory("iron_quay_save_test").toFile()
        try {
            val file = File(tempDir, "save.dat")
            val first = IronQuaySaveData(
                bestWave = 3,
                bestScore = 1800,
                victories = 0,
                runsPlayed = 1,
                selectedMapIndex = 1,
            )
            val second = first.copy(
                bestWave = 5,
                bestScore = 3400,
                victories = 1,
                runsPlayed = 2,
                selectedMapIndex = 2,
            )

            IronQuaySaveCodec.writeAtomic(file, first)
            IronQuaySaveCodec.writeAtomic(file, second)
            assertEquals(second, IronQuaySaveCodec.readSafe(file))

            file.writeText("IRONQUAY1\ncorrupted=true\ncrc=00000000\n")
            assertEquals(first, IronQuaySaveCodec.readSafe(file))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun repositoryPersistsHighWaterRecordsSettingsAndHandlesCorruption() {
        val store = InMemoryPreferencesStore()
        val repo = IronQuayRepository(store)

        assertEquals(IronQuaySaveData(), repo.load())

        repo.updateSettings {
            it.copy(tapPlaceWalls = true, reticleAiming = true, leftHandedDock = true, reducedMotion = true)
        }
        repo.setSelectedMap(2)
        repo.recordRunResult(waveReached = 3, score = 1500, victory = false)
        repo.recordRunResult(waveReached = 5, score = 4200, victory = true)
        repo.recordRunResult(waveReached = 2, score = 900, victory = false)

        val loaded = repo.load()
        assertEquals(5, loaded.bestWave)
        assertEquals(4200, loaded.bestScore)
        assertEquals(1, loaded.victories)
        assertEquals(3, loaded.runsPlayed)
        assertEquals(2, loaded.selectedMapIndex)
        assertTrue(loaded.settings.tapPlaceWalls)
        assertTrue(loaded.settings.reticleAiming)
        assertTrue(loaded.settings.leftHandedDock)

        val afterReset = repo.resetProgress()
        assertEquals(0, afterReset.bestScore)
        assertEquals(0, afterReset.bestWave)
        assertEquals(0, afterReset.runsPlayed)
        assertTrue(afterReset.settings.tapPlaceWalls)

        store.putString(IronQuayRepository.SAVE_KEY, "TRUNCATED_GARBAGE")
        assertEquals(IronQuaySaveData(), repo.load())
    }

    @Test
    fun pureKotlinPackagesHaveZeroAndroidOrGdxImports() {
        var dir: File = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        val basePkg = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay")
        val pureDirs = listOf("sim", "data", "input").map { File(basePkg, it) }
        val forbiddenPrefixes = listOf(
            "import android.",
            "import androidx.",
            "import com.badlogic.gdx.",
            "BuildConfig",
        )

        var checkedFiles = 0
        for (pkgDir in pureDirs) {
            if (!pkgDir.exists()) continue
            pkgDir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    checkedFiles++
                    val lines = file.readLines()
                    for ((idx, line) in lines.withIndex()) {
                        val trimmed = line.trim()
                        for (forbidden in forbiddenPrefixes) {
                            assertFalse(
                                "Forbidden '$forbidden' in ${file.name}:${idx + 1}: $trimmed",
                                trimmed.startsWith(forbidden) || (forbidden == "BuildConfig" && trimmed.contains("BuildConfig")),
                            )
                        }
                    }
                }
        }
        assertTrue("Expected at least 10 pure-Kotlin sim/data/input source files, found $checkedFiles", checkedFiles >= 10)
    }
}
