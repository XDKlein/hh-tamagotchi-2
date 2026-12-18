package no.oslo.sofiesgate5.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.ui.components.NoirBackground
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary

@Composable
fun OnboardingScreen(
    assetResolver: AssetResolver,
    onFinishOnboarding: () -> Unit
) {
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Works cleanly regardless of grant or denial
        onFinishOnboarding()
    }

    Box(modifier = Modifier.fillMaxSize().background(NoirGraphite)) {
        NoirBackground(
            assetResolver = assetResolver,
            dayBackground = "bg_oslo_street",
            nightBackground = "bg_oslo_street",
            isNight = true
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "OSLO • SOFIES GATE 5",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirAmber
                )
                Text(
                    text = "Дождь смывает следы быстрее, чем ты успеваешь докурить.",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NoirTextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xD9121417), RoundedCornerShape(14.dp))
                    .border(1.dp, NoirBorder, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Харри Холе живёт в реальном времени. Он сам забывает есть, глушит бессонницу кофе и никотином, а когда стресс переваливает через край — срывается.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoirTextPrimary
                )
                Text(
                    text = "Ты не кукловод. Ты — голос разума, который удерживает его между убойным отделом, Софиес гате и теми, кто всё ещё ждёт его звонка.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onFinishOnboarding()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NoirAmber,
                        contentColor = NoirGraphite
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Войти на смену",
                        style = MaterialTheme.typography.titleSmall,
                        color = NoirGraphite,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}
