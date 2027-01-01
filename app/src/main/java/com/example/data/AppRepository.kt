package com.example.data

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class EssentialShortcut {
    PHONE,
    MESSAGES,
    CAMERA,
    BROWSER,
}

@Immutable
data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val iconBitmap: ImageBitmap?,
    val isSystemApp: Boolean,
)

class AppRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    fun getCachedApps(): List<InstalledApp> = cachedAppList

    /**
     * Loads installed launchable apps quickly with process-wide in-memory caching.
     * Icons are pre-rasterized ONCE on Dispatchers.IO into compact 108px ImageBitmaps so
     * LazyVerticalGrid scrolls smoothly at 60-120fps without Coil/Drawable decoding jank.
     */
    suspend fun loadInstalledApps(
        forceRefresh: Boolean = false,
        onPartialList: ((List<InstalledApp>) -> Unit)? = null,
    ): List<InstalledApp> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        // Use flags = 0 (skip GET_META_DATA) for dramatically faster queries on large app lists
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

        val myPackage = context.packageName
        val deduped = resolveInfos
            .asSequence()
            .filter { it.activityInfo?.packageName != null && it.activityInfo.packageName != myPackage }
            .distinctBy { it.activityInfo.packageName }
            .toList()

        val currentKeySet = deduped.mapTo(HashSet(deduped.size)) {
            "${it.activityInfo.packageName}/${it.activityInfo.name.orEmpty()}"
        }

        if (!forceRefresh && cachedAppList.isNotEmpty() && currentKeySet == cachedPackageKeys) {
            return@withContext cachedAppList
        }

        // Remove stale uninstalled icons from bitmap cache
        val livePackages = deduped.mapTo(HashSet(deduped.size)) { it.activityInfo.packageName }
        iconBitmapCache.keys.removeAll { it !in livePackages }

        // Phase 1: Fast label-only pass so the drawer is populated immediately on cold start
        val labelMap = HashMap<String, String>(deduped.size)
        val initialList = ArrayList<InstalledApp>(deduped.size)
        for (info in deduped) {
            val pkg = info.activityInfo.packageName
            val appInfo = info.activityInfo.applicationInfo
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val label = runCatching { info.loadLabel(packageManager).toString() }
                .getOrDefault(pkg)
                .ifBlank { pkg }
            labelMap[pkg] = label
            initialList.add(
                InstalledApp(
                    packageName = pkg,
                    activityName = info.activityInfo.name.orEmpty(),
                    label = label,
                    iconBitmap = iconBitmapCache[pkg],
                    isSystemApp = isSystem,
                )
            )
        }
        initialList.sortBy { it.label.lowercase() }

        // If some icons aren't cached yet, emit labels right away so the user never sees a blank drawer
        val missingCount = initialList.count { it.iconBitmap == null }
        if (missingCount > 0 && onPartialList != null) {
            cachedAppList = initialList
            onPartialList(initialList)
        }

        // Phase 2: Rasterize only missing icons into crisp 108px ImageBitmaps once
        val infoByPkg = deduped.associateBy { it.activityInfo.packageName }
        val finalList = initialList.map { app ->
            val cached = iconBitmapCache[app.packageName]
            if (cached != null) {
                if (app.iconBitmap === cached) app else app.copy(iconBitmap = cached)
            } else {
                val info = infoByPkg[app.packageName]
                val rendered = if (info != null) {
                    runCatching {
                        val drawable = info.loadIcon(packageManager)
                        drawableToImageBitmap(drawable, ICON_BITMAP_SIZE_PX)
                    }.getOrNull()
                } else null
                if (rendered != null) {
                    iconBitmapCache[app.packageName] = rendered
                }
                app.copy(iconBitmap = rendered)
            }
        }

        cachedPackageKeys = currentKeySet
        cachedAppList = finalList
        finalList
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            val bmp = drawable.bitmap
            return if (bmp.width > sizePx || bmp.height > sizePx) {
                Bitmap.createScaledBitmap(bmp, sizePx, sizePx, true).asImageBitmap()
            } else {
                bmp.asImageBitmap()
            }
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }

    fun launchApp(packageName: String): Boolean {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun uninstallApp(packageName: String): Boolean {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchEssentialShortcut(shortcut: EssentialShortcut): Boolean {
        val intent = when (shortcut) {
            EssentialShortcut.PHONE -> Intent(Intent.ACTION_DIAL)
            EssentialShortcut.MESSAGES -> Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MESSAGING)
            }
            EssentialShortcut.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            EssentialShortcut.BROWSER -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            if (shortcut == EssentialShortcut.MESSAGES) {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("sms:")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        }
    }

    fun isDefaultLauncher(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            } else {
                isLegacyDefaultLauncher()
            }
        } else {
            isLegacyDefaultLauncher()
        }
    }

    private fun isLegacyDefaultLauncher(): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun createHomeSettingsIntent(): Intent {
        return Intent(Settings.ACTION_HOME_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createFallbackSettingsIntent(): Intent {
        return Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openDefaultLauncherSettings(): Boolean {
        val openedHome = runCatching {
            context.startActivity(createHomeSettingsIntent())
            true
        }.getOrDefault(false)
        if (openedHome) return true
        return runCatching {
            context.startActivity(createFallbackSettingsIntent())
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val ICON_BITMAP_SIZE_PX = 108
        private val iconBitmapCache = ConcurrentHashMap<String, ImageBitmap>()
        @Volatile private var cachedAppList: List<InstalledApp> = emptyList()
        @Volatile private var cachedPackageKeys: Set<String> = emptySet()
    }
}
