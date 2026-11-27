package com.voiceagent.minichat.model

import kotlin.math.exp
import kotlin.random.Random

/**
 * Turns the character model into a chat bot, the same way minillm/chat.py does:
 * the conversation is plain text ("User: ...\nBot: ...\n"); for each message we add
 * "User: <message>\nBot: " and let the model write characters until it outputs "\n".
 */
class ChatEngine(
    private val model: TinyGpt,
    private val vocab: List<String>,
    private val random: Random = Random.Default,
) {
    private val stoi: Map<String, Int> = vocab.withIndex().associate { it.value to it.index }
    private val history = ArrayList<Int>()      // every token of the conversation so far
    private var lastLogits: FloatArray? = null

    // Low: Mini's answers are short, learned patterns, and sums need the single most likely digit.
    var temperature = 0.25f
    var maxReplyChars = 200

    fun reset() {
        history.clear()
        model.reset()
        lastLogits = null
    }

    /** Streams the bot's reply one character at a time through [onChar]. */
    fun reply(userMessage: String, onChar: (String) -> Unit): String {
        encode("User: ${userMessage.trim()}\nBot: ").forEach(::feed)
        val out = StringBuilder()
        repeat(maxReplyChars) {
            val next = sample(lastLogits ?: return@repeat)
            val ch = vocab[next]
            feed(next)
            if (ch == "\n") return out.toString().trim()
            out.append(ch)
            onChar(ch)
        }
        feed(stoi["\n"] ?: return out.toString())   // close the turn if it ran too long
        return out.toString().trim()
    }

    private fun encode(text: String): List<Int> = text.mapNotNull { c ->
        // characters the model never saw are lower-cased if possible, otherwise skipped
        stoi[c.toString()] ?: stoi[c.lowercase()]
    }

    private fun feed(token: Int) {
        if (model.position >= model.blockSize) {
            // The context window is full: keep the most recent half of the chat and re-read it.
            val keep = history.takeLast(model.blockSize / 2)
            history.clear()
            model.reset()
            keep.forEach { history.add(it); lastLogits = model.forward(it) }
        }
        history.add(token)
        lastLogits = model.forward(token)
    }

    private fun sample(logits: FloatArray): Int {
        val t = temperature.coerceAtLeast(1e-3f)
        var max = Float.NEGATIVE_INFINITY
        for (v in logits) if (v > max) max = v
        val probs = DoubleArray(logits.size) { exp(((logits[it] - max) / t).toDouble()) }
        var r = random.nextDouble() * probs.sum()
        for (i in probs.indices) {
            r -= probs[i]
            if (r <= 0) return i
        }
        return probs.lastIndex
    }
}
