package com.asfaltoneon.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

enum class RadioStation(val title: String, val bpm: Float, val baseFreq: Float) {
    OFF("Rádio Desligada", 0f, 0f),
    MARE_88_1("Maré 88.1", 82f, 220f),
    NEON_101_3("Neon 101.3", 118f, 146.83f),
    PORTO_95_5("Porto 95.5", 130f, 98f),
    FERRO_VELHO_106_9("Ferro-Velho 106.9", 140f, 110f),
    PIRATA_BIA_99_9("Pirata da Bia 99.9", 172f, 164.81f)
}

class AudioEngine {
    @Volatile var masterVolume = 0.5f
    @Volatile var currentStation = RadioStation.NEON_101_3
    @Volatile var engineSpeedRatio = 0f
    @Volatile var sirenActive = false
    @Volatile private var gunshotBurst = 0
    @Volatile private var hornActive = false

    private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({
            val sampleRate = 22050
            val bufSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track.play()
            val buffer = ShortArray(bufSize / 2)
            var phase = 0.0
            var engPhase = 0.0
            var sirenPhase = 0.0
            var stepSamples = 0
            var stepIdx = 0
            val arp = floatArrayOf(1f, 1.25f, 1.5f, 1.875f)

            while (running) {
                val vol = masterVolume
                val st = currentStation
                val spd = engineSpeedRatio
                val samplesPerStep = if (st.bpm > 0f) ((sampleRate * 60f) / (st.bpm * 2f)).toInt() else 10000

                for (i in buffer.indices) {
                    var mix = 0.0

                    // Radio synth
                    if (st != RadioStation.OFF) {
                        stepSamples++
                        if (stepSamples >= samplesPerStep) {
                            stepSamples = 0
                            stepIdx = (stepIdx + 1) % arp.size
                        }
                        val freq = st.baseFreq * arp[stepIdx]
                        phase += 2.0 * PI * freq / sampleRate
                        val wave = sin(phase)
                        mix += (if (st == RadioStation.FERRO_VELHO_106_9) wave.coerceIn(-0.4, 0.4) * 1.8 else wave) * 0.18
                    }

                    // Engine hum
                    if (spd > 0.01f) {
                        val engFreq = 55.0 + spd * 110.0
                        engPhase += 2.0 * PI * engFreq / sampleRate
                        mix += sin(engPhase) * 0.12
                    }

                    // Siren
                    if (sirenActive) {
                        sirenPhase += 2.0 * PI * 3.0 / sampleRate
                        val sFreq = 620.0 + sin(sirenPhase) * 180.0
                        phase += 2.0 * PI * sFreq / sampleRate
                        mix += sin(phase) * 0.10
                    }

                    // Gunshot burst
                    if (gunshotBurst > 0) {
                        gunshotBurst--
                        mix += ((Math.random() * 2.0) - 1.0) * 0.45
                    }

                    // Horn
                    if (hornActive) {
                        mix += sin(phase * 1.5) * 0.20
                    }

                    val sample = (mix * vol * 32767.0).toInt().coerceIn(-32767, 32767)
                    buffer[i] = sample.toShort()
                }
                track.write(buffer, 0, buffer.size)
            }
            track.stop()
            track.release()
        }, "AsfaltoNeonAudio").apply { start() }
    }

    fun triggerGunshot() {
        gunshotBurst = 1400
    }

    fun setHorn(active: Boolean) {
        hornActive = active
    }

    fun nextStation(): RadioStation {
        val entries = RadioStation.entries
        currentStation = entries[(currentStation.ordinal + 1) % entries.size]
        return currentStation
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
    }
}
