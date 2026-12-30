package com.mojieniko.mygomusic.tv.core.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.mojieniko.mygomusic.tv.core.lyrics.AudioRhythmState
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 零权限 PCM 频谱采集处理器：直接挂接 ExoPlayer DefaultAudioSink，
 * 原样透传音频帧（零修改、零失真），同时在 1024 点窗口上提取 5 对数频段与重低音瞬态脉冲。
 */
@UnstableApi
class AudioSpectrumProcessor : BaseAudioProcessor() {
    companion object {
        private const val FFT_SIZE = 1024
        private val BAND_EDGES_HZ = doubleArrayOf(42.0, 140.0, 400.0, 1400.0, 4500.0, 14000.0)
    }

    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val monoRing = FloatArray(FFT_SIZE)
    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)
    private var writePos = 0
    private var recentBassMean = 0.15

    @Volatile
    var latestRhythm: AudioRhythmState? = null
        private set

    @Volatile
    var analysisEnabled: Boolean = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        // 非律动舞台界面直接零计算透传 PCM，避免无谓的音频线程负载
        if (analysisEnabled) {
            val sampleView = inputBuffer.duplicate().order(inputBuffer.order())
            val channels = max(1, inputAudioFormat.channelCount)
            val encoding = inputAudioFormat.encoding
            val bytesPerSample = when (encoding) {
                C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
                C.ENCODING_PCM_24BIT -> 3
                else -> 2
            }
            val frameSize = bytesPerSample * channels
            val frameCount = remaining / frameSize

            for (f in 0 until frameCount) {
                var mono = 0f
                for (c in 0 until channels) {
                    val s = when (encoding) {
                        C.ENCODING_PCM_FLOAT -> sampleView.float
                        C.ENCODING_PCM_32BIT -> sampleView.int / 2147483648f
                        C.ENCODING_PCM_24BIT -> {
                            val b0 = sampleView.get().toInt() and 0xFF
                            val b1 = sampleView.get().toInt() and 0xFF
                            val b2 = sampleView.get().toInt()
                            ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                        }
                        else -> sampleView.short / 32768f
                    }
                    mono += s
                }
                monoRing[writePos++] = mono / channels
                if (writePos >= FFT_SIZE) {
                    writePos = 0
                    computeBands(inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0))
                }
            }
        }

        // 原样透传 PCM
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private fun computeBands(sampleRate: Double) {
        for (i in 0 until FFT_SIZE) {
            real[i] = monoRing[i] * hannWindow[i]
            imag[i] = 0f
        }
        fftRadix2(real, imag)

        val norm = FFT_SIZE / 2.0
        val bands = FloatArray(5)
        for (b in 0 until 5) {
            val lo = ((BAND_EDGES_HZ[b] * FFT_SIZE) / sampleRate).toInt().coerceIn(1, FFT_SIZE / 2 - 1)
            val hi = max(lo + 1, ((BAND_EDGES_HZ[b + 1] * FFT_SIZE) / sampleRate).toInt().coerceIn(1, FFT_SIZE / 2))
            var sum = 0.0
            for (k in lo until hi) {
                val re = real[k].toDouble()
                val im = imag[k].toDouble()
                sum += sqrt(re * re + im * im)
            }
            var mag = (sum / max(1, hi - lo)) / norm
            mag *= (1.0 + b * 0.42)
            val db = 20.0 * log10(mag + 1e-9)
            bands[b] = ((db + 58.0) / 50.0).coerceIn(0.0, 1.0).toFloat()
        }

        val bass = min(1.0, bands[0] * 0.62 + bands[1] * 0.38)
        val flux = max(0.0, bass - recentBassMean * 1.12)
        val pulse = min(1.0, flux * 4.4)
        recentBassMean = recentBassMean * 0.88 + bass * 0.12
        val vocal = min(1.0, bands[2] * 0.68 + bands[3] * 0.32)
        val treble = min(1.0, bands[3] * 0.35 + bands[4] * 0.65)
        val energy = min(1.0, bands[0] * 0.25 + bands[1] * 0.22 + bands[2] * 0.28 + bands[3] * 0.15 + bands[4] * 0.10)

        latestRhythm = AudioRhythmState(bands, bass, vocal, treble, energy, pulse, isRealAudio = true)
    }

    private fun fftRadix2(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang).toFloat()
            val wlenIm = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
