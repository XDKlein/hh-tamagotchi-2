package no.oslo.sofiesgate5.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.core.notifications.NoirNotificationHelper
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.SystemClockProvider
import no.oslo.sofiesgate5.data.repository.ContentRepository
import no.oslo.sofiesgate5.data.repository.GameRepository
import no.oslo.sofiesgate5.data.storage.CustomContentManager
import no.oslo.sofiesgate5.data.storage.GameStateStore
import no.oslo.sofiesgate5.domain.CaseEngine
import no.oslo.sofiesgate5.domain.CooldownManager
import no.oslo.sofiesgate5.domain.CrisisAndRehabEngine
import no.oslo.sofiesgate5.domain.HarryVisualStateResolver
import no.oslo.sofiesgate5.domain.SimulationEngine
import no.oslo.sofiesgate5.domain.SmsEngine
import no.oslo.sofiesgate5.domain.SpecialEventsEngine
import no.oslo.sofiesgate5.widget.HarryPhoneWidgetUpdater

class AppContainer(private val appContext: Context) {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val clockProvider: ClockProvider = SystemClockProvider()
    val assetResolver: AssetResolver = AssetResolver(appContext)
    val gameStateStore: GameStateStore = GameStateStore(appContext)
    val customContentManager: CustomContentManager = CustomContentManager(appContext)
    val contentRepository: ContentRepository = ContentRepository(appContext)
    val simulationEngine: SimulationEngine = SimulationEngine(clockProvider)
    val cooldownManager: CooldownManager = CooldownManager(clockProvider)
    val caseEngine: CaseEngine = CaseEngine(clockProvider)
    val smsEngine: SmsEngine = SmsEngine(clockProvider)
    val crisisAndRehabEngine: CrisisAndRehabEngine = CrisisAndRehabEngine()
    val specialEventsEngine: SpecialEventsEngine = SpecialEventsEngine(clockProvider)
    val visualStateResolver: HarryVisualStateResolver = HarryVisualStateResolver(clockProvider)
    val notificationHelper: NoirNotificationHelper = NoirNotificationHelper(appContext, clockProvider)

    val gameRepository: GameRepository = GameRepository(
        store = gameStateStore,
        contentRepository = contentRepository,
        clock = clockProvider,
        simulationEngine = simulationEngine,
        cooldownManager = cooldownManager,
        caseEngine = caseEngine,
        smsEngine = smsEngine,
        crisisAndRehabEngine = crisisAndRehabEngine,
        specialEventsEngine = specialEventsEngine
    ).apply {
        onWidgetSyncRequested = {
            appScope.launch {
                HarryPhoneWidgetUpdater.updateAllNow(appContext)
            }
        }
    }
}
