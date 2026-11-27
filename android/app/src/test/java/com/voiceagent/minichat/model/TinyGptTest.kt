package com.voiceagent.minichat.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Checks that the Kotlin model gives the same logits as PyTorch for the same text.
 * reference.txt is written by minillm/export_android.py from the exported checkpoint.
 */
class TinyGptTest {
    @Test
    fun matchesPyTorch() {
        val model = TinyGpt(ByteBuffer.wrap(File("src/main/assets/model.bin").readBytes()))
        val lines = javaClass.classLoader!!.getResource("reference.txt")!!.readText().trim().lines()
        val tokens = lines[0].split(" ").map { it.toInt() }
        var worst = 0f
        tokens.forEachIndexed { pos, tok ->
            val logits = model.forward(tok)
            val expected = lines[pos + 1].split(" ").map { it.toFloat() }
            for (i in expected.indices) worst = maxOf(worst, abs(logits[i] - expected[i]))
        }
        println("max |kotlin - pytorch| over ${tokens.size} positions: $worst")
        assertEquals(0f, worst, 1e-3f)
    }
}
