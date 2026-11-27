package com.voiceagent.minichat.model

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.ToolSet
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The smart brain: a ready-made model, Qwen3.5 0.8B, run on the phone's CPU by Google's LiteRT-LM
 * runtime. It speaks Hindi and English. With [tools] it can use the internet by itself (web search,
 * web pages, weather, news), deciding when to call them; without them, the app looks things up and
 * puts the results in the message. No cloud AI is involved.
 *
 * Speed note: a phone CPU reads ("prefills") only a handful of tokens per second, and every
 * conversation starts by reading the instructions and the tool definitions. That reading is done
 * when the conversation is created ([load] / [reset]), not when the first question arrives.
 */
class OnDeviceBrain(
    private val modelPath: String,
    private val cacheDir: String,
    /** Web tools the model may call itself, or null to keep the instructions short (slow phones). */
    private val tools: ToolSet?,
    /** Built fresh for every conversation, so it can carry today's date and the chosen language. */
    private val systemPrompt: () -> String,
) : AutoCloseable {
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    /** Loads the model. Slow (several seconds) and blocking: call it off the main thread. */
    fun load() {
        Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
        val e = Engine(EngineConfig(modelPath = modelPath, backend = Backend.CPU(), cacheDir = cacheDir))
        e.initialize()
        engine = e
        conversation = e.createConversation(newConfig())
    }

    /** Sends [message] and streams the reply back in small pieces of text (tool calls run in between). */
    fun reply(message: String): Flow<String> {
        val c = conversation ?: error("The model is not loaded")
        return c.sendMessageAsync(message).map { msg ->
            msg.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        }
    }

    /** Stops a reply that is still being generated. */
    fun stop() {
        runCatching { conversation?.cancelProcess() }
    }

    /**
     * Forgets the conversation so far (also picks up a new date or language). Blocking: it reads the
     * instructions again, which takes seconds on a phone CPU, so call it off the main thread.
     */
    fun reset() {
        runCatching { conversation?.close() }
        conversation = engine?.createConversation(newConfig())
    }

    override fun close() {
        runCatching { conversation?.close() }
        runCatching { engine?.close() }
        conversation = null
        engine = null
    }

    private fun newConfig() = ConversationConfig(
        systemInstruction = Contents.of(systemPrompt()),
        tools = tools?.let { listOf(tool(it)) } ?: emptyList(),
        // Qwen's recommended sampling for direct answers, a little cooler for precise facts
        samplerConfig = SamplerConfig(topK = 20, topP = 0.8, temperature = 0.5),
        // spoken answers are short; a cap also bounds the wait on a slow phone
        maxOutputToken = 200,
        // Thinking would make a phone CPU take minutes and can loop on short questions; answer directly.
        thinkingConfig = ThinkingConfig(enableThinking = false),
        // read the instructions now, while the user isn't waiting, instead of on the first question
        prefillPrefaceOnInit = true,
    )

    companion object {
        const val FILE_NAME = "Qwen3.5-0.8B_mixed48_h1024.litertlm"
        const val SIZE_LABEL = "464 MB"
        const val DISPLAY_NAME = "Qwen3.5 0.8B"
    }
}

/**
 * Removes markup the model or runtime can let through, even when a tag is split across two
 * streamed pieces: `<think>…</think>` (hidden reasoning), `<tool_call>…</tool_call>` (a tool
 * request the runtime didn't consume) and end-of-turn tokens.
 */
class TagFilter {
    private var closing: String? = null          // the closing tag we're waiting for, while inside a block
    private val pending = StringBuilder()

    fun feed(piece: String): String {
        pending.append(piece)
        val out = StringBuilder()
        while (true) {
            val close = closing
            if (close != null) {
                val end = pending.indexOf(close)
                if (end < 0) {
                    val keep = minOf(pending.length, close.length - 1)   // could be the start of the closing tag
                    pending.delete(0, pending.length - keep)
                    return clean(out)
                }
                pending.delete(0, end + close.length)
                closing = null
            } else {
                val hit = BLOCKS.mapNotNull { (open, cl) -> pending.indexOf(open).takeIf { it >= 0 }?.let { Triple(it, open, cl) } }
                    .minByOrNull { it.first }
                if (hit == null) {
                    val safe = safeLength()
                    out.append(pending, 0, safe)
                    pending.delete(0, safe)
                    return clean(out)
                }
                out.append(pending, 0, hit.first)
                pending.delete(0, hit.first + hit.second.length)
                closing = hit.third
            }
        }
    }

    fun flush(): String {
        val rest = if (closing != null) "" else pending.toString()
        pending.clear()
        return clean(StringBuilder(rest))
    }

    /** How much of [pending] can be released without cutting a possible opening tag in half. */
    private fun safeLength(): Int {
        val longest = BLOCKS.maxOf { it.first.length } - 1
        for (k in minOf(longest, pending.length) downTo 1) {
            val tail = pending.substring(pending.length - k)
            if (BLOCKS.any { it.first.startsWith(tail) } || END_TOKENS.any { it.startsWith(tail) }) return pending.length - k
        }
        return pending.length
    }

    private fun clean(sb: StringBuilder): String {
        var s = sb.toString()
        END_TOKENS.forEach { s = s.replace(it, "") }
        return s
    }

    private companion object {
        val BLOCKS = listOf("<think>" to "</think>", "<tool_call>" to "</tool_call>")
        val END_TOKENS = listOf("<|im_end|>", "<|endoftext|>")
    }
}
