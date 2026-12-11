package dev.ma.app.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class AppEntry(val packageName: String, val label: String)

class InstalledApps(private val context: Context) {
    private val pm: PackageManager get() = context.packageManager
    private val icons = LruCache<String, ImageBitmap>(256)

    private val _list = MutableStateFlow<List<AppEntry>?>(null)
    /** Apps that have a launcher icon. Null while the first scan runs. */
    val list: StateFlow<List<AppEntry>?> = _list

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val home = homePackage()
        _list.value = query(launcher)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName && it != home }
            .map { AppEntry(it, label(it)) }
            .sortedBy { it.label.lowercase() }
    }

    fun label(pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    fun cachedIcon(pkg: String): ImageBitmap? = icons.get(pkg)

    suspend fun icon(pkg: String): ImageBitmap? = icons.get(pkg) ?: withContext(Dispatchers.IO) {
        runCatching { pm.getApplicationIcon(pkg).toBitmap(112, 112).asImageBitmap() }
            .getOrNull()?.also { icons.put(pkg, it) }
    }

    fun homePackage(): String? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }

    private fun query(intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
        }
}
