package com.tomicam.tv

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

internal const val OPEN_FLOATING_CONTROLS = "com.tomicam.tv.action.FLOATING_CONTROLS"

class FloatingControlsShortcut : AccessibilityService() {
    override fun onServiceConnected() = openControls()

    // Android TV toggles the selected service when its remote shortcut is pressed.
    override fun onUnbind(intent: Intent?): Boolean {
        openControls()
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    private fun openControls() = sendBroadcast(Intent(OPEN_FLOATING_CONTROLS).setPackage(packageName))
}
