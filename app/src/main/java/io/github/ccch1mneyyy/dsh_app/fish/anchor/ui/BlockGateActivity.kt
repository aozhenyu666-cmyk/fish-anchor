package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LockTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector

/**
 * Minimal calm ice-blue native block gate (Master A).
 * Shown ONLY when an entertainment or hybrid buffer app hits ThreeTierLockEngine limits.
 * No red scare boxes, no clutter — 1 primary black exit + 1 light bank redemption link.
 */
class BlockGateActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { pkg.substringAfterLast('.') }
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty().ifBlank { "当前时段受守卫保护" }
        val tier = intent.getStringExtra(EXTRA_TIER).orEmpty()

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(48), dp(24), dp(48))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#C7DDF2"), Color.parseColor("#F5F6F8"), Color.parseColor("#F5F6F8")),
            )
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.WHITE)
            }
            elevation = dp(6).toFloat()
        }

        val eyebrow = TextView(this).apply {
            text = if (tier == LockTier.BUFFER_TIMED.code) "混合型应用 · 限时通行" else "娱乐守卫 · 暂停进入"
            setTextColor(Color.parseColor("#838B9A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        val title = TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#14171F"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            paint.isFakeBoldText = true
            setPadding(0, dp(8), 0, dp(8))
        }
        val desc = TextView(this).apply {
            text = reason
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#4E5563"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, 0, 0, dp(22))
        }

        val primaryBtn = TextView(this).apply {
            text = "返回「此刻」继续推进"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#14171F"))
            }
            setOnClickListener {
                startActivity(
                    Intent(this@BlockGateActivity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    },
                )
                finish()
            }
        }

        val redeemLink = TextView(this).apply {
            text = "用时间银行兑换 5 分钟临时通行（余额 ${NextPrefs.breakBankMin(this@BlockGateActivity)}m）"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#2563EB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(8), dp(18), dp(8), dp(6))
            setOnClickListener {
                attemptRedeem(pkg, label)
            }
        }

        card.addView(eyebrow)
        card.addView(title)
        card.addView(desc)
        card.addView(primaryBtn)
        card.addView(redeemLink)
        root.addView(card)
        setContentView(root)
        setupLightSystemBars()
    }

    private fun setupLightSystemBars() {
        if (isFinishing || isDestroyed) return
        runCatching {
            val w = window ?: return
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.parseColor("#C7DDF2")
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.parseColor("#F5F6F8")
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.decorView.post {
                    if (isFinishing || isDestroyed) return@post
                    runCatching {
                        w.insetsController?.let { ic ->
                            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            ic.setSystemBarsAppearance(mask, mask)
                        }
                    }
                }
            }
        }
    }

    private fun attemptRedeem(pkg: String, label: String) {
        val policy = RuntimePolicyStore.load(this)
        val dayMode = RuntimePolicyStore.currentDayMode(this)
        val bank = NextPrefs.breakBankMin(this)
        val entSec = UsageStatsCollector.getTodayTotalEntertainmentSec(this)
        val quote = RewardRedemptionEngine.quote(
            requestedPassMin = 5,
            currentBankMin = bank,
            dayMode = dayMode,
            policy = policy,
            entTotalTodaySec = entSec,
            globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(this),
        )
        if (!quote.allowed) {
            Toast.makeText(this, quote.rejectReason, Toast.LENGTH_LONG).show()
            return
        }
        NextPrefs.addBreakBankMin(this, -quote.bankCostMin)
        EntertainmentFreezeController.grantSingleAppPass(this, pkg, quote.grantedPassMin, quote.cooldownAfterMin) { _, msg ->
            runOnUiThread {
                Toast.makeText(this, "$label：$msg（扣 ${quote.bankCostMin}m 银行）", Toast.LENGTH_SHORT).show()
                packageManager.getLaunchIntentForPackage(pkg)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { startActivity(it) }
                }
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_PKG = "extra_pkg"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_DECISION_KIND = "extra_decision_kind"
        const val EXTRA_TIER = "extra_tier"
    }
}
