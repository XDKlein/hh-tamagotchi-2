package no.oslo.sofiesgate5.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import kotlin.random.Random

@Composable
fun BingeGlitchOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    var burstActive by remember { mutableStateOf(false) }
    var seed by remember { mutableIntStateOf(0) }

    LaunchedEffect(enabled) {
        while (true) {
            delay(Random.nextLong(1700L, 3800L))
            burstActive = true
            val frames = Random.nextInt(3, 6)
            repeat(frames) {
                seed = Random.nextInt()
                delay(Random.nextLong(40L, 75L))
            }
            burstActive = false
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Constant subtle dark VHS scanlines during binge
        val lineStep = 6f
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = Color(0x14000000),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5f
            )
            y += lineStep
        }

        if (burstActive) {
            val rnd = Random(seed)
            // Muted crimson flash wash
            drawRect(color = NoirCrimson.copy(alpha = 0.08f))

            // Horizontal displaced glitch bands
            val bandCount = rnd.nextInt(4, 9)
            repeat(bandCount) {
                val bandY = rnd.nextFloat() * size.height * 0.85f
                val bandH = rnd.nextFloat() * 14f + 2f
                val shiftX = (rnd.nextFloat() - 0.5f) * 36f
                val bandColor = when (rnd.nextInt(3)) {
                    0 -> NoirCrimson.copy(alpha = 0.28f)
                    1 -> Color(0x3D4C8496) // cold noir cyan-slate
                    else -> Color(0x66090B0E)
                }
                drawRect(
                    color = bandColor,
                    topLeft = Offset(shiftX.coerceAtLeast(0f), bandY),
                    size = Size(size.width * (0.45f + rnd.nextFloat() * 0.55f), bandH)
                )
            }
        }
    }
}
