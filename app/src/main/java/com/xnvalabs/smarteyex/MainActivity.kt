package com.xnvalabs.smarteyex

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.xnvalabs.smarteyex.data.auth.AuthRepository
import com.xnvalabs.smarteyex.data.onboarding.OnboardingRepository
import com.xnvalabs.smarteyex.data.reengage.ReEngagementRepository
import com.xnvalabs.smarteyex.data.voice.MicRepository
import com.xnvalabs.smarteyex.data.voice.VoiceProfileRepository
import com.xnvalabs.smarteyex.data.call.CallRepository
import com.xnvalabs.smarteyex.data.education.EducationRepository
import com.xnvalabs.smarteyex.data.emergency.EmergencyRepository
import com.xnvalabs.smarteyex.data.glasses.GlassesRepository
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository
import com.xnvalabs.smarteyex.data.live.LiveVisionRepository
import com.xnvalabs.smarteyex.data.session.SessionRepository
import com.xnvalabs.smarteyex.data.enterprise.EnterpriseRepository
import com.xnvalabs.smarteyex.data.memory.MemoryRepository
import com.xnvalabs.smarteyex.data.memory.PersonalDataSyncRepository
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.reminder.ReminderRepository
import com.xnvalabs.smarteyex.data.voice.AppLinks
import com.xnvalabs.smarteyex.data.voice.LiveOpenRequest
import com.xnvalabs.smarteyex.ui.screens.account.AccountScreen
import com.xnvalabs.smarteyex.ui.screens.assistant.AssistantScreen
import com.xnvalabs.smarteyex.ui.screens.account.WelcomeScreen
import com.xnvalabs.smarteyex.ui.screens.activation.ActivationScreen
import com.xnvalabs.smarteyex.ui.screens.auth.BiometricLockScreen
import com.xnvalabs.smarteyex.ui.screens.auth.PinLockScreen
import com.xnvalabs.smarteyex.ui.screens.auth.PinMode
import com.xnvalabs.smarteyex.ui.screens.call.CallScreen
import com.xnvalabs.smarteyex.ui.screens.device.DeviceScreen
import com.xnvalabs.smarteyex.ui.screens.emergency.EmergencyScreen
import com.xnvalabs.smarteyex.ui.screens.education.EducationScreen
import com.xnvalabs.smarteyex.ui.screens.enterprise.EnterpriseScreen
import com.xnvalabs.smarteyex.ui.screens.library.LibraryScreen
import com.xnvalabs.smarteyex.ui.screens.listener.NotificationListenerScreen
import com.xnvalabs.smarteyex.ui.screens.loading.LoadingScreen
import com.xnvalabs.smarteyex.ui.screens.media.MediaScreen
import com.xnvalabs.smarteyex.ui.screens.memory.MemoryScreen
import com.xnvalabs.smarteyex.ui.screens.onboarding.OnboardingScreen
import com.xnvalabs.smarteyex.ui.screens.onboarding.VoiceCalibrationScreen
import com.xnvalabs.smarteyex.ui.screens.org.OrgGate
import com.xnvalabs.smarteyex.ui.screens.org.OrgScreen
import com.xnvalabs.smarteyex.ui.screens.navigation.NavigationScreen
import com.xnvalabs.smarteyex.ui.screens.privacy.PrivacySettingsScreen
import com.xnvalabs.smarteyex.ui.screens.profile.ProfileScreen
import com.xnvalabs.smarteyex.ui.screens.progress.ProgressScreen
import com.xnvalabs.smarteyex.ui.screens.reminder.ReminderScreen
import com.xnvalabs.smarteyex.ui.screens.system.SystemScreen
import com.xnvalabs.smarteyex.ui.screens.translation.TranslationScreen
import com.xnvalabs.smarteyex.ui.screens.vision.LiveVisionScreen
import com.xnvalabs.smarteyex.ui.screens.vision.VisionScreen
import com.xnvalabs.smarteyex.ui.screens.xnai.XNAICoreScreen
import com.xnvalabs.smarteyex.ui.theme.SmartEyeXTheme

/**
 * MainActivity — single entry point for the native app.
 *
 * Navigation is a plain `when` over a local enum, not Navigation Compose.
 * With only a handful of screens built so far and no back-stack
 * requirements yet (every screen so far returns straight to System),
 * pulling in the Navigation Compose dependency would be premature — this
 * can be upgraded later once enough screens exist that a real back stack
 * / deep links actually matter.
 */
class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleMicIntent(intent)
    }

    /**
     * Ketukan pada notifikasi: "mic mati setelah restart" (tawarkan menyalakan lagi, jangan menyalakan sendiri) atau "buka kamera live"
     * dari perintah suara. Penanda dihapus setelah dibaca supaya putar layar tidak mengulang permintaan yang sama.
     */
    private fun handleMicIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(MicRepository.EXTRA_RESUME_MIC, false)) {
            intent.removeExtra(MicRepository.EXTRA_RESUME_MIC)
            MicRepository.resumeRequested.value = true
        }
        if (intent.getBooleanExtra(AppLinks.EXTRA_OPEN_LIVE, false)) {
            intent.removeExtra(AppLinks.EXTRA_OPEN_LIVE)
            AppLinks.requestOpenLive()
        }
    }

    override fun onPause() {
        AppLinks.foreground = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        AppLinks.foreground = true
        ReEngagementRepository.noteAppOpened(applicationContext)
        if (SessionRepository.info?.realm == SessionRepository.Realm.PERSONAL) {
            lifecycleScope.launch {
                runCatching { PersonalDataSyncRepository.refreshConsent() }
                if (PrivacyRepository.settings.value.memorySyncEnabled) {
                    runCatching { PersonalDataSyncRepository.syncAll() }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tahap 1 (Privacy) must init before Tahap 2 (Memory), since
        // MemoryRepository checks PrivacyRepository on every write.
        PrivacyRepository.init(applicationContext)
        MemoryRepository.init(applicationContext)
        ReminderRepository.init(applicationContext)
        AuthRepository.init(applicationContext)
        OnboardingRepository.init(applicationContext)
        VoiceProfileRepository.init(applicationContext)
        MicRepository.init(applicationContext)
        LiveVisionRepository.init(applicationContext)
        AutoReplyRepository.init(applicationContext)
        ReEngagementRepository.init(applicationContext)
        handleMicIntent(intent)
        EmergencyRepository.init(applicationContext)
        CallRepository.init(applicationContext)
        EducationRepository.init(applicationContext)
        EnterpriseRepository.init(applicationContext)
        // Server session (tokens are Keystore-encrypted) and the glasses link. Cloud consent set in Privacy Control is
        // mirrored to the server, which enforces it independently.
        SessionRepository.init(applicationContext)
        GlassesRepository.init(applicationContext)
        PrivacyRepository.onCloudChanged = { enabled ->
            lifecycleScope.launch {
                runCatching { SessionRepository.pushCloudConsent(enabled) }
                    .onFailure { runCatching { SessionRepository.refreshPersonalPrivacy() } }
            }
        }
        val syncWhenAllowed = {
            if (SessionRepository.info?.realm == SessionRepository.Realm.PERSONAL && PrivacyRepository.settings.value.memorySyncEnabled) {
                lifecycleScope.launch { runCatching { PersonalDataSyncRepository.syncAll() } }
            }
        }
        MemoryRepository.onChanged = syncWhenAllowed
        ReminderRepository.onChanged = syncWhenAllowed
        // MediaRepository / TranslationRepository / DeviceStatusRepository
        // have no init() — all stateless or session/pull-scoped, nothing
        // to load at startup.
        setContent {
            SmartEyeXTheme {
                SmartEyeXApp()
            }
        }
    }
}

/** Screens that exist so far. Extend this as each new screen is built. */
private enum class Screen {
    Loading, PinUnlock, BiometricUnlock, Onboarding, VoiceCalibration, Activation, System, Profile, XnaiCore, Listener,
    PrivacySettings, PinSetup, Memory, Vision, Live, Reminder, Media, Translation,
    Device, Emergency, Navigation, Call, Library, Progress, Enterprise,
    Welcome, Account, LocalBoard, Education, Assistant,
}

/**
 * Layar sebelum pengguna lolos kunci dan onboarding. Permintaan buka kamera live dari suara atau notifikasi menunggu sampai
 * pengguna meninggalkan layar-layar ini (dan kedaluwarsa setelah [LiveOpenRequest.TTL_MS]).
 */
private val PRE_UNLOCK_SCREENS = setOf(
    Screen.Loading, Screen.PinUnlock, Screen.BiometricUnlock, Screen.Onboarding, Screen.VoiceCalibration,
    Screen.Activation, Screen.PinSetup, Screen.Welcome, Screen.Account,
)

/** Setelah Welcome: onboarding awal sekali saja, lalu dashboard. */
private fun afterWelcome(): Screen = if (OnboardingRepository.isDone()) Screen.System else Screen.Onboarding

@Composable
private fun SmartEyeXApp() {
    var currentScreen by remember { mutableStateOf(Screen.Loading) }

    // "Buka kamera live" dari suara atau ketukan notifikasi: nilai > 0 hanya untuk layar yang dibuka dengan cara itu, supaya
    // membuka layar Live secara manual tidak pernah menyalakan kamera sendiri.
    var liveStartToken by remember { mutableStateOf(0) }
    val liveRequestedAt = AppLinks.openLiveAt.value
    LaunchedEffect(liveRequestedAt, currentScreen) {
        if (liveRequestedAt != 0L && currentScreen !in PRE_UNLOCK_SCREENS) {
            AppLinks.openLiveAt.value = 0L
            if (LiveOpenRequest.isFresh(liveRequestedAt, System.currentTimeMillis())) {
                liveStartToken += 1
                currentScreen = Screen.Live
            }
        }
    }

    when (currentScreen) {
        Screen.Loading -> LoadingScreen(
            onFinished = {
                // Feature #26: if a PIN is set, it gates entry every
                // process start (AuthRepository.isUnlocked resets to
                // false on fresh launch) — otherwise skip straight to
                // Activation, same as before this feature existed.
                currentScreen = when {
                    AuthRepository.isUnlocked.value -> Screen.Activation
                    AuthRepository.isBiometricEnabled() -> Screen.BiometricUnlock
                    else -> Screen.PinUnlock
                }
            },
        )

        Screen.PinUnlock -> PinLockScreen(
            mode = PinMode.UNLOCK,
            onDone = { currentScreen = Screen.Activation },
        )

        Screen.BiometricUnlock -> BiometricLockScreen(
            onDone = { currentScreen = Screen.Activation },
            onUsePin = if (AuthRepository.isPinSet()) ({ currentScreen = Screen.PinUnlock }) else null,
        )

        Screen.Activation -> ActivationScreen(
            // First run: choose Personal or Enterprise (and sign in, or continue without an account).
            onActivate = { currentScreen = if (SessionRepository.welcomeSeen) afterWelcome() else Screen.Welcome },
        )

        Screen.Welcome -> WelcomeScreen(
            onDone = { currentScreen = afterWelcome() },
        )

        Screen.Onboarding -> OnboardingScreen(
            onDone = { currentScreen = Screen.System },
        )

        Screen.VoiceCalibration -> VoiceCalibrationScreen(
            onDone = { currentScreen = Screen.PrivacySettings },
            onSkip = { currentScreen = Screen.PrivacySettings },
        )

        Screen.Account -> AccountScreen(
            onBack = { currentScreen = Screen.PrivacySettings },
            onOpenWelcome = { currentScreen = Screen.Welcome },
        )

        Screen.System -> SystemScreen(
            onNodeSelected = { nodeId ->
                when (nodeId) {
                    "profile" -> currentScreen = Screen.Profile
                    "xnai" -> currentScreen = Screen.XnaiCore
                    "listener" -> currentScreen = Screen.Listener
                    "memory" -> currentScreen = Screen.Memory
                    "vision" -> currentScreen = Screen.Vision
                    "schedule" -> currentScreen = Screen.Reminder
                    "media" -> currentScreen = Screen.Media
                    "translation" -> currentScreen = Screen.Translation
                    "device" -> currentScreen = Screen.Device
                    "emergency" -> currentScreen = Screen.Emergency
                    "navigation" -> currentScreen = Screen.Navigation
                    "call" -> currentScreen = Screen.Call
                    "library" -> currentScreen = Screen.Library
                    "progress" -> currentScreen = Screen.Progress
                    "enterprise" -> currentScreen = Screen.Enterprise
                    "education" -> currentScreen = Screen.Education
                }
                // Each new destination gets an added branch here as
                // it's built — same incremental pattern as every screen
                // so far.
            },
            onOpenSettings = {
                currentScreen = Screen.PrivacySettings
            },
            onSwipeRight = { currentScreen = Screen.Listener },
            onSwipeLeft = { currentScreen = Screen.Reminder },
        )

        Screen.Profile -> ProfileScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.XnaiCore -> XNAICoreScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Listener -> NotificationListenerScreen(
            onBack = { currentScreen = Screen.System },
            onOpenAssistant = { currentScreen = Screen.Assistant },
        )

        Screen.Assistant -> AssistantScreen(
            onBack = { currentScreen = Screen.Listener },
        )

        Screen.PrivacySettings -> PrivacySettingsScreen(
            onBack = { currentScreen = Screen.System },
            onSetPin = { currentScreen = Screen.PinSetup },
            onOpenAccount = { currentScreen = Screen.Account },
            onCalibrateVoice = { currentScreen = Screen.VoiceCalibration },
        )

        Screen.PinSetup -> PinLockScreen(
            mode = PinMode.SETUP,
            onDone = { currentScreen = Screen.PrivacySettings },
            onCancel = { currentScreen = Screen.PrivacySettings },
        )

        Screen.Memory -> MemoryScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Vision -> VisionScreen(
            onBack = { currentScreen = Screen.System },
            onOpenLive = {
                liveStartToken = 0
                currentScreen = Screen.Live
            },
        )

        Screen.Live -> LiveVisionScreen(
            onBack = {
                liveStartToken = 0
                currentScreen = Screen.Vision
            },
            autoStartToken = liveStartToken,
        )

        Screen.Reminder -> ReminderScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Media -> MediaScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Translation -> TranslationScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Device -> DeviceScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Emergency -> EmergencyScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Navigation -> NavigationScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Call -> CallScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Library -> LibraryScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Progress -> ProgressScreen(
            onBack = { currentScreen = Screen.System },
        )

        Screen.Enterprise -> {
            val session = SessionRepository.info
            if (session?.realm == SessionRepository.Realm.ENTERPRISE) {
                OrgScreen(
                    onBack = { currentScreen = Screen.System },
                    onOpenLocalBoard = { currentScreen = Screen.LocalBoard },
                )
            } else {
                OrgGate(
                    onBack = { currentScreen = Screen.System },
                    onSignIn = { currentScreen = if (session == null) Screen.Welcome else Screen.Account },
                    onOpenLocalBoard = { currentScreen = Screen.LocalBoard },
                )
            }
        }

        // The original single-device task board is kept as-is (works offline, no account).
        Screen.LocalBoard -> EnterpriseScreen(
            onBack = { currentScreen = Screen.Enterprise },
        )

        Screen.Education -> EducationScreen(
            onBack = { currentScreen = Screen.System },
        )
    }
}
