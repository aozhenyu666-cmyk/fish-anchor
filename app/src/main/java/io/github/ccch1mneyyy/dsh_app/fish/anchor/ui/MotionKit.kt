package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.TextView

import java.util.WeakHashMap

/**
 * Uiverse-inspired native tactile micro-interaction & fluid animation system:
 * - Zero external dependencies, hardware-accelerated ViewPropertyAnimator / ObjectAnimator only.
 * - Respects system reduced-motion (`ANIMATOR_DURATION_SCALE == 0f`) and auto-cancels infinite breathers on detach.
 */
object MotionKit {
    val EASE_OUT_EXPO = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val OVERSHOOT_SPRING = OvershootInterpolator(1.6f)
    private val breathAnimators = WeakHashMap<View, Animator>()
    private val counterAnimators = WeakHashMap<View, Animator>()

    fun areAnimationsEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)

    fun attachSpringPress(view: View, scaleDown: Float = 0.965f) {
        view.setOnTouchListener { v, event ->
            if (!v.isEnabled || !areAnimationsEnabled(v.context)) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    v.animate().cancel()
                    v.animate()
                        .scaleX(scaleDown)
                        .scaleY(scaleDown)
                        .setDuration(80L)
                        .setInterpolator(EASE_OUT_EXPO)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(200L)
                        .setInterpolator(OVERSHOOT_SPRING)
                        .start()
                }
            }
            false
        }
    }

    fun staggerEnter(
        views: List<View>,
        baseDelayMs: Long = 0L,
        stepMs: Long = 28L,
        slideDp: Int = 12,
    ) {
        if (views.isEmpty()) return
        val ctx = views.first().context
        if (!areAnimationsEnabled(ctx)) return
        val offsetPx = ClaudeTheme.dp(ctx, slideDp).toFloat()
        views.forEachIndexed { idx, v ->
            v.animate().cancel()
            v.alpha = 0f
            v.translationY = offsetPx
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(baseDelayMs + idx * stepMs)
                .setDuration(240L)
                .setInterpolator(EASE_OUT_EXPO)
                .start()
        }
    }

    fun startPulseBreath(
        view: View,
        minAlpha: Float = 0.76f,
        periodMs: Long = 1800L,
    ): ObjectAnimator? {
        stopPulseBreath(view)
        if (!areAnimationsEnabled(view.context)) return null
        val anim = ObjectAnimator.ofFloat(view, View.ALPHA, 1f, minAlpha).apply {
            duration = (periodMs / 2L).coerceAtLeast(300L)
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = EASE_OUT_EXPO
        }
        breathAnimators[view] = anim
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                anim.cancel()
                breathAnimators.remove(v)
                v.alpha = 1f
                v.removeOnAttachStateChangeListener(this)
            }
        }
        view.addOnAttachStateChangeListener(listener)
        anim.start()
        return anim
    }

    fun stopPulseBreath(view: View) {
        val prev = breathAnimators.remove(view)
        prev?.cancel()
        view.alpha = 1f
    }

    fun shakeError(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (!areAnimationsEnabled(view.context)) return
        val d8 = ClaudeTheme.dp(view.context, 8).toFloat()
        val d5 = ClaudeTheme.dp(view.context, 5).toFloat()
        val d4 = ClaudeTheme.dp(view.context, 4).toFloat()
        AnimatorSet().apply {
            play(
                ObjectAnimator.ofFloat(
                    view,
                    View.TRANSLATION_X,
                    0f, -d8, d8, -d5, d4, 0f,
                ),
            )
            duration = 300L
            interpolator = EASE_OUT_EXPO
            start()
        }
    }

    fun animateBottomSheetIn(sheetRoot: View) {
        if (!areAnimationsEnabled(sheetRoot.context)) return
        sheetRoot.animate().cancel()
        sheetRoot.translationY = ClaudeTheme.dp(sheetRoot.context, 48).toFloat()
        sheetRoot.alpha = 0.35f
        sheetRoot.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(230L)
            .setInterpolator(EASE_OUT_EXPO)
            .start()
    }

    fun animatePageTransition(container: View) {
        if (!areAnimationsEnabled(container.context)) return
        container.animate().cancel()
        container.translationX = ClaudeTheme.dp(container.context, 14).toFloat()
        container.alpha = 0.2f
        container.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(190L)
            .setInterpolator(EASE_OUT_EXPO)
            .start()
    }

    fun animateNumberCounter(
        tv: TextView,
        target: Int,
        prefix: String = "",
        suffix: String = "",
        durationMs: Long = 300L,
    ) {
        counterAnimators.remove(tv)?.cancel()
        if (target <= 0 || !areAnimationsEnabled(tv.context)) {
            tv.text = "$prefix$target$suffix"
            return
        }
        val anim = ValueAnimator.ofInt(0, target).apply {
            duration = durationMs
            interpolator = EASE_OUT_EXPO
            addUpdateListener { va ->
                tv.text = "$prefix${va.animatedValue as Int}$suffix"
            }
        }
        counterAnimators[tv] = anim
        anim.start()
    }

    // V10 Porcelain Physical Motion Primitives

    fun staggerPorcelainEnter(views: List<View>) {
        if (views.isEmpty()) return
        val ctx = views.first().context
        if (!areAnimationsEnabled(ctx)) return
        val dy = ClaudeTheme.dp(ctx, 16).toFloat()
        views.forEachIndexed { idx, v ->
            v.animate().cancel()
            v.alpha = 0f
            v.translationY = dy
            v.scaleX = 0.985f
            v.scaleY = 0.985f
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(idx * 45L)
                .setDuration(380L)
                .setInterpolator(EASE_OUT_EXPO)
                .start()
        }
    }

    fun animateTicketSwap(card: View, direction: Int, onMidSwap: () -> Unit) {
        val ctx = card.context
        if (!areAnimationsEnabled(ctx)) {
            onMidSwap()
            return
        }
        val shift = ClaudeTheme.dp(ctx, 12) * (if (direction >= 0) 1f else -1f)
        card.animate().cancel()
        card.animate()
            .translationX(-shift)
            .rotation(if (direction >= 0) -0.8f else 0.8f)
            .scaleX(0.975f)
            .scaleY(0.975f)
            .alpha(0.75f)
            .setDuration(125L)
            .setInterpolator(EASE_OUT_EXPO)
            .withEndAction {
                onMidSwap()
                card.translationX = shift
                card.animate()
                    .translationX(0f)
                    .rotation(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(240L)
                    .setInterpolator(OVERSHOOT_SPRING)
                    .start()
            }
            .start()
    }

    fun animateStampSlam(stamp: View) {
        stamp.visibility = View.VISIBLE
        stamp.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        if (!areAnimationsEnabled(stamp.context)) {
            stamp.alpha = 1f
            stamp.scaleX = 1f
            stamp.scaleY = 1f
            stamp.rotation = -4f
            return
        }
        stamp.animate().cancel()
        stamp.alpha = 0f
        stamp.scaleX = 1.7f
        stamp.scaleY = 1.7f
        stamp.rotation = -14f
        stamp.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .rotation(-4f)
            .setDuration(380L)
            .setInterpolator(OVERSHOOT_SPRING)
            .start()
    }

    fun animateBarGrow(barView: View, delayMs: Long = 0L) {
        if (!areAnimationsEnabled(barView.context)) return
        barView.pivotY = barView.height.toFloat().coerceAtLeast(1f)
        barView.scaleY = 0.05f
        barView.alpha = 0.2f
        barView.animate()
            .scaleY(1f)
            .alpha(1f)
            .setStartDelay(delayMs)
            .setDuration(360L)
            .setInterpolator(OVERSHOOT_SPRING)
            .start()
    }
}
