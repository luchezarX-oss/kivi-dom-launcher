package ru.kivi.dom

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Грузит картинку карточки в фоне и держит её в ограниченном LRU-кэше.
 *
 * Порядок как в стоковом лаунчере: сначала пробуем баннер приложения
 * (это широкие картинки 16:9, из-за которых оригинал и выглядит плотнее),
 * и только если баннера нет — обычную иконку.
 */
object IconLoader {

    private const val CACHE_KB = 10 * 1024

    private val cache = object : LruCache<String, Bitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val pending = ConcurrentHashMap<String, MutableList<(Bitmap?) -> Unit>>()
    private val executor: ExecutorService = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun load(
        context: Context,
        entry: AppEntry,
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        callback: (Bitmap?) -> Unit
    ) {
        val key = entry.key + "@" + widthPx + "x" + heightPx + "r" + cornerRadiusPx.toInt()
        val cached = cache.get(key)
        if (cached != null) {
            callback(cached)
            return
        }

        var isFirst = false
        pending.compute(key) { _, list ->
            if (list == null) {
                isFirst = true
                mutableListOf(callback)
            } else {
                list.add(callback)
                list
            }
        }
        if (!isFirst) return

        val appContext = context.applicationContext
        val component = entry.component
        executor.execute {
            val bitmap = decode(appContext, component, widthPx, heightPx, cornerRadiusPx)
            if (bitmap != null) cache.put(key, bitmap)
            main.post {
                val callbacks = pending.remove(key) ?: return@post
                for (cb in callbacks) cb(bitmap)
            }
        }
    }

    private fun decode(
        context: Context,
        component: ComponentName,
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float
    ): Bitmap? {
        val source = bannerOf(context, component) ?: iconOf(context, component) ?: return null
        return drawFitted(source, widthPx, heightPx, cornerRadiusPx)
    }

    private fun bannerOf(context: Context, component: ComponentName): Drawable? {
        return try {
            val info = context.packageManager.getApplicationInfo(component.packageName, 0)
            context.packageManager.getApplicationBanner(info)
        } catch (t: Throwable) {
            null
        }
    }

    private fun iconOf(context: Context, component: ComponentName): Drawable? {
        return try {
            context.packageManager.getActivityIcon(component)
        } catch (t: Throwable) {
            null
        }
    }

    private fun drawFitted(
        drawable: Drawable,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float
    ): Bitmap? {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (radiusPx > 0f) {
            val path = Path()
            path.addRoundRect(
                RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
                radiusPx,
                radiusPx,
                Path.Direction.CW
            )
            canvas.clipPath(path)
        }

        val intrinsicWidth = drawable.intrinsicWidth.takeIf { it > 0 } ?: widthPx
        val intrinsicHeight = drawable.intrinsicHeight.takeIf { it > 0 } ?: heightPx
        val scale = minOf(
            widthPx.toFloat() / intrinsicWidth,
            heightPx.toFloat() / intrinsicHeight
        )
        val drawWidth = (intrinsicWidth * scale).toInt().coerceAtLeast(1)
        val drawHeight = (intrinsicHeight * scale).toInt().coerceAtLeast(1)
        val left = (widthPx - drawWidth) / 2
        val top = (heightPx - drawHeight) / 2
        drawable.setBounds(left, top, left + drawWidth, top + drawHeight)
        drawable.draw(canvas)
        return bitmap
    }
}
