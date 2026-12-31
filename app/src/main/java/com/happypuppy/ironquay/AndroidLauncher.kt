package com.happypuppy.ironquay

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var cachedTopInsetPx: Float = 0f

    @Volatile
    private var cachedBottomInsetPx: Float = 0f

    @Volatile
    private var cachedLeftInsetPx: Float = 0f

    @Volatile
    private var cachedRightInsetPx: Float = 0f

    @Volatile
    private var hasAppliedInsets: Boolean = false

    @Volatile
    private var firstFrameRendered: Boolean = false

    private var gameInstance: IronQuayGdxGame? = null
    private var backInvokedCallback: OnBackInvokedCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !firstFrameRendered && (SystemClock.uptimeMillis() - splashStartMs) < SPLASH_MAX_HOLD_MS
        }
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.R until Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        val privacyUrl = getString(R.string.privacy_policy_url)
        val bridge = PlatformBridge(
            hapticDriver = AndroidHapticDriver(applicationContext),
            safeInsetsPxProvider = { readWindowSafeInsetsPx() },
            safeHorizontalInsetsPxProvider = { readWindowHorizontalSafeInsetsPx() },
            safeInsetsPxReader = { out -> fillWindowSafeInsetsPx(out) },
            systemReducedMotionProvider = { readSystemReducedMotion() },
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            offlineNotice = getString(R.string.offline_notice),
            rateAppSubtitle = getString(R.string.rate_app_subtitle),
            privacyPolicyUrl = privacyUrl,
            onRateApp = { openPlayStoreListing() },
            onOpenPrivacyPolicy = { openExternalUrl(privacyUrl) },
            onFirstFrameRendered = { firstFrameRendered = true },
            onExitApp = { runOnUiThread { finish() } },
        )

        val game = IronQuayGdxGame(bridge = bridge)
        gameInstance = game
        initialize(game, config)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decorView = window.decorView
            decorView.setOnApplyWindowInsetsListener { view, windowInsets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val insets = windowInsets.getInsets(SAFE_INSET_TYPES)
                    cachedTopInsetPx = insets.top.toFloat()
                    cachedBottomInsetPx = insets.bottom.toFloat()
                    cachedLeftInsetPx = insets.left.toFloat()
                    cachedRightInsetPx = insets.right.toFloat()
                } else {
                    val cutout = windowInsets.displayCutout
                    cachedTopInsetPx = (cutout?.safeInsetTop ?: 0).toFloat()
                    cachedBottomInsetPx = (cutout?.safeInsetBottom ?: 0).toFloat()
                    cachedLeftInsetPx = (cutout?.safeInsetLeft ?: 0).toFloat()
                    cachedRightInsetPx = (cutout?.safeInsetRight ?: 0).toFloat()
                }
                hasAppliedInsets = true
                view.onApplyWindowInsets(windowInsets)
            }
            decorView.requestApplyInsets()
        }
        applyImmersiveSystemBars()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = OnBackInvokedCallback {
                val g = gameInstance
                if (g != null && g.shouldInterceptSystemBack) {
                    Gdx.app?.postRunnable { g.handleSystemBack() }
                } else {
                    finish()
                }
            }
            backInvokedCallback = callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                callback,
            )
        }
    }

    private fun openPlayStoreListing() {
        runOnUiThread {
            val pkg = packageName
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
            } catch (_: ActivityNotFoundException) {
                openExternalUrl("https://play.google.com/store/apps/details?id=$pkg")
            } catch (_: Exception) {
            }
        }
    }

    private fun openExternalUrl(url: String) {
        runOnUiThread {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveSystemBars()
        }
    }

    private fun applyImmersiveSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback?.let { cb ->
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb)
            }
            backInvokedCallback = null
        }
        gameInstance = null
        super.onDestroy()
    }

    private fun fillWindowSafeInsetsPx(out: FloatArray) {
        if (hasAppliedInsets) {
            out[0] = cachedTopInsetPx
            out[1] = cachedBottomInsetPx
            out[2] = cachedLeftInsetPx
            out[3] = cachedRightInsetPx
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val rootInsets = window?.decorView?.rootWindowInsets
            if (rootInsets != null) {
                val insets = rootInsets.getInsets(SAFE_INSET_TYPES)
                out[0] = insets.top.toFloat()
                out[1] = insets.bottom.toFloat()
                out[2] = insets.left.toFloat()
                out[3] = insets.right.toFloat()
                return
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = window?.decorView?.rootWindowInsets?.displayCutout
            if (cutout != null) {
                out[0] = cutout.safeInsetTop.toFloat()
                out[1] = cutout.safeInsetBottom.toFloat()
                out[2] = cutout.safeInsetLeft.toFloat()
                out[3] = cutout.safeInsetRight.toFloat()
                return
            }
        }
        out[0] = 0f
        out[1] = 0f
        out[2] = 0f
        out[3] = 0f
    }

    private fun readWindowSafeInsetsPx(): Pair<Float, Float> {
        if (hasAppliedInsets) return cachedTopInsetPx to cachedBottomInsetPx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val rootInsets = window?.decorView?.rootWindowInsets ?: return 0f to 0f
            val insets = rootInsets.getInsets(SAFE_INSET_TYPES)
            return insets.top.toFloat() to insets.bottom.toFloat()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = window?.decorView?.rootWindowInsets?.displayCutout ?: return 0f to 0f
            return cutout.safeInsetTop.toFloat() to cutout.safeInsetBottom.toFloat()
        }
        return 0f to 0f
    }

    private fun readWindowHorizontalSafeInsetsPx(): Pair<Float, Float> {
        if (hasAppliedInsets) return cachedLeftInsetPx to cachedRightInsetPx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val rootInsets = window?.decorView?.rootWindowInsets ?: return 0f to 0f
            val insets = rootInsets.getInsets(SAFE_INSET_TYPES)
            return insets.left.toFloat() to insets.right.toFloat()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = window?.decorView?.rootWindowInsets?.displayCutout ?: return 0f to 0f
            return cutout.safeInsetLeft.toFloat() to cutout.safeInsetRight.toFloat()
        }
        return 0f to 0f
    }

    private fun readSystemReducedMotion(): Boolean {
        val animScale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
        } catch (_: Exception) {
            1.0f
        }
        return animScale == 0f
    }

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 1_200L
        private val SAFE_INSET_TYPES: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        } else {
            0
        }
    }
}
