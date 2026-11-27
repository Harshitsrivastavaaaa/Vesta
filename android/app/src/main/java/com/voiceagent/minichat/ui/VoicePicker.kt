package com.voiceagent.minichat.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceagent.minichat.ChatUiState
import com.voiceagent.minichat.voice.VoiceCatalog

/** Pick Vesta's voices (one English, one Hindi), speed and pitch, and which speech engine to use. */
@Composable
fun VoicePickerContent(
    state: ChatUiState,
    onSelectVoice: (String) -> Unit,
    onSelectEngine: (String) -> Unit,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onPreview: () -> Unit,
    onGetMoreVoices: () -> Unit,
) {
    val ios = LocalIos.current
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
    ) {
        // big "play sample" button
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            PlayButton(onPreview)
        }

        Header("Sound")
        Card {
            SliderRow("Speed", state.speechRate, 0.6f..1.4f, "Slower", "Faster", onRateChange, onPreview)
            Divider(16.dp)
            SliderRow("Pitch", state.pitch, 0.7f..1.3f, "Lower", "Higher", onPitchChange, onPreview)
        }

        if (state.engines.size > 1) {
            Header("Speech engine")
            Card {
                state.engines.forEachIndexed { i, e ->
                    if (i > 0) Divider(16.dp)
                    PickRow(
                        title = e.label,
                        detail = if (e.pkg == VoiceCatalog.GOOGLE_ENGINE) "Usually the most natural voices" else null,
                        selected = e.pkg == state.engine,
                        onClick = { onSelectEngine(e.pkg) },
                    )
                }
            }
        }

        if (state.voices.isEmpty()) {
            Header("Voices")
            Card {
                Text(
                    "No English voices are installed in this speech engine yet.",
                    color = ios.secondaryLabel, fontSize = 15.sp,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            for ((accent, list) in state.voices.groupBy { it.accent }) {
                Header(if (accent == "Hindi") "Hindi · हिन्दी" else "$accent English")
                Card {
                    list.forEachIndexed { i, v ->
                        if (i > 0) Divider(16.dp)
                        PickRow(
                            title = v.label,
                            detail = listOfNotNull(
                                if (v.natural) "Natural" else "Standard",
                                if (v.online) "needs internet" else "on-device",
                            ).joinToString(" · "),
                            selected = v.id == state.voiceId || v.id == state.hindiVoiceId,
                            onClick = { onSelectVoice(v.id) },
                        )
                    }
                }
            }
        }

        Header("More voices")
        Card {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onGetMoreVoices)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text("Download more voices", color = ios.blue, fontSize = 17.sp)
            }
        }
        Text(
            "Vesta reads English with your English voice and Hindi with your Hindi voice, switching by itself. " +
                "For the smoothest, most natural voices, pick \"Speech Services by Google\" above and download " +
                "\"English (United Kingdom)\" and \"Hindi (India)\". Tap a voice to hear it.",
            color = ios.secondaryLabel, fontSize = 13.sp, lineHeight = 17.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
        )
    }
}

@Composable
private fun PlayButton(onClick: () -> Unit) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.5f), label = "play")
    Row(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .background(ios.blue)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(Modifier.size(12.dp)) {
            val p = Path().apply {
                moveTo(size.width * 0.15f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.15f, size.height); close()
            }
            drawPath(p, Color.White)
        }
        Text("Play a sample", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SliderRow(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>, low: String, high: String,
    onChange: (Float) -> Unit, onDone: () -> Unit,
) {
    val ios = LocalIos.current
    // follow the finger locally; tell the app (and play a sample) when the finger lifts
    var local by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = ios.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text("%.2f×".format(local), color = ios.secondaryLabel, fontSize = 15.sp)
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local); onDone() },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = ios.blue,
                inactiveTrackColor = ios.switchOff,
            ),
        )
        Row {
            Text(low, color = ios.secondaryLabel, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(high, color = ios.secondaryLabel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PickRow(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    val ios = LocalIos.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val check by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.5f), label = "pick")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(if (pressed) ios.fill else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ios.label, fontSize = 17.sp)
            if (detail != null) Text(detail, color = ios.secondaryLabel, fontSize = 13.sp)
        }
        Canvas(
            Modifier
                .size(width = 16.dp, height = 14.dp)
                .graphicsLayer { alpha = check; scaleX = 0.6f + 0.4f * check; scaleY = 0.6f + 0.4f * check },
        ) { checkIcon(ios.blue) }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text.uppercase(), color = LocalIos.current.secondaryLabel, fontSize = 13.sp, letterSpacing = 0.3.sp,
        modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 7.dp),
    )
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LocalIos.current.groupedRow),
        content = content,
    )
}

@Composable
private fun Divider(start: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .padding(start = start)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(LocalIos.current.hairline),
    )
}
