package com.kbs.applocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.ui.BlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SiteBlockAccessibilityService : AccessibilityService() {

    @Volatile private var blockedDomains: Set<String> = emptySet()
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var lastBlockedDomain: String? = null
    private var lastBlockedTime: Long = 0
    private val BLOCK_COOLDOWN_MS = 10_000L

    // 주요 브라우저별 URL 바 View ID
    private val urlBarViewIds = setOf(
        "com.android.chrome:id/url_bar",
        "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "org.mozilla.fenix:id/mozac_browser_toolbar_url_view",
        "com.microsoft.emmx:id/url_bar",
        "com.brave.browser:id/url_bar",
        "com.opera.browser:id/url_field",
        "com.duckduckgo.mobile.android:id/omnibarTextInput"
    )

    companion object {
        @Volatile var isRunning = false
            private set
    }

    override fun onServiceConnected() {
        isRunning = true

        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 100
        }

        serviceScope.launch {
            AppDatabase.getInstance(this@SiteBlockAccessibilityService)
                .blockedSiteDao()
                .getAll()
                .collectLatest { list ->
                    blockedDomains = list.map { it.domain }.toSet()
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (blockedDomains.isEmpty()) return

        val root = rootInActiveWindow ?: return
        try {
            val url = findUrlFromNode(root) ?: return
            val domain = extractDomain(url) ?: return

            if (blockedDomains.any { domain == it || domain.endsWith(".$it") }) {
                val now = System.currentTimeMillis()
                if (domain == lastBlockedDomain && now - lastBlockedTime < BLOCK_COOLDOWN_MS) return
                lastBlockedDomain = domain
                lastBlockedTime = now
                startActivity(
                    Intent(this, BlockActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(BlockActivity.EXTRA_APP_NAME, domain)
                    }
                )
            } else {
                // 차단 대상이 아닌 URL로 이동하면 쿨다운 초기화
                if (domain != lastBlockedDomain) lastBlockedDomain = null
            }
        } finally {
            root.recycle()
        }
    }

    private fun findUrlFromNode(root: AccessibilityNodeInfo): String? {
        for (viewId in urlBarViewIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            if (nodes.isNotEmpty()) {
                val text = nodes[0].text?.toString()
                nodes.forEach { it.recycle() }
                if (!text.isNullOrBlank()) return text
            }
        }
        return null
    }

    private fun extractDomain(url: String): String? {
        val domain = url
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .lowercase()
            .trim()
        return if (domain.contains(".")) domain else null
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        serviceScope.cancel()
    }
}
