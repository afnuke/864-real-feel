package com.afnuke.realfeel.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** The two synthesized background-music tracks. */
enum class MusicTrack { ORIGINAL, JINGLE_BELLS }

/**
 * Generates and plays gentle, slow, smooth elevator-style background music
 * reminiscent of The Weather Channel's "Local on the 8s".
 *
 * Two tracks, both generated 100% IN CODE with synthesized Rhodes/piano-like
 * tones: the original weather loop, and "Jingle Bells" (public domain, 1857)
 * arranged in the same recipe. The Christmas track is the default on first
 * launch (Bryan's order, Nov 21, 2026 — burned in); the toggle switches back
 * to the original. Uses AudioTrack in MODE_STATIC for zero continuous CPU
 * overhead and seamless looping.
 */
class WeatherSynthPlayer(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isMuted = MutableStateFlow(prefs.getBoolean(KEY_MUTED, false))
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _currentTrack = MutableStateFlow(loadTrackPref())
    val currentTrack: StateFlow<MusicTrack> = _currentTrack.asStateFlow()

    private fun loadTrackPref(): MusicTrack {
        return try {
            MusicTrack.valueOf(
                prefs.getString(KEY_TRACK, MusicTrack.JINGLE_BELLS.name)
                    ?: MusicTrack.JINGLE_BELLS.name
            )
        } catch (_: Exception) {
            MusicTrack.JINGLE_BELLS
        }
    }

    private var audioTrack: AudioTrack? = null
    private var isAppOnScreen = false
    private var isInitialized = false

    private val scope = CoroutineScope(Dispatchers.Default)

    init {
        scope.launch {
            initAudioTrack()
        }
    }

    private fun initAudioTrack() {
        try {
            val sampleRate = 22050
            val pcmData = when (_currentTrack.value) {
                MusicTrack.JINGLE_BELLS -> generateJingleBellsPcm(sampleRate)
                MusicTrack.ORIGINAL -> generateWeatherMusicPcm(sampleRate)
            }
            val bufferSize = pcmData.size * 2 // 16-bit PCM = 2 bytes per sample

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val format = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()

            val track = AudioTrack(
                attributes,
                format,
                bufferSize,
                AudioTrack.MODE_STATIC,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )

            track.write(pcmData, 0, pcmData.size)
            track.setLoopPoints(0, pcmData.size, -1) // Loop indefinitely
            track.setVolume(VOLUME_LEVEL)

            synchronized(this) {
                audioTrack = track
                isInitialized = true
                updatePlaybackState()
            }
        } catch (_: Exception) {
            // AudioTrack creation error fallback
        }
    }

    fun onResume() {
        synchronized(this) {
            isAppOnScreen = true
            updatePlaybackState()
        }
    }

    fun onPause() {
        synchronized(this) {
            isAppOnScreen = false
            updatePlaybackState()
        }
    }

    /**
     * Switches between the original track and Jingle Bells. The old
     * AudioTrack is stopped and released before the new one is built,
     * so the two never overlap; safe to tap quickly.
     */
    fun toggleTrack() {
        val next = when (_currentTrack.value) {
            MusicTrack.ORIGINAL -> MusicTrack.JINGLE_BELLS
            MusicTrack.JINGLE_BELLS -> MusicTrack.ORIGINAL
        }
        _currentTrack.value = next
        prefs.edit().putString(KEY_TRACK, next.name).apply()
        synchronized(this) {
            try {
                audioTrack?.stop()
                audioTrack?.release()
            } catch (_: Exception) {}
            audioTrack = null
            isInitialized = false
        }
        scope.launch {
            initAudioTrack()
        }
    }

    fun toggleMute() {
        val newMuted = !_isMuted.value
        _isMuted.value = newMuted
        prefs.edit().putBoolean(KEY_MUTED, newMuted).apply()
        synchronized(this) {
            updatePlaybackState()
        }
    }

    private fun updatePlaybackState() {
        val track = audioTrack ?: return
        if (isAppOnScreen && !_isMuted.value) {
            try {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
            } catch (_: Exception) {}
        } else {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
            } catch (_: Exception) {}
        }
    }

    fun release() {
        synchronized(this) {
            isAppOnScreen = false
            try {
                audioTrack?.stop()
                audioTrack?.release()
            } catch (_: Exception) {}
            audioTrack = null
            isInitialized = false
        }
    }

    /**
     * Synthesizes an 8-measure gentle, slow Rhodes-style electric piano chord progression
     * with mellow harmonics and soft chime accents (~72 BPM).
     */
    private fun generateWeatherMusicPcm(sampleRate: Int): ShortArray {
        val bpm = 70.0
        val beatDurationSec = 60.0 / bpm
        val measureDurationSec = beatDurationSec * 4.0
        val totalMeasures = 8
        val totalDurationSec = measureDurationSec * totalMeasures
        val totalSamples = (totalDurationSec * sampleRate).toInt()

        val mixBuffer = FloatArray(totalSamples)

        // Musical frequencies (Hz)
        val A2 = 110.00
        val C3 = 130.81
        val D3 = 146.83
        val E3 = 164.81
        val F3 = 174.61
        val G2 = 98.00
        val G3 = 196.00
        val A3 = 220.00
        val B3 = 246.94
        val C4 = 261.63
        val Cs4 = 277.18
        val D4 = 293.66
        val E4 = 329.63
        val F4 = 349.23
        val G4 = 392.00
        val A4 = 440.00
        val B4 = 493.88
        val C5 = 523.25
        val D5 = 587.33
        val E5 = 659.25
        val G5 = 783.99

        data class SynthNote(
            val freq: Double,
            val startBeat: Double,
            val durationBeats: Double,
            val velocity: Float
        )

        val notes = mutableListOf<SynthNote>()

        // Measure 1: Cmaj9 (warm, sunny morning vibe)
        // Bass
        notes.add(SynthNote(C3, 0.0, 3.8, 0.50f))
        // Chord pads
        notes.add(SynthNote(E4, 0.05, 3.6, 0.35f))
        notes.add(SynthNote(G4, 0.08, 3.6, 0.32f))
        notes.add(SynthNote(B4, 0.12, 3.5, 0.30f))
        notes.add(SynthNote(D5, 0.15, 3.4, 0.28f))
        // Gentle melodic chime
        notes.add(SynthNote(E5, 2.5, 1.8, 0.26f))

        // Measure 2: Am9 (reflective, peaceful)
        notes.add(SynthNote(A2, 4.0, 3.8, 0.50f))
        notes.add(SynthNote(C4, 4.05, 3.6, 0.35f))
        notes.add(SynthNote(E4, 4.08, 3.6, 0.32f))
        notes.add(SynthNote(G4, 4.12, 3.5, 0.30f))
        notes.add(SynthNote(B4, 4.15, 3.4, 0.28f))
        notes.add(SynthNote(C5, 6.0, 1.8, 0.25f))

        // Measure 3: Dm9 (smooth local forecast transition)
        notes.add(SynthNote(D3, 8.0, 3.8, 0.50f))
        notes.add(SynthNote(F4, 8.05, 3.6, 0.35f))
        notes.add(SynthNote(A4, 8.08, 3.6, 0.32f))
        notes.add(SynthNote(C5, 8.12, 3.5, 0.30f))
        notes.add(SynthNote(E5, 8.15, 3.4, 0.28f))
        notes.add(SynthNote(D5, 10.5, 1.8, 0.24f))

        // Measure 4: G13 / G9sus (classic Weather Channel resolving lift)
        notes.add(SynthNote(G2, 12.0, 3.8, 0.52f))
        notes.add(SynthNote(F4, 12.05, 3.6, 0.32f))
        notes.add(SynthNote(A4, 12.08, 3.6, 0.32f))
        notes.add(SynthNote(B4, 12.12, 3.5, 0.30f))
        notes.add(SynthNote(E5, 12.15, 3.4, 0.26f))
        notes.add(SynthNote(G5, 14.5, 1.8, 0.22f))

        // Measure 5: Em7 (gentle breeze)
        notes.add(SynthNote(E3, 16.0, 3.8, 0.50f))
        notes.add(SynthNote(G4, 16.05, 3.6, 0.34f))
        notes.add(SynthNote(B4, 16.08, 3.6, 0.32f))
        notes.add(SynthNote(D5, 16.12, 3.5, 0.30f))
        notes.add(SynthNote(E5, 18.0, 1.8, 0.25f))

        // Measure 6: A7b13 / A7 (mellow jazz color)
        notes.add(SynthNote(A2, 20.0, 3.8, 0.50f))
        notes.add(SynthNote(G4, 20.05, 3.6, 0.32f))
        notes.add(SynthNote(Cs4, 20.08, 3.6, 0.32f))
        notes.add(SynthNote(F4, 20.12, 3.5, 0.30f))
        notes.add(SynthNote(A4, 22.5, 1.8, 0.25f))

        // Measure 7: Dm9
        notes.add(SynthNote(D3, 24.0, 3.8, 0.50f))
        notes.add(SynthNote(F4, 24.05, 3.6, 0.35f))
        notes.add(SynthNote(A4, 24.08, 3.6, 0.32f))
        notes.add(SynthNote(C5, 24.12, 3.5, 0.30f))
        notes.add(SynthNote(E5, 26.0, 1.8, 0.26f))

        // Measure 8: G7sus4 -> G7 (gentle cadence back to C)
        notes.add(SynthNote(G2, 28.0, 3.8, 0.52f))
        notes.add(SynthNote(F4, 28.05, 3.6, 0.32f))
        notes.add(SynthNote(C5, 28.08, 1.8, 0.30f)) // sus4
        notes.add(SynthNote(B4, 30.0, 1.8, 0.28f))  // resolves to 3rd
        notes.add(SynthNote(D5, 30.5, 1.5, 0.22f))

        // Render notes into buffer with electric piano tone synthesis
        for (note in notes) {
            val startSample = (note.startBeat * beatDurationSec * sampleRate).toInt()
            val noteDurationSec = note.durationBeats * beatDurationSec
            val noteSamples = (noteDurationSec * sampleRate).toInt()
            val endSample = min(totalSamples, startSample + noteSamples)

            val freq = note.freq
            val vel = note.velocity

            for (i in startSample until endSample) {
                val t = (i - startSample).toDouble() / sampleRate
                // Attack: 15ms smooth ramp to prevent any transient clicking
                val attack = if (t < 0.015) (t / 0.015).toFloat() else 1.0f
                // Mellow exponential decay (Rhodes bell decay)
                val decay = exp(-t / 1.8).toFloat()
                val env = attack * decay * vel

                // Harmonics:
                // Fundamental sine
                val h1 = sin(2.0 * PI * freq * t).toFloat()
                // 2nd harmonic (warmth)
                val h2 = (0.28 * sin(4.0 * PI * freq * t) * exp(-t / 0.8)).toFloat()
                // 3rd harmonic (tine chime)
                val h3 = (0.09 * sin(6.0 * PI * freq * t) * exp(-t / 0.4)).toFloat()
                // 4th harmonic
                val h4 = (0.03 * sin(8.0 * PI * freq * t) * exp(-t / 0.2)).toFloat()

                mixBuffer[i] += (h1 + h2 + h3 + h4) * env
            }
        }

        // Apply a gentle 0.3s crossfade at the very end to seamlessly loop into sample 0
        val fadeSamples = (0.35 * sampleRate).toInt()
        for (i in 0 until fadeSamples) {
            val progress = i.toFloat() / fadeSamples
            val endIdx = totalSamples - fadeSamples + i
            if (endIdx in 0 until totalSamples) {
                // Crossfade tail into head
                mixBuffer[endIdx] = mixBuffer[endIdx] * (1.0f - progress) + mixBuffer[i] * progress
            }
        }

        // Find peak for normalization
        var maxVal = 0.001f
        for (sample in mixBuffer) {
            val abs = kotlin.math.abs(sample)
            if (abs > maxVal) {
                maxVal = abs
            }
        }

        // Convert to 16-bit PCM ShortArray with soft ceiling
        val pcm = ShortArray(totalSamples)
        val targetPeak = 14000.0f // Leave plenty of headroom for soft, calm listening
        val scale = targetPeak / maxVal

        for (i in 0 until totalSamples) {
            val scaled = mixBuffer[i] * scale
            val clamped = scaled.coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat())
            pcm[i] = clamped.toInt().toShort()
        }

        return pcm
    }

    /**
     * Synthesizes "Jingle Bells" (public domain, 1857) in the exact same tone
     * recipe as the original track: 70 BPM, 16 measures, maj9/G9 chord pads,
     * the full chorus melody twice (half ending, then full ending), and a
     * faint E6/G6 sleigh-bell sparkle on offbeats. Note-for-note port of
     * ~/workspace/realfeel-music/make_jingle.py (Cut D), which produced the
     * reference cut Bryan approved on Nov 7, 2026.
     */
    private fun generateJingleBellsPcm(sampleRate: Int): ShortArray {
        val bpm = 70.0
        val beatDurationSec = 60.0 / bpm
        val measureDurationSec = beatDurationSec * 4.0
        val totalMeasures = 16
        val totalDurationSec = measureDurationSec * totalMeasures
        val totalSamples = (totalDurationSec * sampleRate).toInt()

        val mixBuffer = FloatArray(totalSamples)

        fun midiFreq(midi: Int): Double = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)

        data class JingleNote(
            val freq: Double,
            val startBeat: Double,
            val durationBeats: Double,
            val velocity: Float
        )

        val notes = mutableListOf<JingleNote>()
        fun add(midi: Int, startBeat: Double, durationBeats: Double, velocity: Float) {
            notes.add(JingleNote(midiFreq(midi), startBeat, durationBeats, velocity))
        }

        // Chord plan: (bass midi, pad midis) per measure — C C C C F C G G / C C C C F C G C
        val chordC = 48 to listOf(64, 67, 71, 74) // Cmaj9
        val chordF = 41 to listOf(60, 64, 67, 69) // Fmaj9
        val chordG = 43 to listOf(65, 69, 71, 74) // G9
        val plan = listOf(
            chordC, chordC, chordC, chordC, chordF, chordC, chordG, chordG,
            chordC, chordC, chordC, chordC, chordF, chordC, chordG, chordC
        )
        for ((m, chord) in plan.withIndex()) {
            val start = m * 4.0
            add(chord.first, start, 3.8, 0.50f)
            for ((i, pad) in chord.second.withIndex()) {
                add(pad, start + 0.05 + 0.03 * i, 3.6 - 0.1 * i, 0.33f - 0.02f * i)
            }
        }

        // Chorus melody (midi, start beat within phrase, duration beats), C major
        fun phrase(offset: Double, halfEnding: Boolean) {
            val body = listOf(
                Triple(64, 0.0, 1.0), Triple(64, 1.0, 1.0), Triple(64, 2.0, 2.0),
                Triple(64, 4.0, 1.0), Triple(64, 5.0, 1.0), Triple(64, 6.0, 2.0),
                Triple(64, 8.0, 1.0), Triple(67, 9.0, 1.0), Triple(72, 10.0, 1.5),
                Triple(74, 11.5, 0.5), Triple(76, 12.0, 4.0),
                Triple(77, 16.0, 1.0), Triple(77, 17.0, 1.0), Triple(77, 18.0, 1.5),
                Triple(77, 19.5, 0.5), Triple(77, 20.0, 1.0), Triple(76, 21.0, 1.0),
                Triple(76, 22.0, 1.0), Triple(76, 23.0, 1.0)
            )
            val ending = if (halfEnding) {
                listOf(
                    Triple(76, 24.0, 1.0), Triple(74, 25.0, 1.0), Triple(74, 26.0, 1.0),
                    Triple(76, 27.0, 1.0), Triple(74, 28.0, 2.0), Triple(67, 30.0, 2.0)
                )
            } else {
                listOf(
                    Triple(79, 24.0, 1.0), Triple(79, 25.0, 1.0), Triple(77, 26.0, 1.0),
                    Triple(74, 27.0, 1.0), Triple(72, 28.0, 4.0)
                )
            }
            for ((midi, start, dur) in body + ending) {
                add(midi, start + offset, dur, 0.34f)
            }
        }
        phrase(0.0, halfEnding = true)
        phrase(32.0, halfEnding = false)

        // Faint sleigh-bell sparkle: high pings on offbeats, very low in the mix
        for (m in 0 until totalMeasures) {
            add(88, m * 4.0 + 0.5, 0.4, 0.05f) // E6 shimmer
            add(88, m * 4.0 + 2.5, 0.4, 0.05f) // E6 shimmer
            add(91, m * 4.0 + 3.5, 0.4, 0.04f) // G6
        }

        // Render notes into buffer with the same electric piano tone synthesis
        for (note in notes) {
            val startSample = (note.startBeat * beatDurationSec * sampleRate).toInt()
            val noteDurationSec = note.durationBeats * beatDurationSec
            val noteSamples = (noteDurationSec * sampleRate).toInt()
            val endSample = min(totalSamples, startSample + noteSamples)

            val freq = note.freq
            val vel = note.velocity

            for (i in startSample until endSample) {
                val t = (i - startSample).toDouble() / sampleRate
                val attack = if (t < 0.015) (t / 0.015).toFloat() else 1.0f
                val decay = exp(-t / 1.8).toFloat()
                val env = attack * decay * vel

                val h1 = sin(2.0 * PI * freq * t).toFloat()
                val h2 = (0.28 * sin(4.0 * PI * freq * t) * exp(-t / 0.8)).toFloat()
                val h3 = (0.09 * sin(6.0 * PI * freq * t) * exp(-t / 0.4)).toFloat()
                val h4 = (0.03 * sin(8.0 * PI * freq * t) * exp(-t / 0.2)).toFloat()

                mixBuffer[i] += (h1 + h2 + h3 + h4) * env
            }
        }

        // Apply a gentle 0.35s crossfade at the very end to seamlessly loop into sample 0
        val fadeSamples = (0.35 * sampleRate).toInt()
        for (i in 0 until fadeSamples) {
            val progress = i.toFloat() / fadeSamples
            val endIdx = totalSamples - fadeSamples + i
            if (endIdx in 0 until totalSamples) {
                mixBuffer[endIdx] = mixBuffer[endIdx] * (1.0f - progress) + mixBuffer[i] * progress
            }
        }

        // Find peak for normalization
        var maxVal = 0.001f
        for (sample in mixBuffer) {
            val abs = kotlin.math.abs(sample)
            if (abs > maxVal) {
                maxVal = abs
            }
        }

        // Convert to 16-bit PCM ShortArray with soft ceiling
        val pcm = ShortArray(totalSamples)
        val targetPeak = 14000.0f // Leave plenty of headroom for soft, calm listening
        val scale = targetPeak / maxVal

        for (i in 0 until totalSamples) {
            val scaled = mixBuffer[i] * scale
            val clamped = scaled.coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat())
            pcm[i] = clamped.toInt().toShort()
        }

        return pcm
    }

    companion object {
        private const val PREFS_NAME = "real_feel_prefs"
        private const val KEY_MUTED = "is_music_muted"
        private const val KEY_TRACK = "music_track"
        private const val VOLUME_LEVEL = 0.18f // Soft, ambient background level
    }
}
