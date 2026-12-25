package com.ffaim
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class AimAccessibility : AccessibilityService() {
    companion object { @Volatile var instance: AimAccessibility? = null }
    @Volatile var currentPkg: String = ""
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.let { currentPkg = it.toString() }
        }
    }
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }
    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        val p = Path().apply { moveTo(x1,y1); lineTo(x2,y2) }
        dispatchGesture(GestureDescription.Builder().addStroke(
            GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null)
    }
}
