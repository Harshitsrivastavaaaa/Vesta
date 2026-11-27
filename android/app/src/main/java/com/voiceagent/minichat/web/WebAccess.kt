package com.voiceagent.minichat.web

import android.util.Log
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import org.json.JSONObject
import org.jsoup.Connection
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.roundToInt

/** The language Vesta is talking in, which also decides the language of news and Wikipedia results. */
enum class WebLang { English, Hindi }

/** One web search hit. */
data class WebResult(val title: String, val snippet: String, val url: String)

/**
 * Vesta's own connection to the internet. No AI service and no API key: it asks public sites
 * directly - DuckDuckGo for web search (Wikipedia when that fails), Open-Meteo for weather,
 * Google News for headlines - and reads ordinary web pages.
 *
 * Every call blocks on the network, so call it off the main thread. Results are short plain text
 * so they fit in the on-device model's memory. [onActivity] reports what it's doing for the UI.
 */
class WebAccess(
    private val language: () -> WebLang,
    private val onActivity: (String) -> Unit = {},
) {
    // ------------------------------------------------------------------ the four abilities

    /** Searches the web and returns the top hits as numbered lines (kept short: the phone reads slowly). */
    fun search(query: String, max: Int = 3): String {
        onActivity("Searching the web…")
        val hits = runCatching { duckDuckGo(query, max) }
            .onFailure { Log.w(TAG, "DuckDuckGo search failed", it) }.getOrDefault(emptyList())
            .ifEmpty {
                runCatching { wikipedia(query, max) }
                    .onFailure { Log.w(TAG, "Wikipedia search failed", it) }.getOrDefault(emptyList())
            }
        Log.i(TAG, "search '$query': ${hits.size} results")
        if (hits.isEmpty()) return "Nothing was found on the web for: $query"
        return hits.mapIndexed { i, h -> "${i + 1}. ${h.title}: ${h.snippet.take(180)} [${host(h.url)}]" }.joinToString("\n")
    }

    /** Opens a web page and returns its main text (the first ~1,500 characters). */
    fun readPage(url: String): String {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return "That is not a web link."
        onActivity("Reading ${host(url)}…")
        return runCatching {
            val doc = connect(url).get()
            doc.select("script, style, noscript, nav, header, footer, aside, form, svg, iframe, button").remove()
            val main = doc.selectFirst("article") ?: doc.selectFirst("main") ?: doc.body()
            val text = main.text().replace(Regex("\\s+"), " ").trim()
            if (text.isEmpty()) "The page had no readable text." else "${doc.title()}: ${text.take(1500)}"
        }.getOrElse { "Couldn't open that page." }
    }

    /** Current weather and a two-day forecast for a city, from Open-Meteo. */
    fun weather(city: String): String {
        onActivity("Checking the weather…")
        return runCatching {
            val geo = JSONObject(fetchText("https://geocoding-api.open-meteo.com/v1/search?name=${enc(city.trim())}&count=1&language=en&format=json"))
            val place = geo.optJSONArray("results")?.optJSONObject(0) ?: return "I couldn't find a place called $city."
            val name = listOf(place.optString("name"), place.optString("admin1"), place.optString("country"))
                .filter { it.isNotBlank() }.distinct().joinToString(", ")
            val f = JSONObject(fetchText(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.getDouble("latitude")}&longitude=${place.getDouble("longitude")}" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&timezone=auto&forecast_days=2",
            ))
            val now = f.getJSONObject("current")
            val daily = f.getJSONObject("daily")
            fun day(i: Int) = "${describe(daily.getJSONArray("weather_code").optInt(i))}, " +
                "${daily.getJSONArray("temperature_2m_min").optDouble(i).roundToInt()} to " +
                "${daily.getJSONArray("temperature_2m_max").optDouble(i).roundToInt()} °C, " +
                "${daily.getJSONArray("precipitation_probability_max").optInt(i)}% chance of rain"
            "$name. Now ${now.getDouble("temperature_2m").roundToInt()} °C " +
                "(feels like ${now.getDouble("apparent_temperature").roundToInt()} °C), ${describe(now.optInt("weather_code"))}, " +
                "humidity ${now.optInt("relative_humidity_2m")}%, wind ${now.optDouble("wind_speed_10m").roundToInt()} km/h. " +
                "Today: ${day(0)}. Tomorrow: ${day(1)}."
        }.getOrElse { "I couldn't get the weather right now." }
    }

    /** The latest headlines from Google News, about [topic] or in general, in English or Hindi. */
    fun news(topic: String): String {
        onActivity("Getting the latest news…")
        val region = if (language() == WebLang.Hindi) "hl=hi&gl=IN&ceid=IN:hi" else "hl=en-IN&gl=IN&ceid=IN:en"
        val url = if (topic.isBlank()) "https://news.google.com/rss?$region"
        else "https://news.google.com/rss/search?q=${enc(topic.trim())}&$region"
        return runCatching {
            val xml = Jsoup.parse(fetchText(url), "", Parser.xmlParser())
            val items = xml.select("item").take(6).map { item ->
                val title = item.selectFirst("title")?.text().orEmpty()
                val date = item.selectFirst("pubDate")?.text().orEmpty().take(16)   // "Thu, 27 Nov 2026"
                "• $title ($date)"
            }
            if (items.isEmpty()) "No news was found." else items.joinToString("\n")
        }.getOrElse { "I couldn't get the news right now." }
    }

    // ------------------------------------------------------------------ automatic look-ups

    /**
     * For questions that clearly need fresh facts (news, weather in a city, who/what/when/price…),
     * looks them up before the model answers, so the answer is grounded even if the small model
     * doesn't think to search. Returns null for small talk and everything else.
     */
    fun autoLookup(question: String): String? {
        val q = question.trim()
        val lower = q.lowercase()
        if (q.length < 4 || SMALL_TALK.containsMatchIn(lower)) return null
        (WEATHER_EN.find(q) ?: WEATHER_HI.find(q))?.let { m ->
            return weather(m.groupValues[1].trim())
        }
        if (NEWS.containsMatchIn(lower)) return news(newsTopic(q))
        if (FACT.containsMatchIn(lower)) return search(q)
        return null
    }

    private fun newsTopic(q: String): String = q
        .replace(NEWS_WORDS, " ")
        .replace(Regex("[?.!,।]"), " ")
        .replace(Regex("\\s+"), " ").trim()

    // ------------------------------------------------------------------ sources

    private fun duckDuckGo(query: String, max: Int): List<WebResult> {
        val doc = connect("https://html.duckduckgo.com/html/?q=${enc(query)}&kl=in-en").get()
        return doc.select("div.result").asSequence()
            .filterNot { it.hasClass("result--ad") }
            .mapNotNull { r ->
                val a = r.selectFirst("a.result__a") ?: return@mapNotNull null
                WebResult(a.text(), r.selectFirst(".result__snippet")?.text().orEmpty().take(260), realLink(a.attr("href")))
            }
            .filter { it.title.isNotBlank() }
            .take(max)
            .toList()
    }

    private fun wikipedia(query: String, max: Int): List<WebResult> {
        val lang = if (language() == WebLang.Hindi) "hi" else "en"
        val json = JSONObject(fetchText(
            "https://$lang.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=${enc(query)}" +
                "&gsrlimit=$max&prop=extracts&exintro=1&explaintext=1&exsentences=3&format=json&formatversion=2",
        ))
        val pages = json.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until pages.length()).map { pages.getJSONObject(it) }
            .sortedBy { it.optInt("index") }
            .map { p ->
                val title = p.optString("title")
                WebResult(title, p.optString("extract").take(300), "https://$lang.wikipedia.org/wiki/${title.replace(' ', '_')}")
            }
    }

    /** DuckDuckGo links go through a redirect (`//duckduckgo.com/l/?uddg=<real link>`); unwrap it. */
    private fun realLink(href: String): String {
        val wrapped = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)
        return when {
            wrapped != null -> URLDecoder.decode(wrapped, "UTF-8")
            href.startsWith("//") -> "https:$href"
            else -> href
        }
    }

    private fun connect(url: String): Connection = Jsoup.connect(url)
        .userAgent(USER_AGENT)
        .header("Accept-Language", if (language() == WebLang.Hindi) "hi-IN,hi;q=0.9,en;q=0.8" else "en-IN,en;q=0.9")
        .timeout(12_000)
        .followRedirects(true)
        .ignoreContentType(true)
        .maxBodySize(3_000_000)

    private fun fetchText(url: String): String = connect(url).execute().body()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun host(url: String) = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull() ?: url

    /** WMO weather codes, as used by Open-Meteo. */
    private fun describe(code: Int) = when (code) {
        0 -> "clear sky"
        1 -> "mainly clear"
        2 -> "partly cloudy"
        3 -> "overcast"
        45, 48 -> "foggy"
        in 51..57 -> "drizzle"
        in 61..67 -> "rain"
        in 71..77 -> "snow"
        in 80..82 -> "rain showers"
        85, 86 -> "snow showers"
        in 95..99 -> "thunderstorm"
        else -> "mixed weather"
    }

    private companion object {
        const val TAG = "VestaWeb"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 11; SM-A205F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

        val SMALL_TALK = Regex(
            "^(hi|hii|hello|hey|yo|thanks|thank you|thx|bye|goodbye|good (morning|evening|night)|how are you|what'?s up|sup|namaste)\\b" +
                "|your name|who are you|what can you do|who made you|tell me a joke|नमस्ते|धन्यवाद|शुक्रिया|कैसे हो|कैसी हो|क्या हाल|" +
                "तुम्हारा नाम|आपका नाम|तुम कौन|आप कौन|चुटकुला",
        )
        val WEATHER_EN = Regex(
            "(?i)(?:weather|temperature|forecast|rain|raining)\\s+(?:like\\s+)?(?:in|at|of|for)\\s+([\\p{L} .'-]+?)\\s*(?:today|tomorrow|now|right now|this week)?\\s*[?.!]*$",
        )
        val WEATHER_HI = Regex("([\\p{L}\\p{M} ]+?)\\s+(?:का|में|के)\\s+(?:मौसम|तापमान)")
        val NEWS = Regex("\\b(news|headlines?)\\b|खबर|ख़बर|समाचार|न्यूज़|न्यूज")
        val NEWS_WORDS = Regex(
            "(?i)\\b(tell me|give me|what'?s|what is|the|latest|today'?s|top|news|headlines?|about|on|in|of)\\b|आज|की|के|का|ताज़ा|ताजा|खबरें|खबर|ख़बरें|ख़बर|समाचार|न्यूज़|न्यूज|बताओ|सुनाओ",
        )
        val FACT = Regex(
            "^(who|what|when|where|which|whom|whose|why|is|are|did|does|how (much|many|old|far|tall|long|big|fast|do|does|did|is|are|to))\\b" +
                "|\\b(price|cost|rate|score|won|winner|population|capital|president|prime minister|ceo|founder|meaning|definition|" +
                "current|latest|today|tomorrow|yesterday|this year|20\\d\\d)\\b" +
                "|कौन|कब|कहाँ|कहां|कितना|कितनी|कितने|किसने|कीमत|भाव|दाम|स्कोर|राजधानी|प्रधानमंत्री|मुख्यमंत्री|मतलब|क्या है|क्या होता|क्या होती",
        )
    }
}

/**
 * The same abilities offered to the on-device model as tools it can call by itself. LiteRT-LM
 * turns each function into a tool (`webSearch` becomes `web_search`) and runs it when the model asks.
 */
class WebToolSet(private val web: WebAccess) : ToolSet {
    @Tool(description = "Search the internet for current or factual information: news, people, places, prices, sports, events, or anything you are unsure about. Returns the top results.")
    fun webSearch(@ToolParam(description = "What to search for, in the user's language") query: String): String =
        web.search(query)

    @Tool(description = "Read the text of a web page, for example one of the search results, to get more detail.")
    fun readWebpage(@ToolParam(description = "The full link, starting with https://") url: String): String =
        web.readPage(url)

    @Tool(description = "Get the current weather and the forecast for today and tomorrow in a city.")
    fun getWeather(@ToolParam(description = "City name, for example Delhi or Mumbai") city: String): String =
        web.weather(city)

    @Tool(description = "Get the latest news headlines about a topic, or the top headlines when the topic is empty.")
    fun getNews(@ToolParam(description = "The topic, or an empty string for top headlines") topic: String): String =
        web.news(topic)
}
