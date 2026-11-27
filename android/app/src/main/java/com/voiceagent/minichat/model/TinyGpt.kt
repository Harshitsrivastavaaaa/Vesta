package com.voiceagent.minichat.model

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The minillm transformer, re-implemented in plain Kotlin so it runs on the phone with no
 * libraries. It mirrors minillm/model.py exactly: RMSNorm -> attention with RoPE -> SwiGLU MLP,
 * with tied input/output embeddings.
 *
 * Tokens are fed one at a time. Each layer keeps the keys and values of earlier tokens
 * (a "KV cache"), so a new token costs one small pass instead of re-reading the whole chat.
 * This class has no Android dependencies, so JVM unit tests can run it.
 */
class TinyGpt(buffer: ByteBuffer) {
    val vocabSize: Int
    val blockSize: Int
    private val nLayer: Int
    private val nHead: Int
    private val d: Int
    private val ff: Int
    private val hd: Int

    private val embed: FloatArray
    private val layers: List<Layer>
    private val normF: FloatArray

    private class Layer(
        val norm1: FloatArray, val qkv: FloatArray, val proj: FloatArray, val norm2: FloatArray,
        val gate: FloatArray, val up: FloatArray, val down: FloatArray,
        val kCache: FloatArray, val vCache: FloatArray,
    )

    private val ropeCos: FloatArray
    private val ropeSin: FloatArray

    /** Number of tokens already in the cache (the position of the next token). */
    var position = 0
        private set

    // Scratch buffers, reused for every token so generation allocates nothing.
    private val x: FloatArray
    private val h: FloatArray
    private val qkvOut: FloatArray
    private val att: FloatArray
    private val tmp: FloatArray
    private val g: FloatArray
    private val u: FloatArray
    private val scores: FloatArray
    private val logits: FloatArray

    init {
        val buf = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4).also { buf.get(it) }
        require(String(magic) == "MINI") { "model.bin is not a minillm export" }
        require(buf.int == 1) { "unsupported model.bin version" }
        vocabSize = buf.int; blockSize = buf.int; nLayer = buf.int
        nHead = buf.int; d = buf.int; ff = buf.int
        hd = d / nHead

        val floats = buf.slice().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        fun read(n: Int) = FloatArray(n).also { floats.get(it) }

        embed = read(vocabSize * d)
        layers = List(nLayer) {
            Layer(
                norm1 = read(d), qkv = read(3 * d * d), proj = read(d * d), norm2 = read(d),
                gate = read(ff * d), up = read(ff * d), down = read(d * ff),
                kCache = FloatArray(blockSize * d), vCache = FloatArray(blockSize * d),
            )
        }
        normF = read(d)

        // RoPE tables: angle = pos / theta^(2i/hd), as in model.py's rope_tables().
        val half = hd / 2
        ropeCos = FloatArray(blockSize * half)
        ropeSin = FloatArray(blockSize * half)
        for (p in 0 until blockSize) for (i in 0 until half) {
            val invFreq = 1.0 / 10000.0.pow(2.0 * i / hd)
            val a = p * invFreq
            ropeCos[p * half + i] = cos(a).toFloat()
            ropeSin[p * half + i] = sin(a).toFloat()
        }

        x = FloatArray(d); h = FloatArray(d); qkvOut = FloatArray(3 * d); att = FloatArray(d)
        tmp = FloatArray(d); g = FloatArray(ff); u = FloatArray(ff)
        scores = FloatArray(blockSize); logits = FloatArray(vocabSize)
    }

    fun reset() {
        position = 0
    }

    /** Feeds one token and returns the logits for the next one (the array is reused between calls). */
    fun forward(token: Int): FloatArray {
        check(position < blockSize) { "context full; call reset() first" }
        val pos = position
        System.arraycopy(embed, token * d, x, 0, d)

        for (l in layers) {
            // --- attention ---
            rmsNorm(h, x, l.norm1)
            matVec(qkvOut, l.qkv, h, 3 * d, d)
            rope(qkvOut, 0, pos)          // q
            rope(qkvOut, d, pos)          // k
            System.arraycopy(qkvOut, d, l.kCache, pos * d, d)
            System.arraycopy(qkvOut, 2 * d, l.vCache, pos * d, d)

            val scale = 1f / sqrt(hd.toFloat())
            for (head in 0 until nHead) {
                val off = head * hd
                var max = Float.NEGATIVE_INFINITY
                for (t in 0..pos) {
                    var s = 0f
                    val kOff = t * d + off
                    for (i in 0 until hd) s += qkvOut[off + i] * l.kCache[kOff + i]
                    s *= scale
                    scores[t] = s
                    if (s > max) max = s
                }
                var sum = 0f
                for (t in 0..pos) {
                    val e = exp(scores[t] - max); scores[t] = e; sum += e
                }
                for (i in 0 until hd) att[off + i] = 0f
                for (t in 0..pos) {
                    val w = scores[t] / sum
                    val vOff = t * d + off
                    for (i in 0 until hd) att[off + i] += w * l.vCache[vOff + i]
                }
            }
            matVec(tmp, l.proj, att, d, d)
            for (i in 0 until d) x[i] += tmp[i]

            // --- SwiGLU MLP ---
            rmsNorm(h, x, l.norm2)
            matVec(g, l.gate, h, ff, d)
            matVec(u, l.up, h, ff, d)
            for (i in 0 until ff) {
                val v = g[i]
                g[i] = v / (1f + exp(-v)) * u[i]   // silu(gate) * up
            }
            matVec(tmp, l.down, g, d, ff)
            for (i in 0 until d) x[i] += tmp[i]
        }

        rmsNorm(h, x, normF)
        matVec(logits, embed, h, vocabSize, d)   // tied output layer
        position++
        return logits
    }

    private fun rmsNorm(out: FloatArray, v: FloatArray, w: FloatArray) {
        var ss = 0f
        for (i in 0 until d) ss += v[i] * v[i]
        val r = 1f / sqrt(ss / d + 1e-6f)
        for (i in 0 until d) out[i] = w[i] * v[i] * r
    }

    /** out[rows] = W[rows, cols] * v[cols], W stored row-major like PyTorch's Linear.weight. */
    private fun matVec(out: FloatArray, w: FloatArray, v: FloatArray, rows: Int, cols: Int) {
        for (r in 0 until rows) {
            var s = 0f
            val base = r * cols
            for (c in 0 until cols) s += w[base + c] * v[c]
            out[r] = s
        }
    }

    /** Rotates each (even, odd) channel pair of every head, matching model.py's apply_rope(). */
    private fun rope(v: FloatArray, offset: Int, pos: Int) {
        val half = hd / 2
        for (head in 0 until nHead) {
            val base = offset + head * hd
            for (i in 0 until half) {
                val c = ropeCos[pos * half + i]
                val s = ropeSin[pos * half + i]
                val a = v[base + 2 * i]
                val b = v[base + 2 * i + 1]
                v[base + 2 * i] = a * c - b * s
                v[base + 2 * i + 1] = a * s + b * c
            }
        }
    }
}
