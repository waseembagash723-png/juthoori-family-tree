package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppThemeMode
import com.example.core.i18n.ArabicStrings
import com.example.core.i18n.EnglishStrings
import com.example.core.i18n.LocalStrings
import com.example.core.util.ConnectivityObserver
import com.example.core.util.PreferencesManager
import com.example.data.repository.AuthRepository
import com.example.data.repository.FamilyRepository
import com.example.data.repository.authStateFlow
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.SplashScreen
import com.example.ui.navigation.JuthooriMainNav
import com.example.ui.theme.JuthooriTheme
import com.example.ui.viewmodel.JuthooriViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class AppBootstrapState(
    val preferencesManager: PreferencesManager,
    val authRepository: AuthRepository,
    val familyRepository: FamilyRepository,
    val connectivityObserver: ConnectivityObserver,
    val firebaseAuth: FirebaseAuth,
    val initialLanguage: AppLanguage,
    val initialThemeMode: AppThemeMode,
    val initialOnboardingDone: Boolean
)

class MainActivity : ComponentActivity() {

    private val deepLinkInviteCode = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractInviteCode(intent)

        setContent {
            val appContext = LocalContext.current.applicationContext
            val scope = rememberCoroutineScope()

            // Defer Firebase, Firestore, Room, and DataStore initialization off the first UI frame
            // so the initial SurfaceSyncGroup frame completes immediately without main-thread blocking.
            val bootstrap by produceState<AppBootstrapState?>(initialValue = null, appContext) {
                value = withContext(Dispatchers.IO) {
                    val prefs = PreferencesManager(appContext)
                    val initLang = prefs.languageFlow.first()
                    val initTheme = prefs.themeModeFlow.first()
                    val initOnboard = prefs.onboardingDoneFlow.first()
                    val auth = Firebase.auth
                    val authRepo = AuthRepository(appContext)
                    val familyRepo = FamilyRepository(appContext)
                    val connObserver = ConnectivityObserver(appContext)
                    AppBootstrapState(
                        preferencesManager = prefs,
                        authRepository = authRepo,
                        familyRepository = familyRepo,
                        connectivityObserver = connObserver,
                        firebaseAuth = auth,
                        initialLanguage = initLang,
                        initialThemeMode = initTheme,
                        initialOnboardingDone = initOnboard
                    )
                }
            }

            var splashDone by remember { mutableStateOf(false) }

            val readyDeps = bootstrap
            if (readyDeps == null || !splashDone) {
                val initLang = readyDeps?.initialLanguage ?: AppLanguage.ARABIC
                val initTheme = readyDeps?.initialThemeMode ?: AppThemeMode.SYSTEM
                val dark = when (initTheme) {
                    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                    AppThemeMode.LIGHT -> false
                    AppThemeMode.DARK -> true
                }
                CompositionLocalProvider(
                    LocalStrings provides if (initLang == AppLanguage.ARABIC) ArabicStrings else EnglishStrings
                ) {
                    JuthooriTheme(
                        darkTheme = dark,
                        isArabic = initLang == AppLanguage.ARABIC
                    ) {
                        SplashScreen(onFinished = { splashDone = true })
                    }
                }
            } else {
                val language by readyDeps.preferencesManager.languageFlow
                    .collectAsStateWithLifecycle(initialValue = readyDeps.initialLanguage)
                val themeMode by readyDeps.preferencesManager.themeModeFlow
                    .collectAsStateWithLifecycle(initialValue = readyDeps.initialThemeMode)
                val onboardingDone by readyDeps.preferencesManager.onboardingDoneFlow
                    .collectAsStateWithLifecycle(initialValue = readyDeps.initialOnboardingDone)

                val firebaseUser by remember(readyDeps.firebaseAuth) {
                    readyDeps.firebaseAuth.authStateFlow()
                }.collectAsStateWithLifecycle(initialValue = readyDeps.firebaseAuth.currentUser)

                val darkTheme = when (themeMode) {
                    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                    AppThemeMode.LIGHT -> false
                    AppThemeMode.DARK -> true
                }
                val strings = if (language == AppLanguage.ARABIC) ArabicStrings else EnglishStrings

                CompositionLocalProvider(LocalStrings provides strings) {
                    JuthooriTheme(
                        darkTheme = darkTheme,
                        isArabic = language == AppLanguage.ARABIC
                    ) {
                        when {
                            !onboardingDone -> {
                                OnboardingScreen(
                                    currentLanguage = language,
                                    onLanguageSelected = { lang ->
                                        scope.launch { readyDeps.preferencesManager.setLanguage(lang) }
                                    },
                                    onComplete = {
                                        scope.launch { readyDeps.preferencesManager.setOnboardingDone(true) }
                                    }
                                )
                            }
                            firebaseUser == null -> {
                                AuthScreen(
                                    authRepository = readyDeps.authRepository,
                                    currentLanguage = language,
                                    onLanguageSelected = { lang ->
                                        scope.launch { readyDeps.preferencesManager.setLanguage(lang) }
                                    },
                                    onAuthSuccess = { }
                                )
                            }
                            else -> {
                                val uid = firebaseUser!!.uid
                                key(uid) {
                                    val vm: JuthooriViewModel = viewModel(
                                        key = uid,
                                        factory = viewModelFactory {
                                            initializer {
                                                JuthooriViewModel(
                                                    currentUserId = uid,
                                                    authRepository = readyDeps.authRepository,
                                                    familyRepository = readyDeps.familyRepository,
                                                    preferencesManager = readyDeps.preferencesManager,
                                                    connectivityObserver = readyDeps.connectivityObserver
                                                )
                                            }
                                        }
                                    )
                                    JuthooriMainNav(
                                        viewModel = vm,
                                        currentLanguage = language,
                                        currentThemeMode = themeMode,
                                        pendingDeepLinkCode = deepLinkInviteCode.value,
                                        onConsumeDeepLink = { deepLinkInviteCode.value = null },
                                        onLanguageSelected = { lang ->
                                            scope.launch { readyDeps.preferencesManager.setLanguage(lang) }
                                        },
                                        onThemeSelected = { mode ->
                                            scope.launch { readyDeps.preferencesManager.setThemeMode(mode) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractInviteCode(intent)
    }

    private fun extractInviteCode(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "juthoori" && data.host == "invite") {
            val code = data.getQueryParameter("code")?.trim()
            if (!code.isNullOrBlank()) {
                deepLinkInviteCode.value = code
            }
        }
    }
}
