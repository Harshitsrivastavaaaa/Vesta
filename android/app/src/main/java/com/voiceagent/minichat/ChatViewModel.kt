package com.voiceagent.minichat

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voiceagent.minichat.model.ChatEngine
import com.voiceagent.minichat.model.OnDeviceBrain
import com.voiceagent.minichat.model.TagFilter
import com.voiceagent.minichat.model.TinyGpt
import com.voiceagent.minichat.voice.EngineOption
import com.voiceagent.minichat.voice.VoiceCatalog
import com.voiceagent.minichat.voice.VoiceOption
import com.voiceagent.minichat.web.WebAccess
import com.voiceagent.minichat.web.WebLang
import com.voiceagent.minichat.web.WebToolSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

enum class Role { User, Bot }

data class Message(val id: Long, val role: Role, val text: String, val streaming: Boolean = false)

/** What the orb and status line show. */
enum class BotState { Loading, Idle, Listening, Thinking, Speaking, Error }

/** Which model answers: Mini (tiny, made here, English only) or the smart on-device model with web access. */
enum class BrainKind { Mini, Smart }

/** Where the smart model's file stands on this phone. */
enum class ModelStatus { Missing, OnPhone, Loading, Ready, Failed }

/** The language Mini listens for and answers in. */
enum class AppLanguage { English, Hindi }

data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val botState: BotState = BotState.Loading,
    /** Mini's size, e.g. "0.8M". */
    val paramCount: String = "",
    /** What speech recognition has heard so far while listening. */
    val partial: String = "",
    /** Microphone loudness, 0..1, for the waveform and orb. */
    val micLevel: Float = 0f,
    /** A short message shown at the top for a moment. */
    val notice: String? = null,
    /** What the assistant is doing online right now, e.g. "Searching the web…". */
    val activity: String? = null,
    val brain: BrainKind = BrainKind.Mini,
    val modelStatus: ModelStatus = ModelStatus.Missing,
    /** Why the smart model failed to load, if it did. */
    val modelError: String? = null,
    val language: AppLanguage = AppLanguage.English,
    // ---- voice ----
    val voiceOn: Boolean = true,
    val voices: List<VoiceOption> = emptyList(),
    /** The English voice and the Hindi voice; each sentence is read by the one matching its script. */
    val voiceId: String? = null,
    val hindiVoiceId: String? = null,
    val engines: List<EngineOption> = emptyList(),
    val engine: String? = null,
    val speechRate: Float = 0.95f,
    val pitch: Float = 1.0f,
    /** Keep listening after every reply, so the conversation flows without tapping. */
    val handsFree: Boolean = true,
    /** A hands-free conversation is going on right now. */
    val inSession: Boolean = false,
) {
    private fun labelOf(id: String?) = voices.firstOrNull { it.id == id }?.let { "${it.accent} · ${it.label}" }

    /** The voice for the current language, as shown in Settings. */
    val voiceLabel: String
        get() = (if (language == AppLanguage.Hindi) labelOf(hindiVoiceId) else labelOf(voiceId)) ?: "Default"
}

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private val prefs = app.getSharedPreferences("mini", Context.MODE_PRIVATE)
    private var mini: ChatEngine? = null
    private var smart: OnDeviceBrain? = null
    private var nextId = 0L
    @Volatile private var skipTyping = false
    private var warnedMiniHindi = false

    /** Mini's own internet access (search, pages, weather, news). No AI service, no API key. */
    private val web = WebAccess(
        language = { if (_state.value.language == AppLanguage.Hindi) WebLang.Hindi else WebLang.English },
        onActivity = { what -> _state.update { it.copy(activity = what) } },
    )

    // hands-free conversation
    private var session = false
    private var missedListens = 0

    /** The downloaded model lives in the app's own folder: Android/data/<app>/files/models. */
    private val modelFile: File
        get() = File(getApplication<Application>().getExternalFilesDir("models"), OnDeviceBrain.FILE_NAME)

    // ---- voice output: Android text-to-speech ----
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var requestedEngine: String? = null
    private var englishVoice: Voice? = null
    private var hindiVoice: Voice? = null
    private val pendingSpeech = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    // ---- voice input: Android speech recognition ----
    private var recognizer: SpeechRecognizer? = null
    private var noticeJob: Job? = null

    init {
        _state.update {
            it.copy(
                voiceOn = prefs.getBoolean("voice", true),
                speechRate = prefs.getFloat("rate", 0.95f),
                pitch = prefs.getFloat("pitch", 1.0f),
                handsFree = prefs.getBoolean("hands_free", true),
                language = if (prefs.getString("language", "en") == "hi") AppLanguage.Hindi else AppLanguage.English,
            )
        }
        refreshModels()

        viewModelScope.launch {
            try {
                val (e, params) = withContext(Dispatchers.IO) {
                    val assets = getApplication<Application>().assets
                    val bytes = assets.open("model.bin").use { it.readBytes() }
                    val json = JSONArray(assets.open("vocab.json").bufferedReader().use { it.readText() })
                    val vocab = List(json.length()) { json.getString(it) }
                    val params = (bytes.size - 32) / 4   // floats after the 32-byte header
                    ChatEngine(TinyGpt(ByteBuffer.wrap(bytes)), vocab) to params
                }
                mini = e
                _state.update { it.copy(paramCount = "%.1fM".format(params / 1e6)) }
            } catch (t: Throwable) {
                // Mini failing is only fatal if the smart model isn't there either
            }
            // The smart model is the default whenever its file is on the phone. (A new key: the old
            // "brain" setting from before Vesta could pin the app to Mini.)
            val wantSmart = prefs.getString(BRAIN_KEY, "smart") != "mini"
            if (wantSmart && modelFile.exists()) {
                loadSmart()
            } else {
                _state.update { it.copy(brain = BrainKind.Mini, botState = if (mini != null) BotState.Idle else BotState.Error) }
            }
        }

        initTts(prefs.getString("tts_engine", null))
    }

    // ---------------- brains ----------------

    /** Re-checks whether the smart model's file is on the phone (it can be copied over USB at any time). */
    fun refreshModels() {
        _state.update {
            val status = when {
                smart != null -> ModelStatus.Ready
                it.modelStatus == ModelStatus.Loading -> ModelStatus.Loading
                modelFile.exists() -> if (it.modelStatus == ModelStatus.Failed) ModelStatus.Failed else ModelStatus.OnPhone
                else -> ModelStatus.Missing
            }
            it.copy(modelStatus = status)
        }
    }

    fun selectBrain(kind: BrainKind) {
        val s = _state.value
        if (kind == s.brain || (s.botState != BotState.Idle && s.botState != BotState.Error)) return
        endConversation()
        when (kind) {
            BrainKind.Mini -> {
                smart?.close()      // give its memory back
                smart = null
                mini?.reset()
                prefs.edit().putString(BRAIN_KEY, "mini").apply()
                _state.update {
                    it.copy(
                        brain = BrainKind.Mini, messages = emptyList(),
                        botState = if (mini != null) BotState.Idle else BotState.Error,
                    )
                }
                refreshModels()
                showNotice("Mini brain is answering now (offline, English only)")
            }
            BrainKind.Smart -> {
                refreshModels()
                if (!modelFile.exists()) {
                    showNotice("${OnDeviceBrain.DISPLAY_NAME} isn't on this phone yet")
                    return
                }
                loadSmart()
            }
        }
    }

    private fun loadSmart() {
        _state.update {
            it.copy(brain = BrainKind.Smart, modelStatus = ModelStatus.Loading, botState = BotState.Loading, messages = emptyList())
        }
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val brain = withContext(Dispatchers.IO) {
                    OnDeviceBrain(
                        modelFile.absolutePath, app.cacheDir.absolutePath,
                        if (toolsAllowed) WebToolSet(web) else null, ::smartSystemPrompt,
                    )
                        .also { it.load() }
                }
                smart = brain
                prefs.edit().putString(BRAIN_KEY, "smart").apply()
                _state.update { it.copy(modelStatus = ModelStatus.Ready, botState = BotState.Idle, modelError = null) }
                showNotice("${OnDeviceBrain.DISPLAY_NAME} is ready, with internet access")
            } catch (t: Throwable) {
                // Keep the saved choice, so the next launch tries again; answer with Mini meanwhile.
                Log.e(TAG, "Couldn't load ${OnDeviceBrain.FILE_NAME}", t)
                smart = null
                val reason = t.message ?: t.javaClass.simpleName
                _state.update {
                    it.copy(
                        brain = BrainKind.Mini, modelStatus = ModelStatus.Failed, modelError = reason,
                        botState = if (mini != null) BotState.Idle else BotState.Error,
                    )
                }
                showNotice("${OnDeviceBrain.DISPLAY_NAME} couldn't load: $reason".take(90))
            }
        }
    }

    /**
     * Instructions for the smart model, rebuilt for every conversation (date, time, language).
     * Kept short on purpose: a phone CPU reads only a few tokens a second.
     */
    private fun smartSystemPrompt(): String {
        val now = SimpleDateFormat("EEE d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date())
        val languageRule = if (_state.value.language == AppLanguage.Hindi) "Always answer in Hindi (Devanagari)."
        else "Answer in the user's language."
        val tools = if (toolsAllowed) " Use your web tools for news, weather, prices and facts you aren't sure of." else ""
        return "You are Vesta, a voice assistant on the user's phone. Answer in 1-3 short spoken sentences, no lists " +
            "or links. Use the exact facts from any internet information in the message; if it doesn't answer the " +
            "question, say you couldn't find it. Never invent facts.$tools Now: $now. $languageRule"
    }

    /**
     * Phones with plenty of memory (6 GB+) are fast enough to let the model call web tools itself.
     * On smaller phones the tool definitions alone take about a minute to read, so the app looks
     * things up for the model instead (see [WebAccess.autoLookup]).
     */
    private val toolsAllowed: Boolean by lazy {
        val mem = android.app.ActivityManager.MemoryInfo()
        (getApplication<Application>().getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(mem)
        mem.totalMem >= 5_500_000_000L
    }

    /** Starts a fresh smart conversation in the background (reading the instructions takes a few seconds). */
    private var resetJob: Job? = null

    private fun resetSmart() {
        val brain = smart ?: return
        resetJob = viewModelScope.launch(Dispatchers.IO) { runCatching { brain.reset() } }
    }

    fun setLanguage(language: AppLanguage) {
        val s = _state.value
        if (language == s.language || (s.botState != BotState.Idle && s.botState != BotState.Error)) return
        endConversation()
        prefs.edit().putString("language", if (language == AppLanguage.Hindi) "hi" else "en").apply()
        _state.update { it.copy(language = language, messages = emptyList()) }
        resetSmart()            // new instructions in the new language
        mini?.reset()
        if (language == AppLanguage.Hindi) {
            showNotice(if (s.brain == BrainKind.Mini) "हिन्दी: switch the brain to ${OnDeviceBrain.DISPLAY_NAME}" else "भाषा: हिन्दी")
        } else {
            showNotice("Language: English")
        }
    }

    // ---------------- talking ----------------

    /**
     * Sends a message. [fromVoice] is true when it came from the microphone: in a hands-free
     * conversation Mini then starts listening again as soon as it has answered.
     */
    fun send(text: String, fromVoice: Boolean = false) {
        val msg = text.trim()
        val s = _state.value
        if (msg.isEmpty() || s.botState != BotState.Idle) return
        val useSmart = s.brain == BrainKind.Smart && smart != null
        if (!useSmart && mini == null) return
        if (!fromVoice) endConversation()   // typing ends a hands-free conversation
        if (!useSmart && s.language == AppLanguage.Hindi && !warnedMiniHindi) {
            warnedMiniHindi = true
            showNotice("Mini only knows English. Choose ${OnDeviceBrain.DISPLAY_NAME} for Hindi")
        }

        val botId = ++nextId
        _state.update {
            it.copy(
                messages = it.messages + Message(++nextId, Role.User, msg) +
                    Message(botId, Role.Bot, "", streaming = true),
                botState = BotState.Thinking,
            )
        }
        skipTyping = false
        viewModelScope.launch {
            if (useSmart) replyWithSmart(smart!!, msg, botId) else replyWithMini(mini!!, msg, botId)
            _state.update { it.copy(botState = BotState.Idle, activity = null) }
            if (fromVoice && session) {
                if (GOODBYE.containsMatchIn(msg)) {
                    endConversation()
                } else {
                    delay(450)   // let the speaker go quiet so the mic doesn't hear Mini
                    if (session && _state.value.botState == BotState.Idle) startListening()
                }
            }
        }
    }

    /** Mini answers in milliseconds, so its reply is typed out for effect while it's spoken. */
    private suspend fun replyWithMini(engine: ChatEngine, msg: String, botId: Long) {
        val started = System.currentTimeMillis()
        // Mini learned to call itself "Mini"; the assistant's name is now Vesta
        val reply = withContext(Dispatchers.Default) { engine.reply(msg) {} }.ifEmpty { "…" }.replace("Mini", "Vesta")
        // a short pause lets the "thinking" animation breathe
        delay((650 - (System.currentTimeMillis() - started)).coerceAtLeast(0))

        _state.update { it.copy(botState = BotState.Speaking) }
        val spoken = say(reply, "mini-$botId", flush = true)
        val shown = StringBuilder()
        for (ch in reply) {
            if (skipTyping) break      // tapped the orb: show the rest at once
            shown.append(ch)
            updateBot(botId, shown.toString(), streaming = true)
            // type a bit slower while talking so the text keeps pace with the voice
            delay(if (ch in ".!?,") 140 else if (spoken != null) 38 else 22)
        }
        updateBot(botId, reply, streaming = false)
        if (!skipTyping) spoken?.let { withTimeoutOrNull(30_000) { it.await() } }
    }

    /**
     * The smart model streams its answer as it generates, and each finished sentence is spoken
     * right away. Questions that clearly need fresh facts are looked up on the internet first;
     * the model can also search by itself through its tools while it answers.
     */
    private suspend fun replyWithSmart(brain: OnDeviceBrain, msg: String, botId: Long) {
        val filter = TagFilter()
        val raw = StringBuilder()
        val speaker = SentenceSpeaker("smart-$botId")
        try {
            val started = System.currentTimeMillis()
            val found = withContext(Dispatchers.IO) { runCatching { web.autoLookup(msg) }.getOrNull() }
            val prompt = if (found == null) msg else
                "$msg\n\n[Information found on the internet just now]\n$found\n[End of information]"
            resetJob?.join()   // a fresh conversation may still be reading its instructions
            _state.update { it.copy(activity = null) }
            Log.i(TAG, "web look-up ${if (found == null) "skipped" else "done"} in ${System.currentTimeMillis() - started} ms")
            withContext(Dispatchers.Default) {
                brain.reply(prompt).takeWhile { !skipTyping }.collect { piece ->
                    val clean = filter.feed(piece)
                    if (clean.isEmpty()) return@collect
                    raw.append(clean)
                    val shown = tidy(raw.toString())
                    if (shown.isEmpty()) return@collect
                    if (_state.value.botState == BotState.Thinking) {
                        _state.update { it.copy(botState = BotState.Speaking, activity = null) }
                        Log.i(TAG, "first words after ${System.currentTimeMillis() - started} ms")
                    }
                    updateBot(botId, shown, streaming = true)
                    speaker.add(clean)
                }
            }
            raw.append(filter.flush())
            Log.i(TAG, "answer done after ${System.currentTimeMillis() - started} ms, ${raw.length} chars")
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // most often the conversation outgrew the model's memory: start fresh
            Log.e(TAG, "Reply failed", t)
            runCatching { brain.reset() }
            showNotice("Started a fresh conversation")
        }
        if (skipTyping) brain.stop()
        updateBot(botId, tidy(raw.toString()).ifEmpty { "…" }, streaming = false)
        if (!skipTyping) {
            speaker.flush()
            speaker.lastSpoken?.let { withTimeoutOrNull(60_000) { it.await() } }
        }
    }

    /** Stop the reply: silence the voice and show the whole answer. In hands-free mode Mini then listens again. */
    fun interrupt() {
        val s = _state.value.botState
        if (s != BotState.Speaking && s != BotState.Thinking) return
        skipTyping = true
        smart?.stop()
        tts?.stop()
        finishAllSpeech()
    }

    /** Collects streamed text and speaks it one sentence at a time. */
    private inner class SentenceSpeaker(private val idPrefix: String) {
        private val buffer = StringBuilder()
        private var count = 0
        var lastSpoken: CompletableDeferred<Unit>? = null
            private set

        fun add(text: String) {
            buffer.append(text)
            while (true) {
                // "।" is the Hindi full stop
                val end = buffer.indexOfFirst { it == '.' || it == '!' || it == '?' || it == '\n' || it == '।' }
                if (end < 0) return
                val sentence = buffer.substring(0, end + 1)
                buffer.delete(0, end + 1)
                speak(sentence)
            }
        }

        fun flush() {
            if (buffer.isNotBlank()) speak(buffer.toString())
            buffer.clear()
        }

        private fun speak(sentence: String) {
            val clean = tidy(sentence).trim()
            if (clean.isEmpty()) return
            say(clean, "$idPrefix-${count++}", flush = false)?.let { lastSpoken = it }
        }
    }

    /** Clean up model text for showing and speaking: no leading blank lines, markdown symbols or links. */
    private fun tidy(text: String): String = text
        .replace("**", "").replace("__", "").replace("`", "")
        .replace(Regex("(?m)^#+\\s*"), "")
        .replace(Regex("https?://\\S+"), "")
        .trimStart()

    // ---------------- voice output ----------------

    private fun initTts(enginePkg: String?) {
        ttsReady = false
        tts?.shutdown()
        finishAllSpeech()
        requestedEngine = enginePkg
        val holder = arrayOfNulls<TextToSpeech>(1)
        holder[0] = TextToSpeech(getApplication<Application>(), { status -> onTtsReady(holder[0] ?: tts, status) }, enginePkg)
        tts = holder[0]
    }

    private fun onTtsReady(t: TextToSpeech?, status: Int) {
        if (t == null || t !== tts || status != TextToSpeech.SUCCESS) return
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { pendingSpeech.remove(utteranceId)?.complete(Unit) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { pendingSpeech.remove(utteranceId)?.complete(Unit) }
            override fun onError(utteranceId: String?, errorCode: Int) { pendingSpeech.remove(utteranceId)?.complete(Unit) }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { finishAllSpeech() }
        })

        val engines = runCatching { t.engines.map { EngineOption(it.name, it.label) } }.getOrDefault(emptyList())
        // First run: Google's engine usually has the most natural voices (and Hindi ones), so prefer it.
        if (requestedEngine == null && prefs.getString("tts_engine", null) == null &&
            engines.any { it.pkg == VoiceCatalog.GOOGLE_ENGINE } && t.defaultEngine != VoiceCatalog.GOOGLE_ENGINE
        ) {
            prefs.edit().putString("tts_engine", VoiceCatalog.GOOGLE_ENGINE).apply()
            initTts(VoiceCatalog.GOOGLE_ENGINE)
            return
        }

        val options = runCatching { VoiceCatalog.build(t.voices) }.getOrDefault(emptyList())
        val english = options.firstOrNull { it.id == prefs.getString("voice_id", null) && it.lang == "en" }
            ?: VoiceCatalog.bestEnglish(options)
        val hindi = options.firstOrNull { it.id == prefs.getString("hindi_voice_id", null) && it.lang == "hi" }
            ?: VoiceCatalog.bestHindi(options)
        val all = runCatching { t.voices }.getOrNull().orEmpty()
        englishVoice = all.firstOrNull { it.name == english?.id }
        hindiVoice = all.firstOrNull { it.name == hindi?.id }
        englishVoice?.let { t.voice = it } ?: run { t.language = Locale.UK }
        t.setSpeechRate(_state.value.speechRate)
        t.setPitch(_state.value.pitch)
        ttsReady = true
        _state.update {
            it.copy(
                voices = options, voiceId = english?.id, hindiVoiceId = hindi?.id,
                engines = engines, engine = requestedEngine ?: t.defaultEngine,
            )
        }
    }

    /** Hindi (Devanagari) text is read by the Hindi voice, everything else by the English voice. */
    private fun useVoiceFor(t: TextToSpeech, text: String) {
        val hindi = text.any { it in 'ऀ'..'ॿ' }
        val v = if (hindi) hindiVoice else englishVoice
        when {
            v != null -> if (t.voice?.name != v.name) t.voice = v
            hindi -> t.language = Locale("hi", "IN")
            else -> t.language = Locale.UK
        }
    }

    fun selectVoice(id: String) {
        val t = tts ?: return
        val option = _state.value.voices.firstOrNull { it.id == id } ?: return
        val voice = runCatching { t.voices }.getOrNull()?.firstOrNull { it.name == id } ?: return
        if (option.lang == "hi") {
            hindiVoice = voice
            prefs.edit().putString("hindi_voice_id", id).apply()
            _state.update { it.copy(hindiVoiceId = id) }
            speakSample(hindi = true)
        } else {
            englishVoice = voice
            prefs.edit().putString("voice_id", id).apply()
            _state.update { it.copy(voiceId = id) }
            speakSample(hindi = false)
        }
    }

    fun selectEngine(pkg: String) {
        if (pkg == _state.value.engine) return
        prefs.edit().putString("tts_engine", pkg).remove("voice_id").remove("hindi_voice_id").apply()
        _state.update { it.copy(voices = emptyList(), voiceId = null, hindiVoiceId = null, engine = pkg) }
        initTts(pkg)
    }

    fun setSpeechRate(rate: Float) {
        prefs.edit().putFloat("rate", rate).apply()
        tts?.setSpeechRate(rate)
        _state.update { it.copy(speechRate = rate) }
    }

    fun setPitch(pitch: Float) {
        prefs.edit().putFloat("pitch", pitch).apply()
        tts?.setPitch(pitch)
        _state.update { it.copy(pitch = pitch) }
    }

    /** Plays a sample in the current language. */
    fun previewVoice() = speakSample(hindi = _state.value.language == AppLanguage.Hindi)

    private fun speakSample(hindi: Boolean) {
        val t = tts
        if (!ttsReady || t == null) {
            showNotice("The voice is still loading")
            return
        }
        val text = if (hindi) "नमस्ते, मैं वेस्टा हूँ। हम इसी तरह बात करेंगे।" else "Hi, I'm Vesta. This is how I'll sound when we talk."
        useVoiceFor(t, text)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview")
    }

    /** Opens the speech engine's own screen for downloading more voices (e.g. Hindi). */
    fun openVoiceDownloads() {
        val app = getApplication<Application>()
        val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        _state.value.engine?.let { intent.setPackage(it) }
        try {
            app.startActivity(intent)
        } catch (e: Exception) {
            try {
                app.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                showNotice("Open Settings › Text-to-speech to add voices")
            }
        }
    }

    /** Speaks [text]; the result completes when it has been spoken (null if voice is off). */
    private fun say(text: String, id: String, flush: Boolean): CompletableDeferred<Unit>? {
        val t = tts
        if (!_state.value.voiceOn || !ttsReady || t == null) return null
        useVoiceFor(t, text)
        val done = CompletableDeferred<Unit>()
        pendingSpeech[id] = done
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        if (t.speak(text, mode, null, id) != TextToSpeech.SUCCESS) {
            pendingSpeech.remove(id)
            return null
        }
        return done
    }

    private fun finishAllSpeech() {
        pendingSpeech.values.forEach { it.complete(Unit) }
        pendingSpeech.clear()
    }

    fun toggleVoice() {
        val on = !_state.value.voiceOn
        if (!on) {
            tts?.stop()
            finishAllSpeech()
        }
        prefs.edit().putBoolean("voice", on).apply()
        _state.update { it.copy(voiceOn = on) }
        showNotice(if (on) "Voice on" else "Voice off")
    }

    fun toggleHandsFree() {
        val on = !_state.value.handsFree
        prefs.edit().putBoolean("hands_free", on).apply()
        _state.update { it.copy(handsFree = on) }
        if (!on) endConversation()
        showNotice(if (on) "Hands-free on: Vesta keeps listening" else "Hands-free off: tap to talk each time")
    }

    // ---------------- listening ----------------

    /** Tap the orb: in hands-free mode this starts a whole back-and-forth conversation. */
    fun startConversation() {
        if (_state.value.botState != BotState.Idle) return
        session = _state.value.handsFree
        missedListens = 0
        _state.update { it.copy(inSession = session) }
        startListening()
    }

    /** Ends a hands-free conversation (and any listening in progress). */
    fun endConversation(notice: String? = null) {
        val wasListening = _state.value.botState == BotState.Listening
        session = false
        if (wasListening) recognizer?.cancel()
        _state.update { it.copy(inSession = false) }
        if (wasListening) endListening()
        notice?.let(::showNotice)
    }

    fun startListening() {
        if (_state.value.botState != BotState.Idle) return
        val app = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            endConversation("Speech recognition isn't available on this phone")
            return
        }
        tts?.stop()
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(app).also { recognizer = it }
        r.setRecognitionListener(listener)
        val tag = if (_state.value.language == AppLanguage.Hindi) "hi-IN" else "en-IN"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        _state.update { it.copy(botState = BotState.Listening, partial = "", micLevel = 0f) }
        r.startListening(intent)
    }

    /** Stop listening early; whatever was heard so far is sent. */
    fun stopListening() {
        recognizer?.stopListening()
    }

    fun cancelListening() {
        session = false
        recognizer?.cancel()
        _state.update { it.copy(inSession = false) }
        endListening()
    }

    private fun endListening() {
        _state.update {
            if (it.botState == BotState.Listening) it.copy(botState = BotState.Idle, partial = "", micLevel = 0f)
            else it.copy(partial = "", micLevel = 0f)
        }
    }

    /** Heard nothing: in a hands-free conversation try once more, then stop quietly. */
    private fun heardNothing() {
        if (!session) {
            showNotice("I didn't catch that")
            return
        }
        missedListens++
        if (missedListens >= 2) {
            endConversation("Paused. Tap the orb when you want to talk again")
        } else {
            viewModelScope.launch {
                delay(250)
                if (session && _state.value.botState == BotState.Idle) startListening()
            }
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onRmsChanged(rmsdB: Float) {
            // rmsdB is roughly -2 (silence) to 10 (loud)
            val level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.update { it.copy(micLevel = it.micLevel * 0.5f + level * 0.5f) }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank()) _state.update { it.copy(partial = text) }
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                ?: _state.value.partial
            endListening()
            if (text.isNotBlank()) {
                missedListens = 0
                send(text, fromVoice = true)
            } else {
                heardNothing()
            }
        }

        override fun onError(error: Int) {
            val heard = _state.value.partial
            endListening()
            when {
                heard.isNotBlank() -> {
                    missedListens = 0
                    send(heard, fromVoice = true)
                }
                error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> heardNothing()
                error == SpeechRecognizer.ERROR_CLIENT -> Unit   // we cancelled it ourselves
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> endConversation("Microphone permission is needed")
                error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    endConversation("Speech recognition needs internet on this phone")
                else -> endConversation("Couldn't listen (error $error)")
            }
        }
    }

    // ---------------- misc ----------------

    fun newChat() {
        if (_state.value.botState != BotState.Idle) return
        endConversation()
        tts?.stop()
        finishAllSpeech()
        mini?.reset()
        resetSmart()
        _state.update { it.copy(messages = emptyList()) }
    }

    fun showNotice(text: String) {
        noticeJob?.cancel()
        _state.update { it.copy(notice = text) }
        noticeJob = viewModelScope.launch {
            delay(2600)
            _state.update { it.copy(notice = null) }
        }
    }

    private fun updateBot(id: Long, text: String, streaming: Boolean) {
        _state.update { s ->
            s.copy(messages = s.messages.map { if (it.id == id) it.copy(text = text, streaming = streaming) else it })
        }
    }

    override fun onCleared() {
        recognizer?.destroy()
        tts?.shutdown()
        smart?.close()
    }

    private companion object {
        const val TAG = "Vesta"
        const val BRAIN_KEY = "brain_v2"

        /** Saying goodbye ends a hands-free conversation after Vesta answers. */
        val GOODBYE = Regex("\\b(bye|goodbye|good night|see you|stop listening|that's all)\\b|अलविदा|बाय|शुभ रात्रि|बस इतना ही", RegexOption.IGNORE_CASE)
    }
}
