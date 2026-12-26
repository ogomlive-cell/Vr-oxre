package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

object SoundHelper {
    private val ytRegex = Regex("""(?:v=|youtu\.be/|shorts/|embed/|live/)([\w-]{11})""")
    private val ytIdRegex = Regex("""^[\w-]{11}$""")

    fun parseYouTubeId(input: String): String? {
        val s = input.trim()
        val match = ytRegex.find(s)
        if (match != null) return match.groupValues[1]
        return if (ytIdRegex.matches(s)) s else null
    }

    fun normalizeWebUrl(input: String): String {
        val u = input.trim()
        if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) {
            return u
        }
        val looksLikeDomain = Regex("""\.[a-z]{2,}(/|$)""", RegexOption.IGNORE_CASE).containsMatchIn(u) && !u.contains(' ')
        return if (looksLikeDomain) {
            "https://$u"
        } else {
            "https://en.m.wikipedia.org/w/index.php?search=${java.net.URLEncoder.encode(u, "UTF-8")}"
        }
    }

    fun playTestBeep() {
        playTone(freqHz = 660.0, durationMs = 380, volume = 0.3f)
    }

    fun playPopSound() {
        playTone(freqHz = 520.0, durationMs = 85, volume = 0.28f, sweepEndHz = 980.0)
    }

    fun playClickSound() {
        playTone(freqHz = 880.0, durationMs = 40, volume = 0.14f)
    }

    private fun playTone(
        freqHz: Double,
        durationMs: Int,
        volume: Float,
        sweepEndHz: Double? = null
    ) {
        thread(isDaemon = true) {
            runCatching {
                val sampleRate = 22050
                val numSamples = (sampleRate * durationMs) / 1000
                val buffer = ShortArray(numSamples)
                var phase = 0.0
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / numSamples
                    val env = if (t < 0.08) t / 0.08 else if (t > 0.78) (1.0 - t) / 0.22 else 1.0
                    val freq = if (sweepEndHz != null) freqHz + (sweepEndHz - freqHz) * t else freqHz
                    phase += 2.0 * PI * freq / sampleRate
                    buffer[i] = (sin(phase) * env * volume * Short.MAX_VALUE).toInt().toShort()
                }
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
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
                    .setBufferSizeInBytes(maxOf(minBuf, buffer.size * 2))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buffer, 0, buffer.size)
                track.play()
                Thread.sleep((durationMs + 80).toLong())
                track.release()
            }
        }
    }
}
