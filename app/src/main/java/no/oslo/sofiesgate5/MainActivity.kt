package no.oslo.sofiesgate5

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import no.oslo.sofiesgate5.ui.navigation.SofiesGateAppRoot
import no.oslo.sofiesgate5.ui.theme.SofiesGateTheme
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModel
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModelFactory

class MainActivity : ComponentActivity() {

    private val pendingDeepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractDeepLink(intent)

        val app = application as SofiesGateApplication
        val factory = GameViewModelFactory(app.container)

        setContent {
            SofiesGateTheme {
                val vm: GameViewModel = viewModel(factory = factory)
                val deepLink by pendingDeepLink.collectAsState()
                SofiesGateAppRoot(
                    viewModel = vm,
                    assetResolver = app.container.assetResolver,
                    pendingDeepLink = deepLink,
                    onDeepLinkConsumed = { pendingDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        val app = application as SofiesGateApplication
        app.container.gameRepository.syncRealTime()
    }

    private fun extractDeepLink(intent: Intent?) {
        val uri = intent?.data?.toString()
        if (!uri.isNullOrBlank() && uri.startsWith("sofiesgate://")) {
            pendingDeepLink.value = uri
        }
    }
}
