package it.franco.canzoniere.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import it.franco.canzoniere.ui.theme.CanzoniereThemeTokens

@Composable
private fun rememberSkeletonPulseAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    return alpha
}

@Composable
fun SongListSkeleton(modifier: Modifier = Modifier) {
    val colors = CanzoniereThemeTokens.colors
    val pulseAlpha = rememberSkeletonPulseAlpha()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false
    ) {
        items(count = 8, key = { it }, contentType = { "skeleton_card" }) { idx ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
                border = BorderStroke(1.dp, colors.borderGlass),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .graphicsLayer { alpha = pulseAlpha },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.62f else 0.75f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.bgHover)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.bgHover)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.bgHover)
                        )
                        Box(
                            modifier = Modifier
                                .width(68.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.bgHover)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SongDetailSkeleton(modifier: Modifier = Modifier) {
    val colors = CanzoniereThemeTokens.colors
    val pulseAlpha = rememberSkeletonPulseAlpha()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .graphicsLayer { alpha = pulseAlpha },
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // RhythmBox placeholder
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
            border = BorderStroke(1.dp, colors.borderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .background(colors.bgSurface)
            )
        }

        // AudioBar placeholder
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
            border = BorderStroke(1.dp, colors.borderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(colors.bgSurface)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Lyric + chord line placeholders
        repeat(8) { idx ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.bgHover)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (idx % 3 == 0) 0.85f else if (idx % 2 == 0) 0.72f else 0.9f)
                        .height(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.bgHover)
                )
            }
        }
    }
}

@Composable
fun InlineLoadingIndicator(modifier: Modifier = Modifier) {
    val colors = CanzoniereThemeTokens.colors
    val pulseAlpha = rememberSkeletonPulseAlpha()

    Row(
        modifier = modifier.graphicsLayer { alpha = pulseAlpha },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
        }
    }
}
