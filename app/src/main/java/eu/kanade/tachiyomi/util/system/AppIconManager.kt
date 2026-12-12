package eu.kanade.tachiyomi.util.system

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mihon.app.di.appGraph

/**
 * Switches between manifest `<activity-alias>` launcher entries so the user can change
 * the home screen app logo at runtime without restarting the app process.
 */
object AppIconManager {

    private const val ALIAS_PREFIX = "eu.kanade.tachiyomi.icon."

    @Synchronized
    fun apply(context: Context, icon: AppIcon, force: Boolean = false) {
        val packageManager = context.packageManager
        val packageName = context.packageName
        val targetSuffix = icon.aliasSuffix

        if (!force && isAliasEnabled(packageManager, packageName, targetSuffix)) {
            val othersAllDisabled = AppIcon.entries
                .filter { it.aliasSuffix != targetSuffix }
                .none { isAliasEnabled(packageManager, packageName, it.aliasSuffix) }
            if (othersAllDisabled) return
        }

        // Enable the new launcher entry before disabling the previous one so launchers
        // never briefly observe zero active launcher entries.
        setAliasState(packageManager, packageName, targetSuffix, enabled = true)
        AppIcon.entries.forEach { entry ->
            if (entry.aliasSuffix != targetSuffix) {
                setAliasState(packageManager, packageName, entry.aliasSuffix, enabled = false)
            }
        }
    }

    private fun isAliasEnabled(
        packageManager: PackageManager,
        packageName: String,
        aliasSuffix: String,
    ): Boolean {
        val component = ComponentName(packageName, ALIAS_PREFIX + aliasSuffix)
        return when (packageManager.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> aliasSuffix == AppIcon.DEFAULT.aliasSuffix
            else -> false
        }
    }

    private fun setAliasState(
        packageManager: PackageManager,
        packageName: String,
        aliasSuffix: String,
        enabled: Boolean,
    ) {
        val component = ComponentName(packageName, ALIAS_PREFIX + aliasSuffix)
        val currentlyEnabled = isAliasEnabled(packageManager, packageName, aliasSuffix)
        if (enabled == currentlyEnabled) return
        packageManager.setComponentEnabledSetting(
            component,
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            PackageManager.DONT_KILL_APP,
        )
    }
}

/**
 * Re-applies the selected launcher alias after an app update so component state stays consistent.
 */
class AppIconRepairReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val uiPreferences: UiPreferences = appContext.appGraph.uiPreferences
                AppIconManager.apply(appContext, uiPreferences.appIcon.get(), force = true)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
