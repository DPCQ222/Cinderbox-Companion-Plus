package com.sdvsync.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.SdvSyncThemeExtras

/**
 * Crisp Stardew wooden plank TopAppBar with carved wood grain and 3-layer chestnut beam.
 * Uses static drawWithCache (zero continuous 60Hz recomposition/redraw overhead).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StardewTopAppBar(title: String, navigationIcon: @Composable () -> Unit = {}, actions: @Composable () -> Unit = {}) {
    val borderColors = SdvSyncThemeExtras.colors

    Box(modifier = Modifier.fillMaxWidth()) {
        TopAppBar(
            title = {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            navigationIcon = navigationIcon,
            actions = { actions() },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                navigationIconContentColor = MaterialTheme.colorScheme.primary,
                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.drawWithCache {
                val px = 2.dp.toPx()
                val grainColor = borderColors.pixelBorderPlank.copy(alpha = 0.08f)
                val highlight = borderColors.pixelBorderHighlight
                val plank = borderColors.pixelBorderPlank
                val dark = borderColors.pixelBorderDark

                onDrawBehind {
                    drawRect(grainColor, Offset(0f, size.height * 0.35f), Size(size.width, px))
                    drawRect(grainColor, Offset(0f, size.height * 0.68f), Size(size.width, px))

                    drawRect(highlight, Offset(0f, size.height - 3 * px), Size(size.width, px))
                    drawRect(plank, Offset(0f, size.height - 2 * px), Size(size.width, px))
                    drawRect(dark, Offset(0f, size.height - px), Size(size.width, px))
                }
            }
        )
    }
}
