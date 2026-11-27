package com.voiceagent.minichat.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voiceagent.minichat.AppLanguage
import com.voiceagent.minichat.BotState
import com.voiceagent.minichat.BrainKind
import com.voiceagent.minichat.ChatUiState
import com.voiceagent.minichat.ChatViewModel
import com.voiceagent.minichat.Role
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class Panel { None, Conversation, Settings, Voices, About }

/**
 * Voice-first home: Vesta's orb fills the screen and is the only control. Tap it to talk.
 * Captions show what you said and Vesta's reply. Everything else lives in two sheets:
 * the conversation (swipe up) and settings (the ••• button).
 */
@Composable
fun ChatScreen(vm: ChatViewModel = viewModel()) {
    val ios = LocalIos.current
    val state by vm.state.collectAsStateWithLifecycle()
    var panel by rememberSaveable { mutableStateOf(Panel.None) }
    var focusInput by remember { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val canSend = state.botState == BotState.Idle

    fun send(text: String) {
        if (text.isBlank() || !canSend) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        vm.send(text)
        input = ""
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startConversation() else vm.showNotice("Allow the microphone to talk to Vesta")
    }

    /** Starts listening; with hands-free on, this begins a whole back-and-forth conversation. */
    fun startTalking() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) vm.startConversation() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun onOrbTap() {
        when (state.botState) {
            BotState.Idle -> if (state.inSession) vm.endConversation() else startTalking()
            // hands-free: tapping while listening ends the conversation; otherwise it sends what was heard
            BotState.Listening -> if (state.inSession) vm.endConversation() else vm.stopListening()
            BotState.Speaking, BotState.Thinking -> vm.interrupt()   // stop the reply (hands-free: then listen again)
            else -> Unit
        }
    }

    BackHandler(enabled = panel != Panel.None) {
        panel = if (panel == Panel.Voices || panel == Panel.About) Panel.Settings else Panel.None
    }

    // Keep the screen on while talking or while Vesta is busy: a hands-free conversation has no
    // touches, and the phone would otherwise go to sleep and cut it off.
    val view = LocalView.current
    val keepAwake = state.inSession || state.botState == BotState.Loading || state.botState == BotState.Listening ||
        state.botState == BotState.Thinking || state.botState == BotState.Speaking
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(ios.background)) {
        Home(
            state = state,
            onOrbTap = ::onOrbTap,
            onOpenConversation = { focusInput = false; panel = Panel.Conversation },
            onOpenSettings = { vm.refreshModels(); panel = Panel.Settings },
        )

        IosSheet(
            visible = panel == Panel.Conversation, onDismiss = { panel = Panel.None },
            title = "Conversation", background = ios.background, fullHeight = true,
        ) {
            ConversationContent(
                state = state,
                input = input,
                onInputChange = { input = it },
                canSend = canSend,
                onSend = { send(input) },
                onPick = ::send,
                onMic = ::startTalking,
                onStopListening = vm::stopListening,
                onCancelListening = vm::cancelListening,
                autoFocus = focusInput,
                modifier = Modifier.weight(1f),
            )
        }

        IosSheet(
            visible = panel == Panel.Settings, onDismiss = { panel = Panel.None },
            title = "Settings", background = ios.groupedBackground, fullHeight = false,
        ) {
            SettingsContent(
                state = state,
                onToggleVoice = vm::toggleVoice,
                onShowConversation = { focusInput = false; panel = Panel.Conversation },
                onTypeMessage = { focusInput = true; panel = Panel.Conversation },
                onNewChat = {
                    vm.newChat()
                    panel = Panel.None
                    vm.showNotice("Started a new conversation")
                },
                onSelectBrain = { kind ->
                    vm.selectBrain(kind)
                    if (kind != state.brain) panel = Panel.None   // back to the orb to watch it load
                },
                onSelectLanguage = vm::setLanguage,
                onOpenVoices = { panel = Panel.Voices },
                onToggleHandsFree = vm::toggleHandsFree,
                onOpenAbout = { panel = Panel.About },
            )
        }

        IosSheet(
            visible = panel == Panel.About, onDismiss = { panel = Panel.Settings },
            title = "About", background = ios.groupedBackground, fullHeight = true,
        ) {
            AboutContent(state)
        }

        IosSheet(
            visible = panel == Panel.Voices, onDismiss = { panel = Panel.Settings },
            title = "Voice", background = ios.groupedBackground, fullHeight = true,
        ) {
            VoicePickerContent(
                state = state,
                onSelectVoice = vm::selectVoice,
                onSelectEngine = vm::selectEngine,
                onRateChange = vm::setSpeechRate,
                onPitchChange = vm::setPitch,
                onPreview = vm::previewVoice,
                onGetMoreVoices = vm::openVoiceDownloads,
            )
        }

        // Siri-style glow around the screen while Vesta listens, thinks or speaks
        SiriGlow(
            visible = state.inSession || state.botState == BotState.Listening || state.botState == BotState.Thinking ||
                state.botState == BotState.Speaking,
            level = state.micLevel,
            modifier = Modifier.fillMaxSize(),
        )

        Notice(state.notice, Modifier.align(Alignment.TopCenter))
    }
}

// ------------------------------------------------------------------ home

@Composable
private fun Home(
    state: ChatUiState,
    onOrbTap: () -> Unit,
    onOpenConversation: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ios = LocalIos.current
    val openConversation by rememberUpdatedState(onOpenConversation)
    var dragged by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // swipe up anywhere to open the conversation
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged < -60.dp.toPx()) openConversation(); dragged = 0f },
                    onDragCancel = { dragged = 0f },
                ) { change, dy ->
                    change.consume()
                    dragged += dy
                }
            },
    ) {
        val orbSize = minOf(maxWidth * 1.05f, maxHeight * 0.58f)
        AmbientBackdrop(state.botState, state.micLevel, Modifier.fillMaxSize())

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // the only control besides the orb: a small settings button
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                RoundIconButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Canvas(Modifier.size(18.dp)) { ellipsisIcon(ios.label) }
                }
            }
            Spacer(Modifier.weight(0.8f))
            OrbButton(state, orbSize, onOrbTap)
            StatusLine(state)
            Caption(state, Modifier.fillMaxWidth().heightIn(min = 116.dp).padding(horizontal = 28.dp, vertical = 10.dp))
            Spacer(Modifier.weight(1f))
            SwipeHint(visible = state.botState == BotState.Idle, onClick = onOpenConversation)
        }
    }
}

@Composable
private fun OrbButton(state: ChatUiState, size: Dp, onTap: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.93f else 1f,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow), label = "orbPress",
    )
    Orb(
        state.botState, size,
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onTap),
        level = state.micLevel,
    )
}

@Composable
private fun StatusLine(state: ChatUiState) {
    val ios = LocalIos.current
    val qwen = state.brain == BrainKind.Smart
    val live = state.inSession
    val activity = state.activity
    val text = if (state.botState == BotState.Thinking && activity != null) activity else when (state.botState) {
        BotState.Loading -> if (qwen) "Loading Qwen3.5 · a few seconds" else "Waking up…"
        BotState.Idle -> when {
            live -> "Your turn…"
            state.handsFree -> "Tap the orb to start talking"
            else -> "Tap the orb to talk"
        }
        BotState.Listening -> if (live) "Listening · tap to end" else "Listening…"
        BotState.Thinking -> if (qwen || live) "Thinking · tap to stop" else "Thinking…"
        BotState.Speaking -> when {
            live -> "Speaking · tap to interrupt"
            state.voiceOn -> "Speaking · tap to stop"
            else -> "Replying · tap to skip"
        }
        BotState.Error -> "The model couldn't load"
    }
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            ((fadeIn(tween(260)) + slideInVertically { it / 2 }) togetherWith (fadeOut(tween(160)) + slideOutVertically { -it / 2 }))
                .using(SizeTransform(clip = false))   // don't cut the text off while its width changes
        },
        label = "status",
    ) { s ->
        Text(
            s.uppercase(), color = ios.secondaryLabel, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
        )
    }
}

/** What's on screen under the orb: the welcome, your words, or Vesta's reply (like subtitles). */
private data class CaptionModel(val key: String, val text: String, val kind: Int)  // 0 Mini, 1 you, 2 welcome

@Composable
private fun Caption(state: ChatUiState, modifier: Modifier) {
    val ios = LocalIos.current
    val lastBot = state.messages.lastOrNull { it.role == Role.Bot }
    val lastUser = state.messages.lastOrNull { it.role == Role.User }
    val model = when {
        state.botState == BotState.Listening -> CaptionModel("listening", state.partial, 1)
        state.botState == BotState.Thinking && lastUser != null -> CaptionModel("you${lastUser.id}", lastUser.text, 1)
        lastBot != null && lastBot.text.isNotEmpty() -> CaptionModel("mini${lastBot.id}", lastBot.text, 0)
        state.messages.isEmpty() -> CaptionModel(
            "welcome-${state.brain}-${state.language}",
            if (state.language == AppLanguage.Hindi) "नमस्ते, मैं वेस्टा हूँ" else "Hi, I'm Vesta",
            2,
        )
        else -> CaptionModel("blank", "", 0)
    }
    AnimatedContent(
        targetState = model,
        modifier = modifier,
        contentKey = { it.key },          // only animate when the caption changes, not on every typed letter
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            ((fadeIn(tween(380)) + slideInVertically(spring(dampingRatio = 0.8f)) { it / 5 }) togetherWith
                (fadeOut(tween(180)) + slideOutVertically { -it / 6 }))
                .using(SizeTransform(clip = false))
        },
        label = "caption",
    ) { m ->
        when (m.kind) {
            2 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(m.text, color = ios.label, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                Spacer(Modifier.size(6.dp))
                Text(
                    when {
                        state.brain == BrainKind.Mini ->
                            "Running Mini, a tiny ${state.paramCount} model trained from scratch, fully offline."
                        state.language == AppLanguage.Hindi ->
                            "आपकी अपनी सहायक, जो इसी फ़ोन पर चलती है और इंटरनेट से ताज़ा जानकारी लाती है।"
                        else -> "Your assistant, running on this phone, with live answers from the internet."
                    },
                    color = ios.secondaryLabel, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                )
            }
            1 -> Text(
                if (m.text.isEmpty()) "" else "“${m.text}”",
                color = ios.secondaryLabel, fontSize = 20.sp, lineHeight = 26.sp, fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            else -> Text(
                m.text, color = ios.label, fontSize = 23.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium,
                letterSpacing = (-0.3).sp, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SwipeHint(visible: Boolean, onClick: () -> Unit) {
    val ios = LocalIos.current
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(400), label = "hint")
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b",
    )
    Column(
        Modifier
            .padding(bottom = 8.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(50))
            .clickable(enabled = visible, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(width = 20.dp, height = 9.dp).graphicsLayer { translationY = -bob * 4.dp.toPx() }) {
            chevronUpIcon(ios.tertiaryLabel)
        }
        Spacer(Modifier.size(4.dp))
        Text("Swipe up for chat & keyboard", color = ios.secondaryLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RoundIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.5f), label = "btn")
    Box(
        modifier
            .size(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(ios.fill)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Soft colored light behind the orb that drifts and brightens when Vesta is active. */
@Composable
private fun AmbientBackdrop(botState: BotState, level: Float, modifier: Modifier) {
    val ios = LocalIos.current
    val energy by animateFloatAsState(
        when (botState) {
            BotState.Thinking -> 1f
            BotState.Speaking -> 0.85f
            BotState.Listening -> 0.6f + 0.4f * level
            else -> 0.3f
        },
        tween(700), label = "ambient",
    )
    val t by rememberInfiniteTransition(label = "ambientT").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(18_000, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2, h * 0.43f)
        val base = if (ios.dark) 0.34f else 0.14f
        val reach = size.maxDimension * 0.55f
        fun glow(color: Color, dx: Float, dy: Float, radius: Float, alpha: Float) {
            val p = Offset(c.x + dx, c.y + dy)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha.coerceIn(0f, 1f)), Color.Transparent), p, radius), radius, p)
        }
        glow(Color(0xFF6A5CFF), cos(t) * w * 0.08f, sin(t) * h * 0.03f, reach, base * (0.7f + 0.6f * energy))
        glow(Color(0xFF22E1FF), -sin(t) * w * 0.18f, cos(t) * h * 0.05f - h * 0.08f, reach * 0.7f, base * 0.6f * (0.5f + 0.9f * energy))
        glow(Color(0xFFFF2D95), sin(t * 1.3f) * w * 0.15f, h * 0.1f + cos(t) * h * 0.04f, reach * 0.65f, base * 0.5f * (0.4f + energy))
    }
}

@Composable
private fun Notice(notice: String?, modifier: Modifier) {
    val ios = LocalIos.current
    AnimatedVisibility(
        visible = notice != null,
        enter = slideInVertically(spring(dampingRatio = 0.7f)) { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier.statusBarsPadding().padding(top = 8.dp),
    ) {
        var last by remember { mutableStateOf("") }
        notice?.let { last = it }
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(if (ios.dark) Color(0xF22C2C2E) else Color(0xF2FFFFFF))
                .border(0.5.dp, ios.hairline, RoundedCornerShape(50))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) { Text(last, color = ios.label, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    }
}
