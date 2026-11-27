package com.voiceagent.minichat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceagent.minichat.AppLanguage
import com.voiceagent.minichat.BotState
import com.voiceagent.minichat.BrainKind
import com.voiceagent.minichat.model.OnDeviceBrain
import com.voiceagent.minichat.ChatUiState
import com.voiceagent.minichat.Message
import com.voiceagent.minichat.Role
import kotlinx.coroutines.delay

private val MiniSuggestions = listOf("hi", "how are you", "tell me a joke", "what is 3 plus 4", "my name is Sam", "tell me a fact")
private val SmartSuggestions = listOf(
    "What's the weather in Delhi?", "Latest news in India", "Price of gold today",
    "Who won the last IPL?", "Explain black holes simply", "Give me a quick dinner idea",
)
private val HindiSuggestions = listOf(
    "दिल्ली का मौसम कैसा है?", "आज की ताज़ा खबरें", "सोने का भाव आज",
    "भारत के प्रधानमंत्री कौन हैं?", "मुझे एक मज़ेदार तथ्य बताओ",
)
private val TailWidth = 6.dp

/** The full transcript (iMessage style) with the keyboard input, shown in a sheet. */
@Composable
fun ConversationContent(
    state: ChatUiState,
    input: String,
    onInputChange: (String) -> Unit,
    canSend: Boolean,
    onSend: () -> Unit,
    onPick: (String) -> Unit,
    onMic: () -> Unit,
    onStopListening: () -> Unit,
    onCancelListening: () -> Unit,
    autoFocus: Boolean,
    modifier: Modifier = Modifier,
) {
    val ios = LocalIos.current
    val listState = rememberLazyListState()
    val lastText = state.messages.lastOrNull()?.text
    LaunchedEffect(state.messages.size, lastText) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.size)
    }

    Column(modifier.fillMaxWidth().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                EmptyChat(
                    suggestions = when {
                        state.brain == BrainKind.Mini -> MiniSuggestions
                        state.language == AppLanguage.Hindi -> HindiSuggestions
                        else -> SmartSuggestions
                    },
                    enabled = canSend, onPick = onPick,
                )
            } else {
                val lastUser = state.messages.indexOfLast { it.role == Role.User }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                ) {
                    item(key = "header") {
                        Text(
                            if (state.brain == BrainKind.Smart) "Vesta · ${OnDeviceBrain.DISPLAY_NAME} on this device + web"
                            else "Vesta · Mini brain, offline",
                            color = ios.secondaryLabel, fontSize = 11.sp,
                            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        )
                    }
                    itemsIndexed(state.messages, key = { _, m -> m.id }) { i, m ->
                        val next = state.messages.getOrNull(i + 1)
                        val prev = state.messages.getOrNull(i - 1)
                        Box(
                            Modifier
                                .animateItem()
                                .padding(top = if (prev == null || prev.role == m.role) 2.dp else 10.dp),
                        ) {
                            MessageRow(m, tail = next == null || next.role != m.role, delivered = i == lastUser)
                        }
                    }
                }
            }
        }
        InputBar(
            value = input,
            onValueChange = onInputChange,
            enabled = canSend,
            busy = state.botState == BotState.Thinking || state.botState == BotState.Speaking,
            listening = state.botState == BotState.Listening,
            partial = state.partial,
            level = state.micLevel,
            onSend = onSend,
            onMic = onMic,
            onStopListening = onStopListening,
            onCancelListening = onCancelListening,
            autoFocus = autoFocus,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChat(suggestions: List<String>, enabled: Boolean, onPick: (String) -> Unit) {
    val ios = LocalIos.current
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("No messages yet", color = ios.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.size(6.dp))
        Text(
            "Pick something to say, type below, or tap the mic.",
            color = ios.secondaryLabel, fontSize = 15.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(22.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEachIndexed { i, s ->
                // chips float in one after another
                val anim = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(150L + i * 60L)
                    anim.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow))
                }
                Box(Modifier.graphicsLayer {
                    alpha = anim.value
                    translationY = (1f - anim.value) * 20.dp.toPx()
                }) {
                    Capsule(s, onClick = { onPick(s) }, enabled = enabled)
                }
            }
        }
    }
}

@Composable
private fun Capsule(text: String, onClick: () -> Unit, enabled: Boolean) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.5f), label = "cap")
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) (if (pressed) 0.6f else 1f) else 0.4f }
            .clip(RoundedCornerShape(50))
            .background(ios.fill)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, color = ios.blue, fontSize = 15.sp)
    }
}

// ------------------------------------------------------------------ messages

/** An iMessage bubble: rounded rectangle with a curled tail at the bottom corner. */
private class BubbleShape(private val isUser: Boolean, private val tail: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val tw = with(density) { TailWidth.toPx() }
        val r = with(density) { 18.dp.toPx() }.coerceAtMost(size.height / 2)
        val w = size.width
        val h = size.height
        // drawn for the user's side (tail on the right), then mirrored for Mini
        fun x(v: Float) = if (isUser) v else w - v
        val body = Path().apply {
            addRoundRect(RoundRect(if (isUser) 0f else tw, 0f, if (isUser) w - tw else w, h, r, r))
        }
        if (!tail) return Outline.Generic(body)
        val bx = w - tw
        val tailPath = Path().apply {
            moveTo(x(bx - 10f), h - r)
            lineTo(x(bx), h - r)
            lineTo(x(bx), h - r * 0.6f)
            quadraticTo(x(bx + tw * 0.2f), h - 1f, x(w), h)
            quadraticTo(x(bx - tw * 1.5f), h + 1f, x(bx - r), h - 2f)
            lineTo(x(bx - r), h - r)
            close()
        }
        val out = Path()
        out.op(body, tailPath, PathOperation.Union)
        return Outline.Generic(out)
    }
}

@Composable
private fun MessageRow(m: Message, tail: Boolean, delivered: Boolean) {
    val ios = LocalIos.current
    // bubbles spring up from their tail corner
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)) }
    val isUser = m.role == Role.User

    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 24.dp.toPx()
                val s = 0.9f + 0.1f * appear.value
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(if (isUser) 1f else 0f, 1f)
            },
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Box(
            Modifier
                .widthIn(max = 300.dp)
                .clip(BubbleShape(isUser, tail))
                .background(if (isUser) ios.blue else ios.bubbleBot)
                .padding(
                    start = if (isUser) 13.dp else 13.dp + TailWidth,
                    end = if (isUser) 13.dp + TailWidth else 13.dp,
                    top = 8.dp, bottom = 8.dp,
                ),
        ) {
            if (m.streaming && m.text.isEmpty()) {
                TypingDots(Modifier.padding(vertical = 6.dp, horizontal = 2.dp), color = ios.secondaryLabel)
            } else {
                val caret by rememberInfiniteTransition(label = "caret").animateFloat(
                    1f, 0f, infiniteRepeatable(tween(530, easing = LinearEasing), RepeatMode.Reverse), label = "c",
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        m.text, color = if (isUser) Color.White else ios.label,
                        fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (m.streaming) {
                        Box(
                            Modifier
                                .padding(start = 2.dp, bottom = 3.dp)
                                .size(width = 2.dp, height = 17.dp)
                                .graphicsLayer { alpha = caret }
                                .background(ios.blue),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(visible = isUser && delivered, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Text(
                "Delivered", color = ios.secondaryLabel, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 3.dp, end = 4.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ input bar

@Composable
private fun InputBar(
    value: String, onValueChange: (String) -> Unit, enabled: Boolean, busy: Boolean,
    listening: Boolean, partial: String, level: Float,
    onSend: () -> Unit, onMic: () -> Unit, onStopListening: () -> Unit, onCancelListening: () -> Unit,
    autoFocus: Boolean,
) {
    val ios = LocalIos.current
    val canSend = enabled && value.isNotBlank()
    val shape = RoundedCornerShape(20.dp)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            delay(420)   // let the sheet finish sliding up first
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    Column(Modifier.fillMaxWidth().background(ios.bar).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(ios.hairline))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(shape)
                    .background(ios.field)
                    .border(1.dp, if (listening) ios.blue.copy(alpha = 0.6f + 0.4f * level) else ios.fieldBorder, shape)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
                    AnimatedContent(
                        targetState = listening,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "field",
                    ) { isListening ->
                        if (isListening) {
                            // live transcript over a voice waveform; tap to cancel
                            Column(Modifier.fillMaxWidth().clickable(onClick = onCancelListening)) {
                                Text(
                                    partial.ifEmpty { "Listening… tap to cancel" },
                                    color = if (partial.isEmpty()) ios.secondaryLabel else ios.label,
                                    fontSize = 17.sp, maxLines = 2,
                                )
                                Waveform(level, Modifier.padding(top = 4.dp).fillMaxWidth().height(20.dp))
                            }
                        } else {
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (value.isEmpty()) Text("Message", color = ios.tertiaryLabel, fontSize = 17.sp)
                                BasicTextField(
                                    value = value,
                                    onValueChange = onValueChange,
                                    textStyle = TextStyle(color = ios.label, fontSize = 17.sp),
                                    cursorBrush = SolidColor(ios.blue),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                )
                            }
                        }
                    }
                }
                // inside the field: mic when empty, blue send arrow once you type, red stop while listening
                val mode = when {
                    listening -> 2
                    value.isBlank() && !busy -> 1
                    else -> 0
                }
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { (scaleIn(spring(dampingRatio = 0.5f)) + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                    label = "action",
                ) { md ->
                    when (md) {
                        1 -> MicButton(enabled, onMic)
                        2 -> StopButton(level, onStopListening)
                        else -> SendButton(canSend, busy, onSend)
                    }
                }
            }
        }
    }
}

@Composable
private fun MicButton(enabled: Boolean, onClick: () -> Unit) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(30.dp)
            .graphicsLayer { alpha = if (!enabled) 0.35f else if (pressed) 0.4f else 1f }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) { micIcon(ios.secondaryLabel) }
    }
}

@Composable
private fun StopButton(level: Float, onClick: () -> Unit) {
    val ios = LocalIos.current
    val lv by animateFloatAsState(level, tween(100), label = "lv")
    Box(
        Modifier
            .size(30.dp)
            .graphicsLayer { val s = 1f + 0.15f * lv; scaleX = s; scaleY = s }
            .clip(CircleShape)
            .background(ios.red)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
    }
}

@Composable
private fun SendButton(canSend: Boolean, busy: Boolean, onClick: () -> Unit) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.85f else 1f, spring(dampingRatio = 0.45f), label = "send")
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "s",
    )
    Box(
        Modifier
            .size(30.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (canSend) ios.blue else if (busy) ios.fill else ios.fieldBorder)
            .clickable(interactionSource = interaction, indication = null, enabled = canSend, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            if (busy) {
                rotate(spin) { drawArc(ios.secondaryLabel, 0f, 260f, false, style = stroke) }
            } else {
                val w = size.width
                val h = size.height
                drawLine(Color.White, Offset(w / 2, h * 0.9f), Offset(w / 2, h * 0.12f), stroke.width, StrokeCap.Round)
                val head = Path().apply {
                    moveTo(w * 0.18f, h * 0.45f); lineTo(w / 2, h * 0.12f); lineTo(w * 0.82f, h * 0.45f)
                }
                drawPath(head, Color.White, style = stroke)
            }
        }
    }
}
