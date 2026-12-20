package no.oslo.sofiesgate5.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
    val isSmoking: Boolean = false,
    val isGlitching: Boolean = false
)

@Composable
fun LiveCharacterSprite(
    assetResolver: AssetResolver,
    spec: SpriteDisplaySpec,
    idleBreathingEnabled: Boolean,
    spriteHeight: Dp = 430.dp,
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

    // Binge glitch micro-bursts on sprite
    var glitchBurst by remember(spec.isGlitching) { mutableStateOf(false) }
    var glitchOffsetX by remember(spec.isGlitching) { mutableFloatStateOf(0f) }
    var glitchOffsetY by remember(spec.isGlitching) { mutableFloatStateOf(0f) }

    LaunchedEffect(spec.isGlitching) {
        if (!spec.isGlitching) {
            glitchBurst = false
            glitchOffsetX = 0f
            glitchOffsetY = 0f
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(1500L, 3600L))
            glitchBurst = true
            repeat(Random.nextInt(3, 6)) {
                glitchOffsetX = (Random.nextFloat() - 0.5f) * 11f
                glitchOffsetY = (Random.nextFloat() - 0.5f) * 5f
                delay(Random.nextLong(38L, 70L))
            }
            glitchBurst = false
            glitchOffsetX = 0f
            glitchOffsetY = 0f
        }
    }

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
        val blinkOverlayResId = remember(resolved.resolvedName, resolved.drawableResId) {
            if (resolved.drawableResId != 0) assetResolver.resolveEyesClosedOverlay(resolved.resolvedName) else 0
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
                .offset(x = glitchOffsetX.dp, y = (breathOffsetDp + glitchOffsetY).dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    // Smooth bottom-edge fade so the cropped torso seam is NEVER starkly visible
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black,
                                0.86f to Color.Black,
                                1.0f to Color.Transparent
                            )
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            if (resolved.drawableResId != 0) {
                val mainPainter = painterResource(id = resolved.drawableResId)
                // Chromatic split ghost passes during binge glitch burst
                if (target.isGlitching && glitchBurst) {
                    Image(
                        painter = mainPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomCenter,
                        alpha = 0.36f,
                        colorFilter = ColorFilter.tint(NoirCrimson, BlendMode.SrcAtop),
                        modifier = Modifier.fillMaxSize().offset(x = (-6).dp)
                    )
                    Image(
                        painter = mainPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomCenter,
                        alpha = 0.30f,
                        colorFilter = ColorFilter.tint(Color(0xFF4B8FA1), BlendMode.SrcAtop),
                        modifier = Modifier.fillMaxSize().offset(x = 6.dp)
                    )
                }
                Image(
                    painter = mainPainter,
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
                    isCrisis = target.emotion.equals("crisis", ignoreCase = true) ||
                        target.speakerId.equals("waaler", ignoreCase = true) ||
                        target.isGlitching
                )
            }
        }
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
                .padding(bottom = 36.dp)
                .background(Color(0xAA121417), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
