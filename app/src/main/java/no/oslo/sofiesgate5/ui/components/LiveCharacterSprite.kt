package no.oslo.sofiesgate5.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import kotlin.random.Random

data class SpriteDisplaySpec(
    val speakerId: String,
    val emotion: String = "normal",
    val npcSilhouette: String? = null,
    val isSmoking: Boolean = false
)

@Composable
fun LiveCharacterSprite(
    assetResolver: AssetResolver,
    spec: SpriteDisplaySpec,
    idleBreathingEnabled: Boolean,
    spriteHeight: Dp = 390.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "sprite_idle")
    val breathOffsetDp by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (idleBreathingEnabled) -2.0f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_y"
    )

    Crossfade(
        targetState = spec,
        animationSpec = tween(durationMillis = 230),
        label = "speaker_crossfade",
        modifier = modifier
    ) { target ->
        val resolved = remember(target.speakerId, target.emotion, target.npcSilhouette) {
            assetResolver.resolveCharacterSprite(
                speakerId = target.speakerId,
                emotion = target.emotion,
                npcSilhouette = target.npcSilhouette
            )
        }
        val blinkOverlayResId = remember(resolved.resolvedName, resolved.hasRealAsset) {
            if (resolved.hasRealAsset) assetResolver.resolveEyesClosedOverlay(resolved.resolvedName) else 0
        }

        var isBlinking by remember(resolved.resolvedName) { mutableStateOf(false) }
        LaunchedEffect(blinkOverlayResId) {
            if (blinkOverlayResId == 0) {
                isBlinking = false
                return@LaunchedEffect
            }
            while (true) {
                delay(Random.nextLong(3200L, 5200L))
                isBlinking = true
                delay(150L)
                isBlinking = false
            }
        }

        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .width(spriteHeight * 0.78f)
                .height(spriteHeight)
                .offset(y = breathOffsetDp.dp)
        ) {
            if (resolved.hasRealAsset) {
                Image(
                    painter = painterResource(id = resolved.drawableResId),
                    contentDescription = resolved.resolvedName,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier.fillMaxSize()
                )
                if (isBlinking && blinkOverlayResId != 0) {
                    Image(
                        painter = painterResource(id = blinkOverlayResId),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                NoirSilhouetteFallback(
                    assetName = resolved.requestedName,
                    isCrisis = target.emotion.equals("crisis", ignoreCase = true)
                )
            }

            if (target.isSmoking || (target.speakerId.equals("harry", true) && target.emotion.equals("smoking", true))) {
                SmokingEmberAndWispsOverlay(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun SmokingEmberAndWispsOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "smoke_anim")
    val phase1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "smoke_p1"
    )
    val phase2 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "smoke_p2"
    )
    val emberPulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ember_glow"
    )

    Canvas(modifier = modifier) {
        val emberX = size.width * 0.62f
        val emberY = size.height * 0.44f

        // Soft glowing amber cigarette ember
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NoirAmber.copy(alpha = 0.55f * emberPulse),
                    NoirCrimson.copy(alpha = 0.25f * emberPulse),
                    Color.Transparent
                ),
                center = Offset(emberX, emberY),
                radius = 18.dp.toPx()
            ),
            center = Offset(emberX, emberY),
            radius = 18.dp.toPx()
        )
        drawCircle(
            color = Color(0xFFF3B562).copy(alpha = 0.85f * emberPulse),
            radius = 2.6.dp.toPx(),
            center = Offset(emberX, emberY)
        )

        fun drawGeometricWisp(rawPhase: Float, xShift: Float) {
            val p = rawPhase % 1f
            val rise = p * size.height * 0.28f
            val alpha = ((1f - p) * (if (p < 0.2f) p / 0.2f else 1f)) * 0.34f
            if (alpha <= 0.01f) return
            val baseX = emberX + xShift + p * 14.dp.toPx()
            val baseY = emberY - 8.dp.toPx() - rise

            val path = Path().apply {
                moveTo(baseX, baseY)
                lineTo(baseX + 7.dp.toPx(), baseY - 14.dp.toPx())
                lineTo(baseX - 3.dp.toPx(), baseY - 28.dp.toPx())
                lineTo(baseX + 5.dp.toPx(), baseY - 42.dp.toPx())
            }
            drawPath(
                path = path,
                color = Color(0xFFB4BDC9).copy(alpha = alpha),
                style = Stroke(width = 2.dp.toPx())
            )
        }

        drawGeometricWisp(phase1, 0f)
        drawGeometricWisp(phase2, -6.dp.toPx())
    }
}

@Composable
private fun NoirSilhouetteFallback(
    assetName: String,
    isCrisis: Boolean
) {
    val bodyColor = Color(0xFF181D24)
    val rimColor = if (isCrisis) NoirCrimson.copy(alpha = 0.65f) else NoirAmber.copy(alpha = 0.45f)

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Angular geometric noir bust silhouette anchored strictly to bottom edge
            val coatPath = Path().apply {
                moveTo(w * 0.14f, h)
                lineTo(w * 0.21f, h * 0.50f)
                lineTo(w * 0.38f, h * 0.41f)
                lineTo(w * 0.62f, h * 0.41f)
                lineTo(w * 0.79f, h * 0.50f)
                lineTo(w * 0.86f, h)
                close()
            }
            drawPath(coatPath, color = bodyColor)
            drawPath(coatPath, color = rimColor, style = Stroke(width = 2.dp.toPx()))

            // Collar facets
            val collarLeft = Path().apply {
                moveTo(w * 0.38f, h * 0.41f)
                lineTo(w * 0.49f, h * 0.59f)
                lineTo(w * 0.34f, h * 0.54f)
                close()
            }
            val collarRight = Path().apply {
                moveTo(w * 0.62f, h * 0.41f)
                lineTo(w * 0.51f, h * 0.59f)
                lineTo(w * 0.66f, h * 0.54f)
                close()
            }
            drawPath(collarLeft, color = Color(0xFF232A34))
            drawPath(collarRight, color = Color(0xFF232A34))

            // Angular head
            val headPath = Path().apply {
                moveTo(w * 0.40f, h * 0.18f)
                lineTo(w * 0.60f, h * 0.18f)
                lineTo(w * 0.63f, h * 0.31f)
                lineTo(w * 0.56f, h * 0.41f)
                lineTo(w * 0.44f, h * 0.41f)
                lineTo(w * 0.37f, h * 0.31f)
                close()
            }
            drawPath(headPath, color = Color(0xFF1F252E))
            drawPath(headPath, color = rimColor, style = Stroke(width = 1.8.dp.toPx()))
        }

        Text(
            text = "${assetName}.png",
            color = NoirTextMuted,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .background(Color(0xAA121417), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
