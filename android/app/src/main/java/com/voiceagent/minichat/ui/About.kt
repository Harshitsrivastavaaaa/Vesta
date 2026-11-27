package com.voiceagent.minichat.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceagent.minichat.BrainKind
import com.voiceagent.minichat.ChatUiState
import com.voiceagent.minichat.model.OnDeviceBrain
import kotlinx.coroutines.delay

/** What Vesta is, how it works and how capable it is - with the real numbers. */
@Composable
fun AboutContent(state: ChatUiState) {
    val ios = LocalIos.current
    val context = LocalContext.current
    val info = remember { DeviceInfo.read(context) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // ---- hero
        Spacer(Modifier.height(4.dp))
        Orb(state.botState, 168.dp)
        Text("Vesta", color = ios.label, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
        Text("Version ${info.version}", color = ios.secondaryLabel, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            "A voice assistant whose AI runs entirely on your phone. It talks in English and Hindi, " +
                "and looks up live answers on the internet by itself.",
            color = ios.secondaryLabel, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(22.dp))

        // ---- headline numbers
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("800M", "parameters in its brain", 0, Modifier.weight(1f))
            StatTile("100%", "of the AI runs on your phone", 1, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("EN · हिं", "speaks English and Hindi", 2, Modifier.weight(1f))
            StatTile("Live", "web, news and weather", 3, Modifier.weight(1f))
        }

        Column(Modifier.fillMaxWidth()) {
            SectionHeader("The brain")
            Group {
                InfoRow("Model", OnDeviceBrain.DISPLAY_NAME)
                RowDivider(start = 16)
                InfoRow("Parameters", "800 million")
                RowDivider(start = 16)
                InfoRow("Architecture", "Hybrid: 18 Gated DeltaNet + 6 attention layers")
                RowDivider(start = 16)
                InfoRow("Compression", "Mixed 4/8-bit · ${OnDeviceBrain.SIZE_LABEL}")
                RowDivider(start = 16)
                InfoRow("Conversation memory", "4,096 tokens")
                RowDivider(start = 16)
                InfoRow("Runs with", "Google LiteRT-LM 0.20 on the phone's CPU")
            }
            SectionFooter(
                "No cloud AI: every word of every answer is computed on this device. Qwen3.5 was trained by " +
                    "Alibaba's Qwen team on trillions of words in many languages, Hindi included.",
            )

            SectionHeader("Internet")
            Group {
                InfoRow("Web search", "DuckDuckGo, Wikipedia")
                RowDivider(start = 16)
                InfoRow("Reads web pages", "Any public page")
                RowDivider(start = 16)
                InfoRow("Weather", "Open-Meteo, worldwide")
                RowDivider(start = 16)
                InfoRow("News", "Google News, English and Hindi")
            }
            SectionFooter(
                "Vesta decides by itself when to look something up. Questions about news, weather, prices, people " +
                    "and facts are also checked online automatically, so answers come from fresh sources. " +
                    "No accounts or API keys. Weather data by Open-Meteo.com (CC BY 4.0); search via DuckDuckGo " +
                    "and Wikipedia (CC BY-SA); headlines via Google News.",
            )

            SectionHeader("Mini, the home-made brain")
            Group {
                InfoRow("Parameters", "${state.paramCount.ifEmpty { "0.8M" }} (800 thousand)")
                RowDivider(start = 16)
                InfoRow("Trained", "From scratch, on a home PC")
                RowDivider(start = 16)
                InfoRow("Design", "Transformer with RoPE, SwiGLU, RMSNorm")
                RowDivider(start = 16)
                InfoRow("Engine", "Pure Kotlin, matches PyTorch to 0.00001")
            }
            SectionFooter("The same building blocks as Llama, Gemma and Qwen, a thousand times smaller. Fully offline, English only.")

            SectionHeader("Voice")
            Group {
                InfoRow("Listens", "English (India) and Hindi")
                RowDivider(start = 16)
                InfoRow("Speaks", "Natural British and Hindi voices")
                RowDivider(start = 16)
                InfoRow("Conversation", "Hands-free, back and forth")
            }

            SectionHeader("This device")
            Group {
                InfoRow("Phone", info.phone)
                RowDivider(start = 16)
                InfoRow("Android", info.android)
                RowDivider(start = 16)
                InfoRow("Memory", info.memory)
                RowDivider(start = 16)
                InfoRow("Answering now", if (state.brain == BrainKind.Smart) OnDeviceBrain.DISPLAY_NAME else "Mini")
            }
            SectionFooter("Built with Kotlin and Jetpack Compose. Design inspired by iOS: a living glass orb, a Siri-style glow, and app icons for light and dark mode.")
        }
    }
}

/** A big number with a caption; tiles float in one after another. */
@Composable
private fun StatTile(value: String, caption: String, index: Int, modifier: Modifier) {
    val ios = LocalIos.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L + index * 90L)
        appear.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow))
    }
    Column(
        modifier
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 18.dp.toPx()
            }
            .clip(RoundedCornerShape(16.dp))
            .background(ios.groupedRow)
            .border(0.5.dp, ios.hairline, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(
            value,
            style = TextStyle(
                brush = Brush.linearGradient(listOf(Color(0xFF22B8FF), Color(0xFF7C5CFF), Color(0xFFFF2D95))),
                fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
            ),
        )
        Text(caption, color = ios.secondaryLabel, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    val ios = LocalIos.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = ios.label, fontSize = 16.sp)
        Spacer(Modifier.width(16.dp))
        Text(value, color = ios.secondaryLabel, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun RowDivider(start: Int) {
    androidx.compose.foundation.layout.Box(
        Modifier
            .padding(start = start.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(LocalIos.current.hairline),
    )
}

/** Facts about the app and the phone it's running on. */
private data class DeviceInfo(val version: String, val phone: String, val android: String, val memory: String) {
    companion object {
        fun read(context: Context): DeviceInfo {
            val version = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull() ?: "?"
            val mem = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem)
            val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return DeviceInfo(
                version = version,
                phone = "$maker ${Build.MODEL}",
                android = "Android ${Build.VERSION.RELEASE}",
                memory = "%.1f GB RAM".format(mem.totalMem / 1_073_741_824.0),
            )
        }
    }
}
