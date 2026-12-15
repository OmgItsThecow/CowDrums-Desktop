package com.cowdrums

import com.cowdrums.audio.AudioMidiExporter
import com.cowdrums.audio.BuiltInKitSynthesizer
import com.cowdrums.audio.SoundFont2Parser
import com.cowdrums.data.PresetLibrary
import com.cowdrums.model.BassPreset
import com.cowdrums.model.BuiltInKit
import com.cowdrums.model.ChannelMix
import com.cowdrums.model.DrumInstrument
import com.cowdrums.model.PatternSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

class DesktopPresetAndAudioTest {

    @Test
    fun all103PresetsAreUniqueAndCategorized() {
        val presets = PresetLibrary.builtInPresets
        assertEquals("Expected 103 built-in presets", 103, presets.size)
        assertEquals("IDs must be unique", presets.size, presets.map { it.id }.toSet().size)
        for (p in presets) {
            assertTrue("Missing subcategory on ${p.id}", p.subcategory.isNotBlank())
            assertTrue("Invalid BPM on ${p.id}", p.bpm in 40..240)
            assertTrue("Empty mainA on ${p.id}", p.mainA.rows.isNotEmpty())
            assertTrue("Empty varB on ${p.id}", p.varB.rows.isNotEmpty())
            assertTrue("Empty fill on ${p.id}", p.fill.rows.isNotEmpty())
        }
    }

    @Test
    fun bundledSf2ResourceLoadsAllDrumKitsAndBassPresets() {
        val stream = javaClass.getResourceAsStream("/soundfonts/GeneralUser_GS_Drums.sf2")
        assertNotNull("Bundled SF2 resource missing from classpath", stream)
        val bytes = stream!!.use { it.readBytes() }

        val presets = SoundFont2Parser.listPresets(bytes)
        assertEquals(31, presets.size)

        for (kit in BuiltInKit.entries) {
            val samples = SoundFont2Parser.loadKitSamples(bytes, bank = 128, preset = kit.sf2Preset, applyLoFi = kit.applyLoFiFilter)
            assertEquals(DrumInstrument.ALL.size, samples.size)
            for (inst in DrumInstrument.ALL) {
                val pcm = samples[inst]!!
                assertTrue("Too short: $kit/$inst", pcm.size > 500)
                assertTrue("Silent: $kit/$inst", pcm.maxOf { abs(it) } > 0.2f)
            }
        }

        for (bp in BassPreset.entries) {
            val notes = SoundFont2Parser.loadBassNotes(bytes, bank = bp.bank, preset = bp.gmProgram, midiRange = 24..59)
            assertEquals("Bass $bp missing notes", 36, notes.size)
            assertTrue("Bass $bp C2 too short", notes[36]!!.size > 2000)
            for (m in 24..58) {
                val a = notes[m]!!
                val b = notes[m + 1]!!
                val compareLen = minOf(a.size, b.size, 4096)
                var maxDiff = 0f
                for (i in 0 until compareLen) {
                    val d = abs(a[i] - b[i])
                    if (d > maxDiff) maxDiff = d
                }
                assertTrue("Bass $bp notes $m and ${m + 1} produced identical audio (pitch clamped!)", maxDiff > 0.02f)
            }
        }
    }

    @Test
    fun wavAndMidiExportWorkOnDesktop() {
        val preset = PresetLibrary.builtInPresets.first()
        val kit = BuiltInKitSynthesizer.renderKit(BuiltInKit.ACOUSTIC)
        val mixer = DrumInstrument.ALL.associateWith { ChannelMix() }

        val wavOut = ByteArrayOutputStream()
        AudioMidiExporter.exportPatternToWav(wavOut, preset, PatternSlot.MAIN_A, preset.bpm, preset.swing, 1, kit, mixer)
        val wav = wavOut.toByteArray()
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))

        val midOut = ByteArrayOutputStream()
        AudioMidiExporter.exportPatternToMidi(midOut, preset, PatternSlot.MAIN_A, preset.bpm, preset.swing, 2)
        val mid = midOut.toByteArray()
        assertEquals("MThd", String(mid, 0, 4, Charsets.US_ASCII))
        assertEquals("MTrk", String(mid, 14, 4, Charsets.US_ASCII))
    }

    @Test
    fun autoUpdaterVersionComparisonWorks() {
        assertTrue(com.cowdrums.update.DesktopAppUpdater.currentVersion.isNotBlank())
        assertTrue(com.cowdrums.update.DesktopAppUpdater.isNewerVersion("v1.1.12", "1.1.0"))
        assertTrue(com.cowdrums.update.DesktopAppUpdater.isNewerVersion("1.2.0", "1.1.99"))
        assertTrue(!com.cowdrums.update.DesktopAppUpdater.isNewerVersion("v1.1.0", "1.1.0"))
        assertTrue(!com.cowdrums.update.DesktopAppUpdater.isNewerVersion("1.0.9", "1.1.0"))
    }

    @Test
    fun masterEffectsDspAndControllerFxLayoutsWork() {
        // 1. M-VAVE Bluetooth MIDI controller profiles (SMC-PAD, SMK-37 Pro, SMK-25 Mini) map all FX params
        val profiles = com.cowdrums.model.MidiControllerProfiles.ALL
        assertEquals("Expected exactly 3 M-VAVE controller profiles", 3, profiles.size)
        for (p in profiles) {
            assertEquals("M-VAVE", p.brand)
            assertEquals("Profile ${p.id} must map all FX params", com.cowdrums.model.MixerEffectParam.entries.size, p.fxMappings.size)
            for ((param, binding) in p.fxMappings) {
                assertTrue("Unassigned FX $param on ${p.id}", binding.isAssigned)
                assertTrue("Empty hardware label on ${p.id}/$param", binding.hardwareLabel.isNotBlank())
            }
        }
        assertEquals(com.cowdrums.model.MidiTransportAction.PLAY_PAUSE, com.cowdrums.model.MidiTransportDecoder.decodeMackieNote(0, 94, 1.0f))
        assertEquals(com.cowdrums.model.MidiTransportAction.STOP, com.cowdrums.model.MidiTransportDecoder.decodeMackieNote(0, 93, 1.0f))
        assertEquals(com.cowdrums.model.MidiTransportAction.RECORD, com.cowdrums.model.MidiTransportDecoder.decodeMackieNote(0, 95, 1.0f))
        assertEquals(com.cowdrums.model.MidiTransportAction.PLAY_PAUSE, com.cowdrums.model.MidiTransportDecoder.decodeMmcSysEx(listOf(0xF0, 0x7F, 0x7F, 0x06, 0x02, 0xF7)))
        assertEquals(com.cowdrums.model.MidiTransportAction.STOP, com.cowdrums.model.MidiTransportDecoder.decodeRealtime(0xFC))
        assertEquals(com.cowdrums.model.MidiTransportAction.PLAY_PAUSE, com.cowdrums.model.MidiTransportDecoder.decodeTransportCc(118, 1.0f))

        // 2. Real-time MasterEffectsProcessor produces clean, non-NaN stereo output with Filter, Drive, Reverb, Delay, Punch
        val dsp = com.cowdrums.audio.MasterEffectsProcessor(44100)
        val fx = com.cowdrums.model.MixerEffects(
            filterCutoff = 0.55f,
            filterResonance = 0.45f,
            reverbMix = 0.50f,
            delayMix = 0.45f,
            delayFeedback = 0.55f,
            drive = 0.40f,
            masterVolume = 0.85f
        )
        var tailEnergy = 0.0
        for (i in 0 until 22050) {
            val impulse = if (i < 64) kotlin.math.sin(i * 0.25).toFloat() * 0.8f else 0f
            dsp.processSample(impulse, impulse, fx, bpm = 120)
            assertTrue("NaN L at $i", !dsp.outL.isNaN() && dsp.outL.isFinite())
            assertTrue("NaN R at $i", !dsp.outR.isNaN() && dsp.outR.isFinite())
            if (i > 2000) tailEnergy += abs(dsp.outL) + abs(dsp.outR)
        }
        assertTrue("Expected reverb/delay tail energy > 1.0, got $tailEnergy", tailEnergy > 1.0)
    }
}
