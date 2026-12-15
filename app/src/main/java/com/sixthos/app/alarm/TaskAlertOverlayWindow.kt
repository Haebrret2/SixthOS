package com.sixthos.app.alarm

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.sixthos.app.MainActivity
import com.sixthos.app.R
import com.sixthos.app.data.AlarmCategory
import com.sixthos.app.data.AlarmOccurrence

/**
 * Pure native Android WindowManager floating overlay banner (TYPE_APPLICATION_OVERLAY).
 * Renders reliably over YouTube, browsers, games, and the launcher on Android 15 (Infinix Zero 40)
 * with zero Compose lifecycle issues inside a foreground Service.
 */
internal class TaskAlertOverlayWindow {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var progressAnimator: ValueAnimator? = null
    private var tickRunnable: Runnable? = null

    fun show(
        context: Context,
        occurrence: AlarmOccurrence,
        durationMs: Long,
        onDismissClick: () -> Unit,
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            dismissInternal()
            runCatching {
                val appCtx = context.applicationContext
                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val density = appCtx.resources.displayMetrics.density
                fun dp(v: Int): Int = (v * density).toInt()

                val boldFont: Typeface? = runCatching {
                    ResourcesCompat.getFont(appCtx, R.font.ibm_plex_arabic_bold)
                }.getOrNull()
                val medFont: Typeface? = runCatching {
                    ResourcesCompat.getFont(appCtx, R.font.ibm_plex_arabic_medium)
                }.getOrNull()

                val container = FrameLayout(appCtx).apply {
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(18), dp(14), dp(18), dp(10))
                }

                val accentColor = Color.parseColor(
                    when (occurrence.category) {
                        AlarmCategory.DAWN -> "#F59E0B"
                        AlarmCategory.NAP -> "#A78BFA"
                        AlarmCategory.WORKOUT -> "#10B981"
                        AlarmCategory.READING -> "#F472B6"
                        AlarmCategory.CYBER -> "#38BDF8"
                        AlarmCategory.CUSTOM -> "#2DD4BF"
                        AlarmCategory.STUDY -> "#5B7CFA"
                    },
                )
                fun accentAlpha(alpha: Int): Int = Color.argb(
                    alpha,
                    Color.red(accentColor),
                    Color.green(accentColor),
                    Color.blue(accentColor),
                )

                val cardBg = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.parseColor("#F5141B2D"), Color.parseColor("#F70B0F1A")),
                ).apply {
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(1) + 1, accentAlpha(0x88))
                }

                val card = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    background = cardBg
                    elevation = dp(18).toFloat()
                    setPadding(dp(20), dp(18), dp(20), dp(18))
                }

                // Top Row: Badge + Live Auto-Stop Countdown
                val topRow = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                }
                val badgeBg = GradientDrawable().apply {
                    cornerRadius = dp(50).toFloat()
                    setColor(accentAlpha(0x2A))
                }
                val badgeText = TextView(appCtx).apply {
                    text = occurrence.categoryLabel
                    setTextColor(accentColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = boldFont ?: Typeface.DEFAULT_BOLD
                    background = badgeBg
                    setPadding(dp(12), dp(5), dp(12), dp(5))
                }
                // Reserve space for the countdown even at the phone's larger font scale.
                badgeText.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginEnd = dp(10) }
                val countdownText = TextView(appCtx).apply {
                    text = appCtx.getString(R.string.alarm_countdown, (durationMs / 1000L).coerceAtLeast(1))
                    setTextColor(Color.parseColor("#34D399"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = boldFont ?: Typeface.DEFAULT_BOLD
                }
                topRow.addView(badgeText)
                topRow.addView(countdownText)
                card.addView(topRow)

                // Task Title
                val titleView = TextView(appCtx).apply {
                    text = occurrence.label
                    setTextColor(Color.parseColor("#F8FAFC"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = boldFont ?: Typeface.DEFAULT_BOLD
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(10) }
                }
                card.addView(titleView)

                // Optional Subtitle
                if (occurrence.subtitle.isNotBlank()) {
                    val subView = TextView(appCtx).apply {
                        text = occurrence.subtitle
                        setTextColor(Color.parseColor("#94A3B8"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = medFont ?: Typeface.DEFAULT
                        maxLines = 3
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = dp(4) }
                    }
                    card.addView(subView)
                }

                // 10-Second Animated Progress Bar
                val barTrackBg = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(Color.parseColor("#22FFFFFF"))
                }
                val barFillBg = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(accentColor)
                }
                val barTrack = FrameLayout(appCtx).apply {
                    background = barTrackBg
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(5),
                    ).apply { topMargin = dp(14) }
                }
                val barFill = View(appCtx).apply {
                    background = barFillBg
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                }
                barTrack.addView(barFill)
                card.addView(barTrack)

                // Action Buttons Row: Instant Dismiss + Open App
                val btnRow = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(16) }
                }

                val dismissBtnBg = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#EF4444"))
                }
                val dismissBtn = TextView(appCtx).apply {
                    text = "إيقاف فوري"
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = boldFont ?: Typeface.DEFAULT_BOLD
                    background = dismissBtnBg
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f).apply {
                        marginEnd = dp(10)
                    }
                    setOnClickListener {
                        onDismissClick()
                    }
                }

                val openBtnBg = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#24FFFFFF"))
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                val openBtn = TextView(appCtx).apply {
                    text = "فتح التطبيق"
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#F4F6FA"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = medFont ?: Typeface.DEFAULT_BOLD
                    background = openBtnBg
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        onDismissClick()
                        val launch = Intent(appCtx, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra("openToday", true)
                        }
                        runCatching { appCtx.startActivity(launch) }
                    }
                }

                btnRow.addView(dismissBtn)
                btnRow.addView(openBtn)
                card.addView(btnRow)

                container.addView(
                    card,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                    ),
                )

                val overlayType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

                // WindowManager overlays have no Activity to call setShowWhenLocked on.
                @Suppress("DEPRECATION")
                val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED

                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    flags,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(38) // Safely below Infinix Zero 40 punch-hole status bar
                }

                wm.addView(container, lp)
                windowManager = wm
                rootView = container

                card.alpha = 0f
                card.translationY = -dp(22).toFloat()
                card.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()

                // Smooth shrinking 10-second bar animation
                barTrack.post drawBar@{
                    if (rootView !== container) return@drawBar
                    val fullW = barTrack.width.coerceAtLeast(1)
                    progressAnimator = ValueAnimator.ofInt(fullW, 0).apply {
                        duration = durationMs.coerceAtLeast(1000L)
                        interpolator = LinearInterpolator()
                        addUpdateListener { anim ->
                            val params = barFill.layoutParams
                            params.width = (anim.animatedValue as Int).coerceAtLeast(0)
                            barFill.layoutParams = params
                        }
                        start()
                    }
                }

                // Live 1-second remaining text updater
                val startAt = SystemClock.elapsedRealtime()
                val updater = object : Runnable {
                    override fun run() {
                        val remSec = ((durationMs - (SystemClock.elapsedRealtime() - startAt) + 999L) / 1000L)
                            .coerceAtLeast(0L)
                        countdownText.text = if (remSec > 0L) appCtx.getString(R.string.alarm_countdown, remSec) else "انتهى"
                        if (remSec > 0L && rootView != null) {
                            mainHandler.postDelayed(this, 500L)
                        }
                    }
                }
                tickRunnable = updater
                mainHandler.post(updater)
            }.onFailure { dismissInternal() }
        }
    }

    fun dismiss() {
        // This handler belongs to this service instance only.
        mainHandler.removeCallbacksAndMessages(null)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dismissInternal()
        } else {
            mainHandler.post { dismissInternal() }
        }
    }

    private fun dismissInternal() {
        tickRunnable?.let { mainHandler.removeCallbacks(it) }
        tickRunnable = null
        progressAnimator?.cancel()
        progressAnimator = null
        val v = rootView
        val wm = windowManager
        rootView = null
        windowManager = null
        if (v != null && wm != null) {
            runCatching { wm.removeViewImmediate(v) }
        }
    }
}
