package com.outflow.finance

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.outflow.domain.model.ClockProvider
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.preferences.ThemeMode
import com.outflow.finance.core.preferences.UserPreferences
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.core.security.BiometricAuthHelper
import com.outflow.finance.core.security.PinHashManager
import com.outflow.finance.feature.security.AppLockScreen
import com.outflow.finance.navigation.OutflowNavHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var pinHashManager: PinHashManager

    @Inject
    lateinit var biometricAuthHelper: BiometricAuthHelper

    @Inject
    lateinit var clockProvider: ClockProvider

    private var lastPausedAtMs = mutableLongStateOf(0L)
    private var isUnlocked = mutableStateOf(false)
    private var latestPrefs: UserPreferences = UserPreferences()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val prefs by preferencesRepository.preferences.collectAsStateWithLifecycle(initialValue = null)

            LaunchedEffect(prefs?.screenshotProtection) {
                val protect = prefs?.screenshotProtection ?: true
                if (protect) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            if (prefs != null) {
                val activePrefs = prefs!!
                latestPrefs = activePrefs

                val darkTheme = when (activePrefs.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

                LaunchedEffect(darkTheme) {
                    val windowBg = if (darkTheme) 0xFF0E0D14.toInt() else 0xFFFAF9FC.toInt()
                    window.setBackgroundDrawable(ColorDrawable(windowBg))
                    window.decorView.setBackgroundColor(windowBg)
                }

                val requiresLock = activePrefs.appLockEnabled && activePrefs.hasPinConfigured && !isUnlocked.value

                OutflowTheme(
                    darkTheme = darkTheme,
                    accentColorHex = activePrefs.accentColorHex
                ) {
                    val reducedMotion = activePrefs.reducedMotion
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(OutflowTheme.colors.background)
                    ) {
                        AnimatedContent(
                            targetState = requiresLock,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(160)) togetherWith fadeOut(tween(140))
                                } else if (!targetState) {
                                    // Unlocking into the app: lock lifts & fades while dashboard blooms smoothly in
                                    val unlockSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 240f)
                                    val unlockSlideSpring = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 240f)
                                    (fadeIn(tween(320)) +
                                        scaleIn(unlockSpring, initialScale = 0.94f) +
                                        slideInVertically(unlockSlideSpring) { (it * 0.04f).toInt() }) togetherWith
                                        (fadeOut(tween(220)) +
                                            scaleOut(unlockSpring, targetScale = 1.04f) +
                                            slideOutVertically(unlockSlideSpring) { -(it * 0.04f).toInt() })
                                } else {
                                    // Re-locking on resume: immediate clean cover
                                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                                }
                            },
                            label = "appUnlockTransition"
                        ) { locked ->
                            if (locked) {
                                AppLockScreen(
                                    pinHash = activePrefs.pinHash,
                                    pinSalt = activePrefs.pinSalt,
                                    biometricEnabled = activePrefs.biometricEnabled,
                                    pinHashManager = pinHashManager,
                                    biometricAuthHelper = biometricAuthHelper,
                                    onUnlocked = { isUnlocked.value = true }
                                )
                            } else {
                                OutflowNavHost(
                                    onboardingCompleted = activePrefs.onboardingCompleted
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        lastPausedAtMs.longValue = clockProvider.nowMillis()
    }

    override fun onResume() {
        super.onResume()
        val pausedAt = lastPausedAtMs.longValue
        if (pausedAt > 0L && latestPrefs.appLockEnabled && latestPrefs.hasPinConfigured) {
            val elapsedMs = clockProvider.nowMillis() - pausedAt
            val timeoutMs = latestPrefs.autoLockTimeoutSeconds * 1000L
            if (elapsedMs >= timeoutMs) {
                isUnlocked.value = false
            }
        }
    }
}
