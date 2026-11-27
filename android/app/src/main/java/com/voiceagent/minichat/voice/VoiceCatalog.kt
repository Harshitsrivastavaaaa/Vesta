package com.voiceagent.minichat.voice

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice

/** A text-to-speech voice the user can pick, described in plain words. */
data class VoiceOption(
    val id: String,          // the engine's voice name, e.g. "en-gb-x-gba-local"
    val lang: String,        // "en" or "hi"
    val accent: String,      // "British", "American", …, or "Hindi"
    val label: String,       // "Female 1", "Male 2", or "Voice 3" when the gender is unknown
    val female: Boolean?,
    val natural: Boolean,    // the engine rates it high quality
    val online: Boolean,     // needs internet to speak
)

/** An installed text-to-speech app, e.g. "Speech Services by Google" or "Samsung text-to-speech". */
data class EngineOption(val pkg: String, val label: String)

/**
 * Turns the phone's raw voice list into tidy choices: English and Hindi, installed only,
 * grouped by accent, labeled by gender where the voice name gives it away.
 */
object VoiceCatalog {
    const val GOOGLE_ENGINE = "com.google.android.tts"

    private val accents = linkedMapOf(
        "GB" to "British", "US" to "American", "AU" to "Australian", "IN" to "Indian",
        "IE" to "Irish", "ZA" to "South African", "NG" to "Nigerian",
    )

    // Google's voice names don't say the gender ("en-gb-x-gba-local"); these codes are known.
    private val googleFemale = setOf(
        "gba", "gbc", "gbg", "iob", "iog", "sfg", "tpc", "tpf", "aua", "auc", "ena", "enc", "ene",
        "hia", "hic",                    // Hindi
    )
    private val googleMale = setOf("gbb", "gbd", "rjs", "iol", "iom", "tpd", "aub", "aud", "end", "hid", "hie")

    fun gender(name: String): Boolean? {
        val n = name.lowercase()
        Regex("smt([fm])\\d").find(n)?.let { return it.groupValues[1] == "f" }      // Samsung: en-GB-SMTf00
        Regex("-x-([a-z]{3})").find(n)?.let {
            val code = it.groupValues[1]
            if (code in googleFemale) return true
            if (code in googleMale) return false
        }
        if ("female" in n) return true
        if (Regex("(^|[^e])male").containsMatchIn(n)) return false
        return null
    }

    private fun accentOf(v: Voice): String = when (v.locale.language) {
        "hi" -> "Hindi"
        else -> accents[v.locale.country.uppercase()] ?: v.locale.displayCountry.ifEmpty { "Other" }
    }

    private fun accentRank(accent: String): Int = when (accent) {
        "Hindi" -> 50
        else -> accents.values.indexOf(accent).let { if (it < 0) 99 else it }
    }

    fun build(voices: Set<Voice>?): List<VoiceOption> {
        val usable = voices.orEmpty().filter { v ->
            v.locale.language in setOf("en", "hi") &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
        }
        // Google lists many voices twice (on-device and online); keep the on-device copy.
        val deduped = usable
            .groupBy { it.name.removeSuffix("-local").removeSuffix("-network") }
            .map { (_, copies) -> copies.minByOrNull { if (it.isNetworkConnectionRequired) 1 else 0 }!! }

        val out = mutableListOf<VoiceOption>()
        for ((accent, list) in deduped.groupBy(::accentOf).entries.sortedBy { accentRank(it.key) }) {
            var f = 0
            var m = 0
            var o = 0
            list.sortedWith(
                compareBy<Voice>({ it.isNetworkConnectionRequired }, { gender(it.name) != true }, { gender(it.name) == null }, { it.name }),
            ).forEach { v ->
                val g = gender(v.name)
                val label = when (g) {
                    true -> "Female ${++f}"
                    false -> "Male ${++m}"
                    null -> "Voice ${++o}"
                }
                out += VoiceOption(
                    v.name, v.locale.language, accent, label, g,
                    v.quality >= Voice.QUALITY_HIGH, v.isNetworkConnectionRequired,
                )
            }
        }
        return out
    }

    /** A smooth British female voice if the phone has one, otherwise the closest thing. */
    fun bestEnglish(options: List<VoiceOption>): VoiceOption? {
        val en = options.filter { it.lang == "en" }
        return en.firstOrNull { it.accent == "British" && it.female == true && !it.online && it.natural }
            ?: en.firstOrNull { it.accent == "British" && it.female == true && !it.online }
            ?: en.firstOrNull { it.accent == "British" && !it.online }
            ?: en.firstOrNull { it.accent == "American" && it.female == true && !it.online }
            ?: en.firstOrNull { !it.online }
            ?: en.firstOrNull()
    }

    /** A natural female Hindi voice if the phone has one. */
    fun bestHindi(options: List<VoiceOption>): VoiceOption? {
        val hi = options.filter { it.lang == "hi" }
        return hi.firstOrNull { it.female == true && !it.online && it.natural }
            ?: hi.firstOrNull { it.female == true && !it.online }
            ?: hi.firstOrNull { !it.online }
            ?: hi.firstOrNull()
    }
}
