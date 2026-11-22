package it.franco.canzoniere.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class MetronomeEngine {

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentBeat = MutableStateFlow(0)
    val currentBeat: StateFlow<Int> = _currentBeat.asStateFlow()

    private var job: Job? = null
    private var bpm: Int = 100
    private var beatsPerBar: Int = 4
    private var soundEnabled: Boolean = true

    private val sampleRate = 44100
    private val highClickPcm: ShortArray by lazy { generateWoodClick(1100.0, 0.045) }
    private val lowClickPcm: ShortArray by lazy { generateWoodClick(720.0, 0.038) }

    private fun generateWoodClick(freqHz: Double, durationSec: Double): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val buf = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 75.0)
            val sample = sin(2.0 * PI * freqHz * t) * env * 0.75
            buf[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return buf
    }

    private fun playPcm(samples: ShortArray) {
        if (!soundEnabled) return
        try {
            val byteSize = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            CoroutineScope(Dispatchers.IO).launch {
                delay(120)
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    fun updateSettings(newBpm: Int, timeSignature: String, withSound: Boolean) {
        bpm = newBpm.coerceIn(40, 220)
        beatsPerBar = when {
            timeSignature.startsWith("3") -> 3
            timeSignature.startsWith("6") -> 6
            else -> 4
        }
        soundEnabled = withSound
    }

    fun toggle(scope: CoroutineScope, newBpm: Int, timeSignature: String, withSound: Boolean) {
        updateSettings(newBpm, timeSignature, withSound)
        if (_isPlaying.value) {
            stop()
        } else {
            start(scope)
        }
    }

    fun start(scope: CoroutineScope) {
        job?.cancel()
        _isPlaying.value = true
        job = scope.launch(Dispatchers.Default) {
            var beat = 1
            while (isActive && _isPlaying.value) {
                _currentBeat.value = beat
                playPcm(if (beat == 1) highClickPcm else lowClickPcm)
                val intervalMs = (60_000L / bpm.coerceIn(40, 220)).coerceAtLeast(180L)
                delay(intervalMs)
                beat = if (beat >= beatsPerBar) 1 else beat + 1
            }
        }
    }

    fun stop() {
        _isPlaying.value = false
        _currentBeat.value = 0
        job?.cancel()
        job = null
    }
}
