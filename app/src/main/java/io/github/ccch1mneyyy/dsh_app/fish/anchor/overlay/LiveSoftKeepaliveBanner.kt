package io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService

/**
 * Companion Next lightweight top safe-area banner (replaces legacy 3,426-line WindowOverlayGuard).
 * Only shown when Gemini Live disconnects > 30s during an active focus slice.
 * Zero floating command orb, zero penalty lock, zero blocking walls.
 */
object LiveSoftKeepaliveBanner {
    private val main = Handler(Looper.getMainLooper())
    private var bannerView: View? = null
    private var titleTvRef: TextView? = null
    private var subTvRef: TextView? = null

    fun canRender(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun show(context: Context, title: String, subtitle: String) {
        val app = context.applicationContext ?: context
        if (!canRender(app)) return
        main.post {
            if (bannerView != null) {
                titleTvRef?.text = title
                subTvRef?.text = subtitle
                return@post
            }
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            val density = app.resources.displayMetrics.density
            fun dp(v: Int) = (v * density).toInt()

            val card = LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.parseColor("#ECFFFFFF"))
                    setStroke(dp(1), Color.parseColor("#FFFFFFFF"))
                }
                elevation = dp(10).toFloat()
            }

            val textCol = LinearLayout(app).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleTv = TextView(app).apply {
                text = title
                setTextColor(Color.parseColor("#14171F"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                paint.isFakeBoldText = true
            }
            val subTv = TextView(app).apply {
                text = subtitle
                setTextColor(Color.parseColor("#4E5563"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            }
            textCol.addView(titleTv)
            textCol.addView(subTv)
            titleTvRef = titleTv
            subTvRef = subTv
            card.addView(textCol)

            val reconnectBtn = TextView(app).apply {
                text = "重连"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                paint.isFakeBoldText = true
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.parseColor("#14171F"))
                }
                setOnClickListener {
                    dismiss(app)
                    AnchorA11yService.triggerGuidedVisionShortcut(app)
                }
            }
            val closeBtn = TextView(app).apply {
                text = "×"
                setTextColor(Color.parseColor("#838B9A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setPadding(dp(12), dp(4), dp(8), dp(4))
                setOnClickListener { dismiss(app) }
            }
            card.addView(reconnectBtn)
            card.addView(closeBtn)

            val lp = WindowManager.LayoutParams(
                app.resources.displayMetrics.widthPixels - dp(32),
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(48)
            }
            runCatching {
                wm.addView(card, lp)
                bannerView = card
            }
        }
    }

    fun dismiss(context: Context) {
        val app = context.applicationContext ?: context
        main.post {
            val v = bannerView ?: return@post
            bannerView = null
            titleTvRef = null
            subTvRef = null
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            runCatching { wm.removeView(v) }
        }
    }
}
