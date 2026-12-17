/*
 * CyberSentinel: full-screen emergency warning drawn over the phone's dialer (SYSTEM_ALERT_WINDOW).
 *
 * During a real call the user is looking at the system phone app, not CyberSentinel, so an in-app
 * alert is invisible. This window covers the dialer with one clear instruction ("Stop!"), three
 * numbered steps and the actions that matter: Hang up, Call 1930, or dismiss ("I know this caller").
 * Saffron design tokens; text follows the app language (Hindi / English / Marathi).
 */

package com.example.scamcallmonitor.alerts

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.scamcallmonitor.services.call.CallHangUp
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.utils.AppLogger

object ScamOverlayManager {

    // Saffron tokens (Android View colours; same values as ui.CsColors)
    private const val BG = "#14110F"
    private const val SURFACE_RAISED = "#28221D"
    private const val TEXT_PRIMARY = "#FFF7ED"
    private const val TEXT_SECONDARY = "#D6CEC4"
    private const val ACCENT = "#F59E0B"
    private const val ON_ACCENT = "#14110F"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun overlayPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Scam detected on the current call. */
    fun showScamAlert(context: Context, scorePercent: Int, tactic: String, callerNumber: String) {
        val s = AppLanguageState.strings(context)
        show(
            context,
            badge = s.liveScamBadge,
            score = "$scorePercent%",
            title = tactic.ifBlank { s.threatTitle },
            caller = callerNumber.ifBlank { s.unknownNumber }
        )
    }

    /** OTP SMS arrived while on a call with an unknown number. */
    fun showOtpAlert(context: Context, maskedCode: String, smsSender: String, callerNumber: String) {
        val s = AppLanguageState.strings(context)
        show(
            context,
            badge = "${s.otpHeadline} · $maskedCode",
            score = null,
            title = s.otpBody,
            caller = "${callerNumber.ifBlank { s.unknownNumber }} · SMS: $smsSender"
        )
    }

    fun dismiss(context: Context) {
        val appCtx = context.applicationContext
        mainHandler.post { removeNow(appCtx) }
    }

    private fun show(context: Context, badge: String, score: String?, title: String, caller: String) {
        val appCtx = context.applicationContext
        if (!canDrawOverlays(appCtx)) {
            AppLogger.w("OVERLAY", "Overlay permission not granted; falling back to notification only.")
            return
        }
        mainHandler.post {
            removeNow(appCtx)
            try {
                val view = buildView(appCtx, AppLanguageState.strings(appCtx), badge, score, title, caller)
                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.addView(view, layoutParams())
                overlayView = view
                AppLogger.i("OVERLAY", "Emergency warning shown: $title")
            } catch (e: Exception) {
                AppLogger.e("OVERLAY", "Failed to add overlay: ${e.message}", e)
            }
        }
    }

    private fun removeNow(context: Context) {
        val view = overlayView ?: return
        overlayView = null
        try {
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        } catch (e: Exception) {
            AppLogger.d("OVERLAY", "removeView failed: ${e.message}")
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.OPAQUE
    ).apply { gravity = Gravity.TOP }

    private fun buildView(
        context: Context,
        s: AppStrings,
        badge: String,
        score: String?,
        title: String,
        caller: String
    ): View {
        val gutter = dp(context, 22)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(BG))
        }

        // --- Saffron header panel ---
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // The window is laid out from the very top edge: clear the status bar first.
            setPadding(gutter, statusBarHeight(context) + dp(context, 20), gutter, dp(context, 24))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(ACCENT))
                cornerRadii = FloatArray(8) { i -> if (i >= 4) dp(context, 32).toFloat() else 0f }
            }
        }
        val badgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        badgeRow.addView(
            text(context, badge, 13f, ON_ACCENT, bold = true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (score != null) badgeRow.addView(text(context, score, 15f, ON_ACCENT, bold = true))
        header.addView(badgeRow)
        header.addView(text(context, s.stop, 60f, ON_ACCENT, bold = true).apply { setPadding(0, dp(context, 6), 0, 0) })
        header.addView(text(context, title, 24f, ON_ACCENT, bold = true).apply { setLineSpacing(0f, 1.1f) })
        header.addView(
            text(context, caller, 15f, ON_ACCENT, bold = false).apply {
                setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 14).toFloat()
                    setColor(Color.argb(26, 20, 17, 15))
                }
            },
            marginTop(context, 12)
        )
        root.addView(header)

        // --- Do this now ---
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(gutter, dp(context, 20), gutter, 0)
        }
        body.addView(text(context, s.doThisNow, 13f, TEXT_SECONDARY, bold = true))
        listOf(s.step1, s.step2, s.step3).forEachIndexed { i, step ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 14))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 18).toFloat()
                    setColor(Color.parseColor(SURFACE_RAISED))
                }
            }
            row.addView(
                text(context, "${i + 1}", 22f, ACCENT, bold = true),
                LinearLayout.LayoutParams(dp(context, 32), ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            row.addView(text(context, step, 17f, TEXT_PRIMARY, bold = true))
            body.addView(row, marginTop(context, 10))
        }
        root.addView(body)

        // --- Actions ---
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(gutter, dp(context, 20), gutter, dp(context, 28))
        }
        actions.addView(
            button(context, s.hangUp, fill = TEXT_PRIMARY, textColor = ON_ACCENT, stroke = null) {
                CallHangUp.endActiveCall(context)
                ScamAlertNotificationManager.dismissAlert(context)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 60))
        )
        actions.addView(
            button(context, s.call1930, fill = null, textColor = TEXT_PRIMARY, stroke = ACCENT) {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:1930")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (e: Exception) {
                    AppLogger.e("OVERLAY", "Could not open dialer for 1930: ${e.message}")
                }
                ScamAlertNotificationManager.dismissAlert(context)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 52)).apply { topMargin = dp(context, 10) }
        )
        actions.addView(
            button(context, s.iKnowCaller, fill = null, textColor = TEXT_SECONDARY, stroke = null) {
                SpokenAlertManager.stop()
                removeNow(context)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48)).apply { topMargin = dp(context, 6) }
        )
        root.addView(actions)

        return ScrollView(context).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor(BG))
            addView(root)
        }
    }

    private fun text(context: Context, value: String, sizeSp: Float, colorHex: String, bold: Boolean) =
        TextView(context).apply {
            text = value
            setTextColor(Color.parseColor(colorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun button(
        context: Context,
        label: String,
        fill: String?,
        textColor: String,
        stroke: String?,
        onClick: () -> Unit
    ) = Button(context).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor(textColor))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.DEFAULT_BOLD
        stateListAnimator = null
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 18).toFloat()
            setColor(if (fill != null) Color.parseColor(fill) else Color.TRANSPARENT)
            if (stroke != null) setStroke(dp(context, 2), Color.parseColor(stroke))
        }
        setOnClickListener { onClick() }
    }

    private fun marginTop(context: Context, value: Int) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(context, value) }

    @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun statusBarHeight(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dp(context, 28)
    }

    private fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()
}
