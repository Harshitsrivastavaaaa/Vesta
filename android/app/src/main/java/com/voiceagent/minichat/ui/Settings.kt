package com.voiceagent.minichat.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceagent.minichat.AppLanguage
import com.voiceagent.minichat.BotState
import com.voiceagent.minichat.BrainKind
import com.voiceagent.minichat.ChatUiState
import com.voiceagent.minichat.ModelStatus
import com.voiceagent.minichat.Role
import com.voiceagent.minichat.model.OnDeviceBrain
import kotlin.math.roundToInt

/** Everything that used to crowd the main screen, as an iOS Settings-style grouped list. */
@Composable
fun SettingsContent(
    state: ChatUiState,
    onToggleVoice: () -> Unit,
    onShowConversation: () -> Unit,
    onTypeMessage: () -> Unit,
    onNewChat: () -> Unit,
    onSelectBrain: (BrainKind) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenVoices: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val ios = LocalIos.current
    val idle = state.botState == BotState.Idle
    val count = state.messages.count { it.role == Role.User }
    val canSwitch = idle || state.botState == BotState.Error
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
    ) {
        // ---- About, at the top like iOS's Apple ID row
        Spacer(Modifier.height(12.dp))
        Group {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAbout)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Orb(state.botState, 58.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Vesta", color = ios.label, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("About this app and how it works", color = ios.secondaryLabel, fontSize = 14.sp)
                }
                Canvas(Modifier.size(width = 8.dp, height = 14.dp)) { chevronRightIcon(ios.tertiaryLabel) }
            }
        }

        SectionHeader("Brain")
        Group {
            SettingsRow(
                letter = "Q", iconBg = Color(0xFF5E5CE6), title = OnDeviceBrain.DISPLAY_NAME,
                value = when (state.modelStatus) {
                    ModelStatus.Missing -> "Not on phone"
                    ModelStatus.OnPhone -> "Tap to load"
                    ModelStatus.Loading -> "Loading…"
                    ModelStatus.Ready -> "Hindi · Web"
                    ModelStatus.Failed -> "Couldn't load"
                },
                trailing = { CheckMark(state.brain == BrainKind.Smart) },
                enabled = (canSwitch && state.modelStatus != ModelStatus.Missing) || state.brain == BrainKind.Smart,
                onClick = { onSelectBrain(BrainKind.Smart) },
            )
            RowDivider()
            SettingsRow(
                letter = "M", iconBg = Color(0xFFBF5AF2), title = "Mini",
                value = "${state.paramCount.ifEmpty { "0.8M" }} · made here",
                trailing = { CheckMark(state.brain == BrainKind.Mini) },
                enabled = canSwitch || state.brain == BrainKind.Mini,
                onClick = { onSelectBrain(BrainKind.Mini) },
            )
        }
        SectionFooter(
            if (state.modelStatus == ModelStatus.Failed) {
                "${OnDeviceBrain.DISPLAY_NAME} couldn't load: ${state.modelError ?: "unknown error"}. " +
                    "Tap it to try again. Until then Vesta uses Mini."
            } else if (state.modelStatus == ModelStatus.Missing) {
                "To use ${OnDeviceBrain.DISPLAY_NAME}, copy ${OnDeviceBrain.FILE_NAME} (${OnDeviceBrain.SIZE_LABEL}) into " +
                    "Android/data/com.voiceagent.minichat/files/models on this phone. Until then Vesta uses Mini, " +
                    "the tiny English-only model trained on your PC."
            } else {
                "${OnDeviceBrain.DISPLAY_NAME} runs on this phone, speaks Hindi and English, and looks things up on " +
                    "the internet by itself: web search, web pages, weather and news. Mini is the tiny English-only " +
                    "model trained from scratch on your PC, and works fully offline."
            },
        )

        SectionHeader("Language")
        Group {
            SettingsRow(
                letter = "A", iconBg = Color(0xFF007AFF), title = "English",
                trailing = { CheckMark(state.language == AppLanguage.English) },
                enabled = canSwitch || state.language == AppLanguage.English,
                onClick = { onSelectLanguage(AppLanguage.English) },
            )
            RowDivider()
            SettingsRow(
                letter = "अ", iconBg = Color(0xFFFF9500), title = "हिन्दी (Hindi)",
                trailing = { CheckMark(state.language == AppLanguage.Hindi) },
                enabled = canSwitch || state.language == AppLanguage.Hindi,
                onClick = { onSelectLanguage(AppLanguage.Hindi) },
            )
        }
        SectionFooter(
            "The language Vesta listens for and answers in. Hindi answers are read by a Hindi voice; " +
                "${OnDeviceBrain.DISPLAY_NAME} is needed for Hindi.",
        )

        SectionHeader("Conversation")
        Group {
            SettingsRow(
                icon = { chatBubbleIcon(Color.White) }, iconBg = ios.blue, title = "Show conversation",
                value = if (count == 0) "Empty" else "$count ${if (count == 1) "message" else "messages"}",
                chevron = true, onClick = onShowConversation,
            )
            RowDivider()
            SettingsRow(
                icon = { keyboardIcon(Color.White) }, iconBg = ios.green, title = "Type a message",
                chevron = true, onClick = onTypeMessage,
            )
            RowDivider()
            SettingsRow(
                icon = { composeIcon(Color.White) }, iconBg = Color(0xFFFF9500), title = "New conversation",
                titleColor = ios.red, enabled = idle && state.messages.isNotEmpty(), onClick = onNewChat,
            )
        }

        SectionHeader("Voice")
        Group {
            SettingsRow(
                icon = { speakerIcon(Color.White, true) }, iconBg = Color(0xFFAF52DE), title = "Voice",
                value = state.voiceLabel, chevron = true, onClick = onOpenVoices,
            )
            RowDivider()
            SettingsRow(
                icon = { chatBubbleIcon(Color.White) }, iconBg = Color(0xFF34C759), title = "Speak replies aloud",
                trailing = { IosSwitch(state.voiceOn) { onToggleVoice() } },
            )
            RowDivider()
            SettingsRow(
                icon = { micIcon(Color.White) }, iconBg = Color(0xFFFF2D55), title = "Hands-free conversation",
                trailing = { IosSwitch(state.handsFree) { onToggleHandsFree() } },
            )
        }
        SectionFooter(
            "Hands-free: tap the orb once and just talk. Vesta listens again after every reply, and stops when " +
                "you tap the orb, say goodbye, or stay quiet. Speech recognition may use Google's servers unless " +
                "offline speech is installed.",
        )
    }
}

@Composable
internal fun CheckMark(visible: Boolean) {
    val ios = LocalIos.current
    val t by animateFloatAsState(if (visible) 1f else 0f, spring(dampingRatio = 0.5f), label = "check")
    Canvas(
        Modifier
            .padding(start = 10.dp)
            .size(width = 16.dp, height = 14.dp)
            .graphicsLayer { alpha = t; scaleX = 0.6f + 0.4f * t; scaleY = 0.6f + 0.4f * t },
    ) { checkIcon(ios.blue) }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text.uppercase(), color = LocalIos.current.secondaryLabel, fontSize = 13.sp, letterSpacing = 0.3.sp,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 7.dp),
    )
}

@Composable
internal fun SectionFooter(text: String) {
    Text(
        text, color = LocalIos.current.secondaryLabel, fontSize = 13.sp, lineHeight = 17.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
    )
}

@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LocalIos.current.groupedRow),
        content = content,
    )
}

@Composable
internal fun RowDivider() {
    Box(
        Modifier
            .padding(start = 57.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(LocalIos.current.hairline),
    )
}

@Composable
internal fun SettingsRow(
    icon: (DrawScope.() -> Unit)? = null,
    letter: String? = null,
    iconBg: Color,
    title: String,
    titleColor: Color = LocalIos.current.label,
    value: String? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // iOS rows turn gray while pressed instead of showing a ripple
            .background(if (pressed) ios.fill else Color.Transparent)
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
                else Modifier,
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(29.dp).clip(RoundedCornerShape(7.dp)).background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Canvas(Modifier.size(17.dp), onDraw = icon)
            if (letter != null) Text(letter, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Text(title, color = titleColor, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (value != null) Text(value, color = ios.secondaryLabel, fontSize = 17.sp)
        trailing?.invoke()
        if (chevron) {
            Canvas(Modifier.padding(start = 10.dp).size(width = 8.dp, height = 14.dp)) { chevronRightIcon(ios.tertiaryLabel) }
        }
    }
}

/** An iOS switch: green track, white knob that springs across. */
@Composable
fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val ios = LocalIos.current
    val t by animateFloatAsState(
        if (checked) 1f else 0f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow), label = "switch",
    )
    Box(
        Modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(RoundedCornerShape(50))
            .background(lerp(ios.switchOff, ios.green, t))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onCheckedChange(!checked) }
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset((20.dp.toPx() * t).roundToInt(), 0) }
                .size(27.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}
