package com.sdvsync.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared in-memory bitmap cache for static drawable resources (seasonal ribbons, backdrops).
 * Decodes on Dispatchers.IO using RGB_565 for opaque scenery bitmaps to cut memory and
 * eliminate main-thread decode jank during navigation and scrolling.
 */
object DrawableBitmapCache {
    private val cache = ConcurrentHashMap<Int, ImageBitmap>()

    fun getCached(@DrawableRes resId: Int): ImageBitmap? = cache[resId]

    fun decodeBlocking(res: Resources, @DrawableRes resId: Int, useRgb565: Boolean = true): ImageBitmap? {
        cache[resId]?.let { return it }
        val opts = BitmapFactory.Options().apply {
            if (useRgb565) inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeResource(res, resId, opts)?.asImageBitmap() ?: return null
        cache[resId] = decoded
        return decoded
    }
}

@Composable
fun rememberCachedDrawableBitmap(@DrawableRes resId: Int, useRgb565: Boolean = true): ImageBitmap? {
    val cached = DrawableBitmapCache.getCached(resId)
    if (cached != null) return cached
    val res = LocalContext.current.resources
    return produceState<ImageBitmap?>(initialValue = null, key1 = resId) {
        value = withContext(Dispatchers.IO) {
            DrawableBitmapCache.decodeBlocking(res, resId, useRgb565)
        }
    }.value
}
