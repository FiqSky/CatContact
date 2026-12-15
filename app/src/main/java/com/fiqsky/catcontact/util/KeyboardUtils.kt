package com.fiqsky.catcontact.util

import android.app.Activity
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.google.android.material.textfield.TextInputLayout

object KeyboardUtils {

    /**
     * Menutup soft keyboard dan menghapus fokus ketika pengguna menyentuh area lain
     * di luar kolom input (termasuk ikon bawaan TextInputLayout).
     */
    fun dismissOnOutsideTouch(activity: Activity, ev: MotionEvent) {
        if (ev.action != MotionEvent.ACTION_DOWN) return

        val focusedView = activity.currentFocus as? EditText ?: return
        val boundsView = findTargetBoundsView(focusedView)
        val rect = Rect()
        boundsView.getGlobalVisibleRect(rect)

        if (!rect.contains(ev.rawX.toInt(), ev.rawY.toInt())) {
            hideKeyboardAndClearFocus(activity, focusedView)
        }
    }

    fun hideKeyboardAndClearFocus(activity: Activity, focusedView: View? = activity.currentFocus) {
        val targetView = focusedView ?: return
        val contentView = activity.window.decorView.findViewById<ViewGroup>(android.R.id.content)
        contentView?.let {
            it.isFocusable = true
            it.isFocusableInTouchMode = true
            it.requestFocus()
        }
        targetView.clearFocus()
        val imm = activity.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(targetView.windowToken, 0)
    }

    private fun findTargetBoundsView(editText: EditText): View {
        var current: ViewParent? = editText.parent
        var steps = 0
        while (current is View && steps < 4) {
            if (current is TextInputLayout) {
                return current
            }
            current = current.parent
            steps++
        }
        return editText
    }
}
