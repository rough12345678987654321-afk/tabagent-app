package com.tabagent.app.a11y

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Zero-polling idle AccessibilityService.
 * Executes Tier 0 global navigation and split-screen primitives in <15 ms.
 */
class TabAgentAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: TabAgentAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Zero-polling idle in Sprint 1
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun runGlobal(actionId: Int): Boolean = performGlobalAction(actionId)
}
