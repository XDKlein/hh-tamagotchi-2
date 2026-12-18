package no.oslo.sofiesgate5.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted

@Composable
fun NoirBackground(
    assetResolver: AssetResolver,
    dayBackground: String,
    nightBackground: String?,
    isNight: Boolean,
    dimmedForSleep: Boolean = false,
    assetVersion: Int = 0,
    modifier: Modifier = Modifier
) {
    val resolved = remember(dayBackground, nightBackground, isNight, assetVersion) {
        assetResolver.resolveBackground(dayBackground, nightBackground, isNight)
    }
    val customBitmap = remember(resolved.customFilePath, assetVersion) {
        resolved.customFilePath?.let { assetResolver.loadCustomImageBitmap(it, maxDimPx = 1600) }
    }

    Box(modifier = modifier.fillMaxSize().background(NoirGraphite)) {
        when {
            customBitmap != null -> {
                Image(
                    bitmap = customBitmap,
                    contentDescription = resolved.resolvedName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            resolved.drawableResId != 0 -> {
                Image(
                    painter = painterResource(id = resolved.drawableResId),
                    contentDescription = resolved.resolvedName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                NoirProceduralBackgroundFallback(
                    assetName = resolved.requestedName,
                    isNight = isNight
                )
            }
        }

        // Top and bottom vignette for crisp text readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xCC0D0F12),
                            0.22f to Color(0x280D0F12),
                            0.58f to Color(0x330D0F12),
                            0.85f to Color(0xCC0D0F12),
                            1.0f to Color(0xF20D0F12)
                        )
                    )
                )
        )

        if (dimmedForSleep) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99080A0D))
            )
        }
    }
}

@Composable
private fun NoirProceduralBackgroundFallback(
    assetName: String,
    isNight: Boolean
) {
    val topColor = if (isNight) Color(0xFF0E1218) else Color(0xFF1E2630)
    val midColor = if (isNight) Color(0xFF171D26) else Color(0xFF2B3440)
    val accentGlow = if (assetName.contains("binge") || assetName.contains("bar")) {
        Color(0x33D99B43)
    } else if (assetName.contains("clinic")) {
        Color(0x245B7691)
    } else {
        Color(0x1FD99B43)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topColor, midColor, NoirGraphite)))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = Color(0x18FFFFFF),
                start = Offset(size.width * 0.15f, 0f),
                end = Offset(size.width * 0.15f, size.height * 0.65f),
                strokeWidth = 2f
            )
            drawLine(
                color = Color(0x12FFFFFF),
                start = Offset(size.width * 0.72f, 0f),
                end = Offset(size.width * 0.84f, size.height * 0.72f),
                strokeWidth = 3f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentGlow, Color.Transparent),
                    center = Offset(size.width * 0.52f, size.height * 0.34f),
                    radius = size.width * 0.55f
                ),
                center = Offset(size.width * 0.52f, size.height * 0.34f),
                radius = size.width * 0.55f
            )
            drawLine(
                color = NoirAmber.copy(alpha = 0.25f),
                start = Offset(size.width * 0.38f, size.height * 0.24f),
                end = Offset(size.width * 0.62f, size.height * 0.24f),
                strokeWidth = 4f
            )
        }

        Text(
            text = "${assetName}.webp",
            color = NoirTextMuted.copy(alpha = 0.55f),
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 74.dp, end = 12.dp)
                .background(Color(0x66121417), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
