package com.voiceagent.minichat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * An iOS-style sheet: dimmed backdrop, rounded top corners, a springy slide-up, a title bar
 * with "Done", and a grabber. Drag the top area down (or tap outside) to close it.
 */
@Composable
fun IosSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    background: Color,
    fullHeight: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ios = LocalIos.current
    val dismiss by rememberUpdatedState(onDismiss)

    AnimatedVisibility(visible, enter = fadeIn(tween(250)), exit = fadeOut(tween(220))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (ios.dark) 0.55f else 0.3f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismiss() },
        )
    }
    AnimatedVisibility(
        visible,
        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) { it },
        exit = slideOutVertically(tween(240)) { it },
    ) {
        Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            var drag by remember { mutableFloatStateOf(0f) }
            val offset by animateFloatAsState(drag, spring(stiffness = Spring.StiffnessMedium), label = "sheetDrag")
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (fullHeight) Modifier.fillMaxHeight(0.95f) else Modifier)
                    .graphicsLayer { translationY = offset }
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(background)
                    // swallow taps so they don't reach the backdrop behind the sheet
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) {
                // grabber + title bar: drag down here to close
                Column(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = { if (drag > 110.dp.toPx()) dismiss() else drag = 0f },
                                onDragCancel = { drag = 0f },
                            ) { change, dy ->
                                change.consume()
                                drag = (drag + dy).coerceAtLeast(0f)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(width = 36.dp, height = 5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ios.tertiaryLabel),
                    )
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            title, color = ios.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        Text(
                            "Done", color = ios.blue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismiss() },
                        )
                    }
                }
                content()
            }
        }
    }
}
