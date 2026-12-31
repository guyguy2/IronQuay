package com.happypuppy.ironquay

import com.happypuppy.ironquay.audio.IronQuayAudioController
import com.happypuppy.ironquay.audio.VoiceCallout
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated asset pipeline QA guard for Iron Quay audio, font, logo, and splash assets.
 */
class IronQuayAssetsTest {
    private val repoRoot: File by lazy {
        var dir: File = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        dir
    }

    private val assetsDir: File get() = File(repoRoot, "app/src/main/assets")

    @Test
    fun fontsAndStudioMascotExist() {
        val fontFnt = File(assetsDir, "fonts/arcade_ui.fnt")
        val fontPng = File(assetsDir, "fonts/arcade_ui.png")
        val logoPng = File(assetsDir, "images/happy_puppy_logo.png")
        assertTrue("Missing arcade_ui.fnt", fontFnt.exists() && fontFnt.length() > 0L)
        assertTrue("Missing arcade_ui.png", fontPng.exists() && fontPng.length() > 0L)
        assertTrue("Missing happy_puppy_logo.png", logoPng.exists() && logoPng.length() > 0L)

        val fontImg = ImageIO.read(fontPng)
        assertTrue("arcade_ui.png width > 0", fontImg.width > 0)
        val logoImg = ImageIO.read(logoPng)
        assertTrue("happy_puppy_logo.png width > 0", logoImg.width > 0)
    }

    @Test
    fun allAudioFilesAre16BitMono22050HzPcmWav() {
        for (key in IronQuayAudioController.SfxKey.entries) {
            val file = File(assetsDir, key.path)
            assertTrue("Missing SFX asset: ${file.path}", file.exists())
            val stats = assertValidPcmWav(file, expectedChannels = 1, expectedRate = 22050, expectedBits = 16)
            assertTrue("${file.name} peak (${stats.peakAbs}) must stay below clipping (< 32700)", stats.peakAbs < 32700)
            assertTrue("${file.name} peak (${stats.peakAbs}) must be normalized (>= 20000)", stats.peakAbs >= 20000)
        }

        val music = File(assetsDir, IronQuayAudioController.SKIRMISH_MUSIC_PATH)
        assertTrue("Missing music loop asset: ${music.path}", music.exists())
        val musicStats = assertValidPcmWav(music, expectedChannels = 1, expectedRate = 22050, expectedBits = 16)
        assertTrue("skirmish_loop.wav must contain multi-second audio", music.length() > 200_000L)
        assertTrue("skirmish_loop.wav peak (${musicStats.peakAbs}) must leave mix headroom (<= 24000)", musicStats.peakAbs <= 24000)
        assertTrue("skirmish_loop.wav start sample must cross near zero for clickless looping", kotlin.math.abs(musicStats.firstSample) <= 32)
        assertTrue("skirmish_loop.wav end sample must cross near zero for clickless looping", kotlin.math.abs(musicStats.lastSample) <= 32)

        val voiceDir = File(assetsDir, "voice")
        val voiceFiles = voiceDir.listFiles { f -> f.isFile && f.extension == "wav" }?.map { it.name }?.toSet().orEmpty()
        val registeredVoiceFiles = VoiceCallout.entries.map { File(it.path).name }.toSet()
        assertEquals("Voice asset directory must match VoiceCallout entries 1:1", registeredVoiceFiles, voiceFiles)
        assertTrue("Expected 13 voice callouts (10 original + 3 classic phrases)", VoiceCallout.entries.size == 13)

        var totalVoiceBytes = 0L
        for (callout in VoiceCallout.entries) {
            val file = File(assetsDir, callout.path)
            assertTrue("Missing voice asset: ${file.path}", file.exists())
            val stats = assertValidPcmWav(file, expectedChannels = 1, expectedRate = 22050, expectedBits = 16)
            assertTrue("${file.name} peak (${stats.peakAbs}) must stay below clipping (< 32700)", stats.peakAbs < 32700)
            assertTrue("${file.name} peak (${stats.peakAbs}) must be normalized (>= 20000)", stats.peakAbs >= 20000)
            assertTrue("${file.name} must be non-trivial speech (> 12 KB)", file.length() > 12_000L)
            assertTrue("${file.name} should stay lean (< 85 KB)", file.length() < 85_000L)
            totalVoiceBytes += file.length()
        }
        assertTrue("Total voice assets ($totalVoiceBytes B) must stay lean (< 600 KB)", totalVoiceBytes < 600_000L)
    }

    @Test
    fun splashBrandingAndDaytimePolarityAreWired() {
        val colorsXml = File(repoRoot, "app/src/main/res/values/colors.xml").readText()
        assertTrue("Daytime splash sky color #CBE8F2 must be present", colorsXml.contains("#CBE8F2", ignoreCase = true))
        assertTrue("Splash icon background #10242B must be present", colorsXml.contains("#10242B", ignoreCase = true))

        val stylesV31 = File(repoRoot, "app/src/main/res/values-v31/styles.xml").readText()
        assertTrue(
            "Android 12+ splash must reference @drawable/splash_branding_happy_puppy",
            stylesV31.contains("@drawable/splash_branding_happy_puppy"),
        )
        assertTrue(
            "Splash branding drawable must exist",
            File(repoRoot, "app/src/main/res/drawable-xxxhdpi/splash_branding_happy_puppy.webp").exists(),
        )
    }

    private data class WavSampleStats(val peakAbs: Int, val firstSample: Int, val lastSample: Int)

    private fun assertValidPcmWav(file: File, expectedChannels: Int, expectedRate: Int, expectedBits: Int): WavSampleStats {
        val bytes = file.readBytes()
        assertTrue("${file.name} too small for WAV header", bytes.size > 44)
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val riff = ByteArray(4)
            input.readFully(riff)
            assertEquals("${file.name} RIFF magic", "RIFF", String(riff, Charsets.US_ASCII))
            input.readInt() // chunk size
            val wave = ByteArray(4)
            input.readFully(wave)
            assertEquals("${file.name} WAVE magic", "WAVE", String(wave, Charsets.US_ASCII))

            val fmt = ByteArray(4)
            input.readFully(fmt)
            assertEquals("${file.name} fmt chunk", "fmt ", String(fmt, Charsets.US_ASCII))
            val fmtSize = readIntLE(input)
            assertTrue("${file.name} fmt size >= 16", fmtSize >= 16)
            val audioFormat = readShortLE(input)
            val channels = readShortLE(input)
            val sampleRate = readIntLE(input)
            readIntLE(input) // byteRate
            readShortLE(input) // blockAlign
            val bitsPerSample = readShortLE(input)

            assertEquals("${file.name} must be PCM format=1", 1, audioFormat)
            assertEquals("${file.name} channels", expectedChannels, channels)
            assertEquals("${file.name} sampleRate", expectedRate, sampleRate)
            assertEquals("${file.name} bitsPerSample", expectedBits, bitsPerSample)

            val extraFmt = fmtSize - 16
            if (extraFmt > 0) input.skipBytes(extraFmt)
            val chunkId = ByteArray(4)
            var dataSize = 0
            while (input.available() >= 8) {
                input.readFully(chunkId)
                val size = readIntLE(input)
                if (String(chunkId, Charsets.US_ASCII) == "data") {
                    dataSize = size
                    break
                }
                if (size > 0) input.skipBytes(size)
            }
            assertTrue("${file.name} must contain non-empty PCM data chunk", dataSize >= 4)
            val sampleCount = minOf(dataSize, input.available()) / 2
            var peak = 0
            var first = 0
            var last = 0
            for (i in 0 until sampleCount) {
                val lo = input.readUnsignedByte()
                val hi = input.readUnsignedByte()
                val sample = ((hi shl 8) or lo).toShort().toInt()
                if (i == 0) first = sample
                last = sample
                val absVal = kotlin.math.abs(sample)
                if (absVal > peak) peak = absVal
            }
            return WavSampleStats(peak, first, last)
        }
    }

    private fun readShortLE(input: DataInputStream): Int {
        val b0 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        return b0 or (b1 shl 8)
    }

    private fun readIntLE(input: DataInputStream): Int {
        val b0 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        val b2 = input.readUnsignedByte()
        val b3 = input.readUnsignedByte()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}
