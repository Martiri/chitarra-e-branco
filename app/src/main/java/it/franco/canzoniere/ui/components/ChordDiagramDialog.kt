package it.franco.canzoniere.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.canzoniere.ui.theme.CanzoniereThemeTokens
import it.franco.canzoniere.ui.theme.TabularNumberStyle
import it.franco.canzoniere.util.ChordDiagramProvider
import it.franco.canzoniere.util.ChordFingering

@Composable
fun ChordDiagramDialog(
    chordName: String,
    onDismiss: () -> Unit,
) {
    val colors = CanzoniereThemeTokens.colors
    val fingering = ChordDiagramProvider.getFingering(chordName)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Text(
                text = "Accordo: $chordName",
                fontWeight = FontWeight.Bold,
                color = colors.accent
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (fingering != null) {
                    GuitarFretboardCanvas(fingering = fingering)
                    Spacer(modifier = Modifier.height(10.dp))
                    val fretDesc = fingering.frets.joinToString("  ") {
                        when {
                            it < 0 -> "X"
                            it == 0 -> "0"
                            else -> it.toString()
                        }
                    }
                    Text(
                        text = "Corde (Mi-La-Re-Sol-Si-mi): $fretDesc",
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = colors.textMuted
                    )
                    if (fingering.startFret > 1) {
                        Text(
                            text = "Posizione dal ${fingering.startFret}° tasto",
                            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                            color = colors.accent
                        )
                    }
                } else {
                    Text(
                        text = "Diteggiatura personalizzata non in archivio per '$chordName'. Usa la nota base sul manico o il suggerimento capotasto.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Chiudi")
            }
        }
    )
}

@Composable
private fun GuitarFretboardCanvas(fingering: ChordFingering) {
    val colors = CanzoniereThemeTokens.colors
    val lineColor = colors.textPrimary.copy(alpha = 0.65f)
    val dotColor = colors.accent
    val onDotColor = colors.bgBase
    val mutedColor = colors.danger.copy(alpha = 0.85f)

    Canvas(
        modifier = Modifier
            .size(width = 210.dp, height = 220.dp)
            .padding(8.dp)
    ) {
        val topOffset = 28f
        val leftOffset = 26f
        val boardW = size.width - leftOffset - 16f
        val boardH = size.height - topOffset - 16f
        val numFrets = 5
        val stringGap = boardW / 5f
        val fretGap = boardH / numFrets

        // Draw nut (thick top bar if startFret == 1)
        val nutStroke = if (fingering.startFret == 1) 9f else 3f
        drawLine(
            color = lineColor,
            start = Offset(leftOffset, topOffset),
            end = Offset(leftOffset + boardW, topOffset),
            strokeWidth = nutStroke
        )

        // Draw frets
        for (f in 1..numFrets) {
            val y = topOffset + f * fretGap
            drawLine(
                color = lineColor,
                start = Offset(leftOffset, y),
                end = Offset(leftOffset + boardW, y),
                strokeWidth = 2.5f
            )
        }

        // Draw 6 strings
        for (s in 0..5) {
            val x = leftOffset + s * stringGap
            drawLine(
                color = lineColor,
                start = Offset(x, topOffset),
                end = Offset(x, topOffset + boardH),
                strokeWidth = 2.5f + (5 - s) * 0.35f
            )
        }

        // Draw optional barre
        fingering.barreFret?.let { bf ->
            val rel = bf - fingering.startFret + 1
            if (rel in 1..numFrets) {
                val firstStr = fingering.frets.indexOfFirst { it >= bf }.coerceAtLeast(0)
                val lastStr = fingering.frets.indexOfLast { it >= bf }.coerceAtLeast(firstStr)
                val x1 = leftOffset + firstStr * stringGap - 11f
                val x2 = leftOffset + lastStr * stringGap + 11f
                val y = topOffset + (rel - 0.5f) * fretGap - 11f
                drawRoundRect(
                    color = dotColor.copy(alpha = 0.85f),
                    topLeft = Offset(x1, y),
                    size = Size(x2 - x1, 22f),
                    cornerRadius = CornerRadius(11f, 11f)
                )
            }
        }

        // Draw open/muted markers & finger dots
        fingering.frets.forEachIndexed { strIdx, fret ->
            val x = leftOffset + strIdx * stringGap
            if (fret < 0) {
                // Muted X above nut
                val r = 7f
                val y = topOffset - 15f
                drawLine(mutedColor, Offset(x - r, y - r), Offset(x + r, y + r), 3f)
                drawLine(mutedColor, Offset(x - r, y + r), Offset(x + r, y - r), 3f)
            } else if (fret == 0) {
                // Open O above nut
                drawCircle(
                    color = lineColor,
                    radius = 7f,
                    center = Offset(x, topOffset - 15f),
                    style = Stroke(width = 3f)
                )
            } else {
                val relFret = fret - fingering.startFret + 1
                if (relFret in 1..numFrets) {
                    val y = topOffset + (relFret - 0.5f) * fretGap
                    drawCircle(
                        color = dotColor,
                        radius = 12f,
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = onDotColor,
                        radius = 3f,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}
