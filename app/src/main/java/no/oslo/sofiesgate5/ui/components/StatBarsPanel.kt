package no.oslo.sofiesgate5.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirCrimsonDim
import no.oslo.sofiesgate5.ui.theme.NoirSage
import no.oslo.sofiesgate5.ui.theme.NoirSteel
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary

@Composable
fun StatBarsPanel(
    state: GameState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlcoholStageBadge(stage = state.alcoholStage, isSmoking = state.isSmoking)
            Text(
                text = "Доверие: ${state.reputation}%",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.reputation < 35) NoirCrimson else NoirTextSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactStatBar(
                label = "Здоровье",
                value = state.health,
                barColor = if (state.health <= 30) NoirCrimson else NoirSage,
                modifier = Modifier.weight(1f)
            )
            CompactStatBar(
                label = "Стресс",
                value = state.stress,
                barColor = when {
                    state.stress >= 75 -> NoirCrimson
                    state.stress >= 55 -> NoirAmber
                    else -> NoirSteel
                },
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactStatBar(
                label = "Сытость",
                value = state.satiety,
                barColor = if (state.satiety <= 25) NoirCrimson else NoirAmber,
                modifier = Modifier.weight(1f)
            )
            CompactStatBar(
                label = "Бодрость",
                value = state.energy,
                barColor = if (state.energy <= 25) NoirCrimson else NoirSteel,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CompactStatBar(
    label: String,
    value: Int,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
            Text(text = "$value", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
        }
        Spacer(modifier = Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { (value / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = Color(0xFF2B313B)
        )
    }
}

@Composable
private fun AlcoholStageBadge(stage: AlcoholStage, isSmoking: Boolean) {
    val (bg, border, text) = when (stage) {
        AlcoholStage.SOBER -> Triple(
            Color(0xFF1D242C),
            NoirBorder,
            if (isSmoking) "Трезв • Курит" else "Трезв"
        )
        AlcoholStage.DRINKING -> Triple(
            Color(0xFF3A2918),
            NoirAmber,
            "Срыв • Выпивка"
        )
        AlcoholStage.BINGE -> Triple(
            NoirCrimsonDim,
            NoirCrimson,
            "ЗАПОЙ"
        )
        AlcoholStage.REHAB -> Triple(
            Color(0xFF1E2B38),
            NoirSteel,
            "Принудительная клиника"
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = NoirTextPrimary
        )
    }
}
