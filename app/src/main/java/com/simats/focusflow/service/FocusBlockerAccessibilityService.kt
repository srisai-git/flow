package com.simats.focusflow.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import com.simats.focusflow.data.repository.ProductivityRepository
import com.simats.focusflow.data.session.BlockedAppsManager
import com.simats.focusflow.ui.viewmodel.TimerMode
import com.simats.focusflow.utils.UsageStatsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusBlockerAccessibilityService : AccessibilityService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private val repository = ProductivityRepository()
    private val handler = Handler(Looper.getMainLooper())
    private var lastLogTimestamp = 0L

    override fun onServiceConnected() {
        try {
            super.onServiceConnected()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event == null) return
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            return
        }

        val timerState = FocusTimerService.timerStateFlow.value
        val inProtectedSession = timerState.currentMode == TimerMode.FOCUS || timerState.isMidSessionBreakActive
        if (!timerState.isRunning || !inProtectedSession || !timerState.isStrictFocus) {
            return
        }

        val blockedAppsManager = BlockedAppsManager.getInstance(applicationContext)
        val eventPkg = event.packageName?.toString()
        val rootPkg = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null }

        val targetPkg = when {
            rootPkg != null && !isAllowedPackage(rootPkg) && blockedAppsManager.isAppBlocked(rootPkg) -> rootPkg
            eventPkg != null && !isAllowedPackage(eventPkg) && blockedAppsManager.isAppBlocked(eventPkg) -> eventPkg
            else -> null
        }

        if (targetPkg != null) {
            val blockedLabel = UsageStatsHelper.getAppLabel(applicationContext, targetPkg)
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolation = true
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolationFlow.value = true
            com.simats.focusflow.ui.viewmodel.TimerViewModel.sessionViolationReason = "Blocked app opened: $blockedLabel"
            performGlobalAction(GLOBAL_ACTION_HOME)

            handler.postDelayed({
                val activePkg = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null }
                if (activePkg != null && !isAllowedPackage(activePkg) && blockedAppsManager.isAppBlocked(activePkg)) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }, 150L)

            handler.postDelayed({
                val activePkg = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null }
                if (activePkg != null && !isAllowedPackage(activePkg) && blockedAppsManager.isAppBlocked(activePkg)) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }, 350L)

            val now = System.currentTimeMillis()
            if (now - lastLogTimestamp > 15000L) {
                lastLogTimestamp = now
                val activeUid = timerState.activeUserId
                val appLabel = UsageStatsHelper.getAppLabel(applicationContext, targetPkg)
                val cat = UsageStatsHelper.categorizePackage(targetPkg, appLabel, applicationContext)
                serviceScope.launch(Dispatchers.IO) {
                    repository.logDistraction(
                        userId = activeUid,
                        reason = "Blocked app opened: $appLabel",
                        category = cat,
                        durationSeconds = 0
                    )
                }
            }
        }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun isBrowserPackage(pkg: String): Boolean {
        return pkg == "com.android.chrome" ||
            pkg == "org.mozilla.firefox" ||
            pkg == "com.microsoft.emmx" ||
            pkg == "com.brave.browser" ||
            pkg == "com.sec.android.app.sbrowser" ||
            pkg == "com.heytap.browser"
    }

    private fun extractBrowserUrl(browserPkg: String): String? {
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return null
        val viewIds = listOf(
            "$browserPkg:id/url_bar",
            "com.android.chrome:id/url_bar",
            "com.microsoft.emmx:id/url_bar",
            "com.brave.browser:id/url_bar",
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view"
        )
        for (id in viewIds) {
            val nodes = try { root.findAccessibilityNodeInfosByViewId(id) } catch (_: Exception) { null }
            val text = nodes?.firstOrNull()?.text?.toString()
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private fun isAllowedPackage(pkg: String): Boolean {
        if (pkg == applicationContext.packageName) return true
        if (pkg == "com.android.systemui") return true
        if (BlockedAppsManager.isSystemOrEssentialPackage(applicationContext, pkg)) return true
        return false
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        serviceJob.cancel()
    }

    object PermissionGuard {
        @Volatile
        var accessibilityPromptShown: Boolean = false
    }

    companion object {
        fun isAccessibilityServiceEnabled(context: Context): Boolean {
            try {
                val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
                val enabledList = am?.getEnabledAccessibilityServiceList(
                    android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
                )
                if (enabledList?.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName } == true) {
                    return true
                }
            } catch (_: Exception) {}

            val expectedComponentName = ComponentName(context, FocusBlockerAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val colonSplitter = TextUtils.SimpleStringSplitter(':')
            colonSplitter.setString(enabledServices)
            val expectedFlat = expectedComponentName.flattenToString()
            while (colonSplitter.hasNext()) {
                val componentNameString = colonSplitter.next()
                val enabledComponent = ComponentName.unflattenFromString(componentNameString)
                if ((enabledComponent != null && enabledComponent == expectedComponentName) ||
                    componentNameString.equals(expectedFlat, ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }

        fun openAccessibilitySettings(context: Context, force: Boolean = false) {
            if (!force && (PermissionGuard.accessibilityPromptShown || isAccessibilityServiceEnabled(context))) {
                return
            }
            PermissionGuard.accessibilityPromptShown = true
            try {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }
}
