package com.sdvsync.ui.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Ultra-lightweight GPU-only entrance animation for the first few visible list items.
 * Items beyond index 5 render immediately with zero delay or layout re-measurement so
 * scrolling long mod, museum, animal, or villager lists stays locked at 60fps.
 */
@Composable
fun StaggeredAnimatedItem(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (index >= 6) {
        Box(modifier = modifier) {
            content()
        }
        return
    }

    val progress = remember { Animatable(0f) }
    val slidePx = with(LocalDensity.current) { 10.dp.toPx() }

    LaunchedEffect(Unit) {
        if (index > 0) delay(index * 22L)
        progress.animateTo(1f, tween(durationMillis = 180, easing = EaseOutCubic))
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * slidePx
        }
    ) {
        content()
    }
}

@Composable
fun PulseOnChange(key: Any, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scale = remember { Animatable(1f) }

    LaunchedEffect(key) {
        scale.animateTo(1.12f, tween(90))
        scale.animateTo(1f, tween(130))
    }

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
    ) {
        content()
    }
}
