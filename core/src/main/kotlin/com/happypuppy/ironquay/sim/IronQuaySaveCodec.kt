package com.happypuppy.ironquay.sim

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin atomic, corruption-safe save and settings serialization codec for Iron Quay.
 *
 * Uses header `IRONQUAY1`, an FNV-1a 32-bit integrity checksum (`crc=...`), field-level validation
 * and clamping, and atomic `.tmp` -> target rename with `.bak` fallback for file-backed storage.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
object IronQuaySaveCodec {

    const val MAGIC_V1 = "IRONQUAY1"
    private const val MAX_SCORE = 10_000_000
    private const val MAX_WAVE = 99

    fun encode(data: IronQuaySaveData): String {
        val maxMapIdx = (HarborMapCatalog.MAP_COUNT - 1).coerceAtLeast(0)
        val bestWave = data.bestWave.coerceIn(0, MAX_WAVE)
        val bestScore = data.bestScore.coerceIn(0, MAX_SCORE)
        val victories = data.victories.coerceAtLeast(0)
        val runsPlayed = data.runsPlayed.coerceAtLeast(victories)
        val body = buildString(256) {
            append("bestWave=").append(bestWave).append('\n')
            append("bestScore=").append(bestScore).append('\n')
            append("victories=").append(victories).append('\n')
            append("runsPlayed=").append(runsPlayed).append('\n')
            append("selectedMap=").append(data.selectedMapIndex.coerceIn(0, maxMapIdx)).append('\n')

            val s = data.settings
            append("sfx=").append(s.sfxEnabled).append('\n')
            append("music=").append(s.musicEnabled).append('\n')
            append("voice=").append(s.voiceEnabled).append('\n')
            append("haptics=").append(s.hapticsEnabled).append('\n')
            append("reducedMotion=").append(s.reducedMotion).append('\n')
            append("tapPlaceWalls=").append(s.tapPlaceWalls).append('\n')
            append("reticleAiming=").append(s.reticleAiming).append('\n')
            append("leftHandedDock=").append(s.leftHandedDock).append('\n')
        }

        val crc = fnv1a32Hex(body)
        return buildString(body.length + 32) {
            append(MAGIC_V1).append('\n')
            append(body)
            append("crc=").append(crc).append('\n')
        }
    }

    /**
     * Decodes a serialized `IRONQUAY1` payload, returning `null` if header is unknown or
     * (when [requireValidChecksum] is `true`) if the FNV-1a checksum is missing or mismatched.
     */
    fun decodeOrNull(raw: String?, requireValidChecksum: Boolean = true): IronQuaySaveData? {
        if (raw.isNullOrBlank()) return null
        val normalizedLines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (normalizedLines.firstOrNull() != MAGIC_V1) return null

        val bodyLines = mutableListOf<String>()
        var declaredCrc: String? = null
        for (line in normalizedLines.drop(1)) {
            if (line.startsWith("crc=")) {
                declaredCrc = line.removePrefix("crc=").trim()
            } else {
                bodyLines.add(line)
            }
        }

        if (requireValidChecksum) {
            val recomputedBody = if (bodyLines.isEmpty()) "" else bodyLines.joinToString("\n", postfix = "\n")
            val expectedCrc = fnv1a32Hex(recomputedBody)
            if (declaredCrc == null || !declaredCrc.equals(expectedCrc, ignoreCase = true)) {
                return null
            }
        }

        val maxMapIdx = (HarborMapCatalog.MAP_COUNT - 1).coerceAtLeast(0)
        var bestWave = 0
        var bestScore = 0
        var victories = 0
        var runsPlayed = 0
        var selectedMap = 0
        var sfx = true
        var music = true
        var voice = true
        var haptics = true
        var reducedMotion = false
        var tapPlaceWalls = false
        var reticleAiming = false
        var leftHandedDock = false

        for (line in bodyLines) {
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()

            when (key) {
                "bestWave" -> bestWave = value.toIntOrNull()?.coerceIn(0, MAX_WAVE) ?: 0
                "bestScore" -> bestScore = value.toIntOrNull()?.coerceIn(0, MAX_SCORE) ?: 0
                "victories" -> victories = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
                "runsPlayed" -> runsPlayed = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
                "selectedMap" -> selectedMap = value.toIntOrNull()?.coerceIn(0, maxMapIdx) ?: 0
                "sfx" -> sfx = value.toBooleanStrictOrNull() ?: true
                "music" -> music = value.toBooleanStrictOrNull() ?: true
                "voice" -> voice = value.toBooleanStrictOrNull() ?: true
                "haptics" -> haptics = value.toBooleanStrictOrNull() ?: true
                "reducedMotion" -> reducedMotion = value.toBooleanStrictOrNull() ?: false
                "tapPlaceWalls" -> tapPlaceWalls = value.toBooleanStrictOrNull() ?: false
                "reticleAiming" -> reticleAiming = value.toBooleanStrictOrNull() ?: false
                "leftHandedDock" -> leftHandedDock = value.toBooleanStrictOrNull() ?: false
            }
        }

        return IronQuaySaveData(
            bestWave = bestWave,
            bestScore = bestScore,
            victories = victories,
            runsPlayed = runsPlayed.coerceAtLeast(victories),
            selectedMapIndex = selectedMap,
            settings = IronQuaySettings(
                sfxEnabled = sfx,
                musicEnabled = music,
                voiceEnabled = voice,
                hapticsEnabled = haptics,
                reducedMotion = reducedMotion,
                tapPlaceWalls = tapPlaceWalls,
                reticleAiming = reticleAiming,
                leftHandedDock = leftHandedDock,
            ),
        )
    }

    fun decode(raw: String?): IronQuaySaveData =
        decodeOrNull(raw, requireValidChecksum = true) ?: IronQuaySaveData()

    fun writeAtomic(targetFile: File, data: IronQuaySaveData) {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }

        val payload = encode(data).toByteArray(StandardCharsets.UTF_8)
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        val bakFile = File(targetFile.parentFile, "${targetFile.name}.bak")

        FileOutputStream(tmpFile).use { fos ->
            fos.write(payload)
            fos.flush()
            fos.fd.sync()
        }

        if (targetFile.exists()) {
            val existingValid = decodeOrNull(
                runCatching { targetFile.readText(StandardCharsets.UTF_8) }.getOrNull(),
                requireValidChecksum = true,
            ) != null
            if (existingValid) {
                if (bakFile.exists()) bakFile.delete()
                targetFile.copyTo(bakFile, overwrite = true)
            }
        }

        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    fun readSafe(targetFile: File): IronQuaySaveData {
        val primaryRaw = runCatching {
            if (targetFile.exists()) targetFile.readText(StandardCharsets.UTF_8) else null
        }.getOrNull()
        decodeOrNull(primaryRaw, requireValidChecksum = true)?.let { return it }

        val bakFile = File(targetFile.parentFile, "${targetFile.name}.bak")
        val backupRaw = runCatching {
            if (bakFile.exists()) bakFile.readText(StandardCharsets.UTF_8) else null
        }.getOrNull()
        decodeOrNull(backupRaw, requireValidChecksum = true)?.let { return it }

        return IronQuaySaveData()
    }

    internal fun fnv1a32Hex(text: String): String {
        var hash = 0x811C9DC5.toInt()
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        for (b in bytes) {
            hash = hash xor (b.toInt() and 0xFF)
            hash *= 0x01000193
        }
        return (hash.toLong() and 0xFFFFFFFFL).toString(16).padStart(8, '0')
    }
}
