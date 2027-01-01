package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight, 100% offline procedural audio engine using a single AudioTrack stream.
 * Synthesizes pitch-rising water pouring, bubbly resonance, chimes, splashes, and UI ticks
 * with zero external audio files or network permissions.
 */
class WaterAudioEngine(initialMuted: Boolean = false) {

    @Volatile
    private var muted: Boolean = initialMuted

    @Volatile
    private var pouring: Boolean = false

    @Volatile
    private var fillRatio: Float = 0f

    @Volatile
    private var running: Boolean = true

    private val lock = Object()
    private val activeEffects = mutableListOf<SoundEffect>()

    private var audioTrack: AudioTrack? = null
    private var workerThread: Thread? = null

    init {
        startWorker()
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) {
            synchronized(lock) {
                pouring = false
                activeEffects.clear()
                lock.notifyAll()
            }
        }
    }

    fun updatePour(isPouring: Boolean, currentFillRatio: Float) {
        fillRatio = currentFillRatio.coerceIn(0f, 1.15f)
        if (pouring != isPouring) {
            pouring = isPouring
            if (isPouring && !muted) {
                synchronized(lock) { lock.notifyAll() }
            }
        }
    }

    fun playGood(combo: Int) {
        if (muted) return
        val semitoneShift = (combo.coerceAtMost(8) - 1) * 1.0
        val factor = Math.pow(2.0, semitoneShift / 12.0).toFloat()
        enqueueEffect(
            SoundEffect.Arpeggio(
                notesHz = floatArrayOf(523.25f * factor, 659.25f * factor, 783.99f * factor),
                noteDurationSec = 0.065f,
                amplitude = 0.24f,
            )
        )
    }

    fun playPerfect(combo: Int) {
        if (muted) return
        val semitoneShift = (combo.coerceAtMost(10) - 1) * 1.0
        val factor = Math.pow(2.0, semitoneShift / 12.0).toFloat()
        enqueueEffect(
            SoundEffect.Arpeggio(
                notesHz = floatArrayOf(
                    587.33f * factor,
                    739.99f * factor,
                    880.00f * factor,
                    1174.66f * factor,
                ),
                noteDurationSec = 0.058f,
                amplitude = 0.28f,
            )
        )
    }

    fun playFail(isOverflow: Boolean) {
        if (muted) return
        if (isOverflow) {
            enqueueEffect(SoundEffect.Splash(durationSec = 0.36f, amplitude = 0.30f))
        } else {
            enqueueEffect(SoundEffect.Thud(durationSec = 0.24f, amplitude = 0.26f))
        }
    }

    fun playClick() {
        if (muted) return
        enqueueEffect(SoundEffect.Pop(startHz = 520f, endHz = 960f, durationSec = 0.055f, amplitude = 0.16f))
    }

    fun playBottleReady() {
        if (muted) return
        enqueueEffect(SoundEffect.Pop(startHz = 360f, endHz = 540f, durationSec = 0.07f, amplitude = 0.10f))
    }

    fun release() {
        running = false
        synchronized(lock) {
            activeEffects.clear()
            lock.notifyAll()
        }
        workerThread?.interrupt()
        workerThread = null
        try {
            audioTrack?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioTrack?.release()
        } catch (_: Throwable) {
        }
        audioTrack = null
    }

    private fun enqueueEffect(effect: SoundEffect) {
        synchronized(lock) {
            activeEffects.add(effect)
            lock.notifyAll()
        }
    }

    private fun startWorker() {
        workerThread = Thread({
            val sampleRate = SAMPLE_RATE
            val chunkSize = 512
            val pcmBuffer = ShortArray(chunkSize)
            val random = Random(42)

            val track = try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(chunkSize * 4)

                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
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
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                    .also { it.play() }
            } catch (_: Throwable) {
                return@Thread
            }
            audioTrack = track

            var pourGain = 0f
            var phaseResonant = 0.0
            var phaseBubble = 0.0
            var lpState = 0f
            var bpState = 0f
            var bubbleTimer = 0
            var bubbleFreq = 420f
            var bubbleEnv = 0f

            val twoPi = 2.0 * PI

            while (running) {
                val hasWork: Boolean
                synchronized(lock) {
                    hasWork = !muted && (pouring || pourGain > 0.002f || activeEffects.isNotEmpty())
                    if (!hasWork && running) {
                        try {
                            lock.wait()
                        } catch (_: InterruptedException) {
                            continue
                        }
                    }
                }
                if (!running) break

                val dt = 1f / sampleRate
                val targetPourGain = if (pouring && !muted) 1f else 0f
                val ratio = fillRatio

                for (i in 0 until chunkSize) {
                    var sample = 0f

                    // Smooth gain ramp to prevent clicks on press/release
                    pourGain += (targetPourGain - pourGain) * if (targetPourGain > pourGain) 0.014f else 0.025f

                    if (pourGain > 0.001f && !muted) {
                        // Filtered rushing noise
                        val white = random.nextFloat() * 2f - 1f
                        lpState += 0.22f * (white - lpState)
                        bpState += 0.09f * (lpState - bpState)
                        val streamNoise = (lpState - bpState) * 0.42f

                        // Rising cavity resonance matching bottle water height
                        val cavityHz = 210f + ratio * ratio * 760f
                        phaseResonant += twoPi * cavityHz / sampleRate
                        if (phaseResonant > twoPi) phaseResonant -= twoPi
                        val resonance = sin(phaseResonant).toFloat() * (0.14f + ratio * 0.14f)

                        // Organic water bubbles
                        if (bubbleTimer <= 0) {
                            bubbleTimer = (sampleRate * (0.025f + random.nextFloat() * 0.045f)).toInt()
                            bubbleFreq = (320f + ratio * 520f) * (0.85f + random.nextFloat() * 0.35f)
                            bubbleEnv = 0.22f
                        } else {
                            bubbleTimer--
                        }
                        if (bubbleEnv > 0.001f) {
                            phaseBubble += twoPi * (bubbleFreq * (1.25f - bubbleEnv * 1.4f)) / sampleRate
                            if (phaseBubble > twoPi) phaseBubble -= twoPi
                            sample += sin(phaseBubble).toFloat() * bubbleEnv * pourGain
                            bubbleEnv *= 0.9965f
                        }

                        sample += (streamNoise + resonance) * pourGain
                    }

                    // Mix active one-shot effects
                    synchronized(lock) {
                        var idx = 0
                        while (idx < activeEffects.size) {
                            val fx = activeEffects[idx]
                            val s = if (muted) 0f else fx.nextSample(dt, random)
                            sample += s
                            if (fx.done) {
                                activeEffects.removeAt(idx)
                            } else {
                                idx++
                            }
                        }
                    }

                    // Soft clip limiter
                    val clamped = sample.coerceIn(-0.92f, 0.92f)
                    pcmBuffer[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
                }

                try {
                    track.write(pcmBuffer, 0, chunkSize)
                } catch (_: Throwable) {
                    break
                }
            }
        }, "WaterAudioThread").apply {
            isDaemon = true
            start()
        }
    }

    private sealed class SoundEffect {
        var done: Boolean = false
        abstract fun nextSample(dt: Float, random: Random): Float

        class Arpeggio(
            private val notesHz: FloatArray,
            private val noteDurationSec: Float,
            private val amplitude: Float,
        ) : SoundEffect() {
            private var elapsed = 0f
            private var phase = 0.0
            private val totalDuration = notesHz.size * noteDurationSec + 0.14f

            override fun nextSample(dt: Float, random: Random): Float {
                elapsed += dt
                if (elapsed >= totalDuration) {
                    done = true
                    return 0f
                }
                val noteIdx = (elapsed / noteDurationSec).toInt().coerceIn(0, notesHz.lastIndex)
                val noteTime = elapsed - noteIdx * noteDurationSec
                val freq = notesHz[noteIdx]
                phase += 2.0 * PI * freq * dt
                val env = if (elapsed > notesHz.size * noteDurationSec) {
                    val tail = (elapsed - notesHz.size * noteDurationSec) / 0.14f
                    (1f - tail).coerceIn(0f, 1f)
                } else {
                    val attack = (noteTime / 0.008f).coerceIn(0f, 1f)
                    val decay = (1f - (noteTime / (noteDurationSec + 0.10f))).coerceIn(0f, 1f)
                    attack * decay
                }
                val tone = sin(phase).toFloat() * 0.78f + sin(phase * 2.0).toFloat() * 0.22f
                return tone * env * amplitude
            }
        }

        class Pop(
            private val startHz: Float,
            private val endHz: Float,
            private val durationSec: Float,
            private val amplitude: Float,
        ) : SoundEffect() {
            private var elapsed = 0f
            private var phase = 0.0

            override fun nextSample(dt: Float, random: Random): Float {
                elapsed += dt
                val progress = elapsed / durationSec
                if (progress >= 1f) {
                    done = true
                    return 0f
                }
                val freq = startHz + (endHz - startHz) * progress
                phase += 2.0 * PI * freq * dt
                val env = sin(progress * PI).toFloat()
                return sin(phase).toFloat() * env * amplitude
            }
        }

        class Splash(
            private val durationSec: Float,
            private val amplitude: Float,
        ) : SoundEffect() {
            private var elapsed = 0f
            private var lp = 0f
            private var phase = 0.0

            override fun nextSample(dt: Float, random: Random): Float {
                elapsed += dt
                val progress = elapsed / durationSec
                if (progress >= 1f) {
                    done = true
                    return 0f
                }
                val white = random.nextFloat() * 2f - 1f
                lp += (0.35f - progress * 0.22f) * (white - lp)
                val env = (1f - progress) * (1f - progress)
                val dropHz = 300f - progress * 190f
                phase += 2.0 * PI * dropHz * dt
                return (lp * 0.85f + sin(phase).toFloat() * 0.35f) * env * amplitude
            }
        }

        class Thud(
            private val durationSec: Float,
            private val amplitude: Float,
        ) : SoundEffect() {
            private var elapsed = 0f
            private var phase = 0.0

            override fun nextSample(dt: Float, random: Random): Float {
                elapsed += dt
                val progress = elapsed / durationSec
                if (progress >= 1f) {
                    done = true
                    return 0f
                }
                val freq = 185f - progress * 105f
                phase += 2.0 * PI * freq * dt
                val env = (1f - progress) * (1f - progress)
                return sin(phase).toFloat() * env * amplitude
            }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 22050
    }
}
