package com.fiqsky.catcontact.util

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.data.local.AppPreferences
import kotlin.math.hypot

object SplashRevealHelper {

    enum class RevealOrigin {
        BOTTOM_LEFT,
        BOTTOM_RIGHT,
        TOP_LEFT,
        TOP_RIGHT,
        CENTER
    }

    private const val GREETING_FADE_IN_MILLIS = 220L
    private const val GREETING_HOLD_MILLIS = 480L
    private const val REVEAL_DURATION_MILLIS = 550L

    fun attachCircularColorExit(
        activity: Activity,
        splashScreen: SplashScreen,
        contentRoot: View,
        appPreferences: AppPreferences
    ) {
        val splashColor = ContextCompat.getColor(activity, R.color.splash_start_bg)
        val appBgColor = ContextCompat.getColor(activity, R.color.md_theme_background)
        val greetings = activity.resources.getStringArray(R.array.splash_greetings).toList()

        splashScreen.setOnExitAnimationListener { splashProvider ->
            runCatching {
                splashProvider.iconView.isVisible = false
            }

            if (contentRoot.isAttachedToWindow && contentRoot.width > 0 && contentRoot.height > 0) {
                showGreetingThenReveal(
                    activity = activity,
                    contentRoot = contentRoot,
                    splashColor = splashColor,
                    appBgColor = appBgColor,
                    greetings = greetings,
                    appPreferences = appPreferences,
                    onRemoveSystemSplash = { splashProvider.remove() }
                )
            } else {
                contentRoot.doOnLayout {
                    showGreetingThenReveal(
                        activity = activity,
                        contentRoot = contentRoot,
                        splashColor = splashColor,
                        appBgColor = appBgColor,
                        greetings = greetings,
                        appPreferences = appPreferences,
                        onRemoveSystemSplash = { splashProvider.remove() }
                    )
                }
            }
        }
    }

    private fun showGreetingThenReveal(
        activity: Activity,
        contentRoot: View,
        splashColor: Int,
        appBgColor: Int,
        greetings: List<String>,
        appPreferences: AppPreferences,
        onRemoveSystemSplash: () -> Unit
    ) {
        val parentGroup = contentRoot.parent as? ViewGroup
        if (parentGroup == null || !contentRoot.isAttachedToWindow || contentRoot.width <= 0 || contentRoot.height <= 0) {
            onRemoveSystemSplash()
            return
        }

        val greetingOverlay = createGreetingOverlay(
            activity = activity,
            splashColor = splashColor,
            greetingText = pickNextGreeting(appPreferences, greetings)
        )
        parentGroup.addView(greetingOverlay, 0)
        activity.window.decorView.setBackgroundColor(splashColor)
        contentRoot.visibility = View.INVISIBLE

        onRemoveSystemSplash()

        val textView = greetingOverlay.getChildAt(0)
        textView.alpha = 0f
        textView.scaleX = 0.92f
        textView.scaleY = 0.92f
        textView.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(GREETING_FADE_IN_MILLIS)
            .setInterpolator(PathInterpolator(0.4f, 0f, 0.2f, 1f))
            .withEndAction {
                if (activity.isFinishing || activity.isDestroyed || !contentRoot.isAttachedToWindow) {
                    parentGroup.removeView(greetingOverlay)
                    contentRoot.visibility = View.VISIBLE
                    return@withEndAction
                }
                contentRoot.postDelayed({
                    startRevealTransition(
                        activity = activity,
                        parentGroup = parentGroup,
                        greetingOverlay = greetingOverlay,
                        contentRoot = contentRoot,
                        appBgColor = appBgColor,
                        appPreferences = appPreferences
                    )
                }, GREETING_HOLD_MILLIS)
            }
            .start()
    }

    private fun createGreetingOverlay(
        activity: Activity,
        splashColor: Int,
        greetingText: String
    ): FrameLayout {
        val overlay = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(splashColor)
        }

        val label = TextView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                val horizontalMargin = (24 * resources.displayMetrics.density).toInt()
                marginStart = horizontalMargin
                marginEnd = horizontalMargin
            }
            text = greetingText
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.02f
            gravity = Gravity.CENTER
        }

        overlay.addView(label)
        return overlay
    }

    private fun startRevealTransition(
        activity: Activity,
        parentGroup: ViewGroup,
        greetingOverlay: View,
        contentRoot: View,
        appBgColor: Int,
        appPreferences: AppPreferences
    ) {
        if (activity.isFinishing || activity.isDestroyed || !contentRoot.isAttachedToWindow ||
            contentRoot.width <= 0 || contentRoot.height <= 0
        ) {
            parentGroup.removeView(greetingOverlay)
            contentRoot.visibility = View.VISIBLE
            activity.window.decorView.setBackgroundColor(appBgColor)
            return
        }

        val origin = pickNextOrigin(appPreferences)
        val (cx, cy) = computeOriginPoint(origin, contentRoot.width, contentRoot.height)
        val endRadius = hypot(
            maxOf(cx, contentRoot.width - cx).toDouble(),
            maxOf(cy, contentRoot.height - cy).toDouble()
        ).toFloat()

        contentRoot.visibility = View.VISIBLE
        val revealAnimator = ViewAnimationUtils.createCircularReveal(
            contentRoot,
            cx,
            cy,
            0f,
            endRadius
        ).apply {
            duration = REVEAL_DURATION_MILLIS
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    parentGroup.removeView(greetingOverlay)
                    activity.window.decorView.setBackgroundColor(appBgColor)
                }

                override fun onAnimationCancel(animation: Animator) {
                    parentGroup.removeView(greetingOverlay)
                    activity.window.decorView.setBackgroundColor(appBgColor)
                }
            })
        }

        revealAnimator.start()
    }

    fun pickNextOrigin(appPreferences: AppPreferences): RevealOrigin {
        val allOrigins = RevealOrigin.entries
        val lastIndex = appPreferences.lastSplashOriginIndex
        val candidates = if (lastIndex in allOrigins.indices && allOrigins.size > 1) {
            allOrigins.filterIndexed { index, _ -> index != lastIndex }
        } else {
            allOrigins
        }
        val selected = candidates.random()
        appPreferences.lastSplashOriginIndex = selected.ordinal
        return selected
    }

    fun pickNextGreeting(appPreferences: AppPreferences, greetings: List<String>): String {
        if (greetings.isEmpty()) return "Cat Contact.."
        val lastIndex = appPreferences.lastSplashGreetingIndex
        val candidateIndices = if (lastIndex in greetings.indices && greetings.size > 1) {
            greetings.indices.filter { it != lastIndex }
        } else {
            greetings.indices.toList()
        }
        val chosenIndex = candidateIndices.random()
        appPreferences.lastSplashGreetingIndex = chosenIndex
        return greetings[chosenIndex]
    }

    fun computeOriginPoint(origin: RevealOrigin, width: Int, height: Int): Pair<Int, Int> {
        return when (origin) {
            RevealOrigin.BOTTOM_LEFT -> 0 to height
            RevealOrigin.BOTTOM_RIGHT -> width to height
            RevealOrigin.TOP_LEFT -> 0 to 0
            RevealOrigin.TOP_RIGHT -> width to 0
            RevealOrigin.CENTER -> (width / 2) to (height / 2)
        }
    }
}
