package ru.kivi.dom

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo

data class AppEntry(
    val component: ComponentName,
    val label: String
) {
    val key: String get() = component.flattenToString()
}

object AppRepository {

    /**
     * Служебные пакеты вендора: живут в priv-app, объявляют себя TV-приложениями,
     * но нужны только заводу и сервисменам.
     */
    private val HIDDEN_PACKAGES = setOf(
        "com.airoha.android.bluetoothlegatt",
        "com.airoha.btd",
        "mediatek.factorymenu.ui",
        "com.mediatek.tv.service",
        "com.mediatek.wwtv.webview",
        "com.android.deskclock",
        "com.android.documentsui"
    )

    /**
     * Собирает приложения для лаунчера.
     *
     * Правила:
     *  - TV-приложения (LEANBACK_LAUNCHER) берём всегда, обычные (LAUNCHER) — только не системные;
     *  - на один пакет — одна карточка, приоритет у TV-активности;
     *  - приложения без человеческого названия (label пустой или равен имени пакета) не показываем:
     *    это заглушки вроде NetflixLauncher, которые иначе висят как «com.mstar.netflixobserver».
     */
    fun load(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val best = LinkedHashMap<String, Scored>()

        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, score = 2, onlyNonSystem = false, self = context.packageName, out = best)
        collect(pm, Intent.CATEGORY_LAUNCHER, score = 1, onlyNonSystem = true, self = context.packageName, out = best)

        return best.values
            .map { it.entry }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    private class Scored(val entry: AppEntry, val score: Int)

    private fun collect(
        pm: PackageManager,
        category: String,
        score: Int,
        onlyNonSystem: Boolean,
        self: String,
        out: LinkedHashMap<String, Scored>
    ) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val resolved: List<ResolveInfo> = try {
            pm.queryIntentActivities(intent, 0)
        } catch (t: Throwable) {
            emptyList()
        }

        for (info in resolved) {
            val activity = info.activityInfo ?: continue
            val pkg = activity.packageName ?: continue
            if (pkg == self) continue
            if (pkg in HIDDEN_PACKAGES) continue

            if (onlyNonSystem) {
                val app = activity.applicationInfo
                val isSystem = app != null && (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (isSystem) continue
            }

            val name = activity.name ?: continue
            val label = try {
                info.loadLabel(pm)?.toString()?.trim().orEmpty()
            } catch (t: Throwable) {
                ""
            }
            if (label.isEmpty() || label.equals(pkg, ignoreCase = true)) continue

            val existing = out[pkg]
            if (existing != null && existing.score >= score) continue

            out[pkg] = Scored(AppEntry(ComponentName(pkg, name), label), score)
        }
    }
}
