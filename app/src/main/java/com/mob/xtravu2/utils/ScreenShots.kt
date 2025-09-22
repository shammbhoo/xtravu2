package com.mob.xtravu2.utils
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Handler
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.ImageView
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.drawToBitmap
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

fun Bitmap.toSoftwareBitmap(): Bitmap {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && this.config == Bitmap.Config.HARDWARE) {
        // Convert HARDWARE bitmap → software bitmap (ARGB_8888)
        this.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        this
    }
}

suspend fun captureRootViewWithImages(root: View): Bitmap? {
    // 1️⃣ SurfaceView / Video (ExoPlayer, etc.)
    val surfaceView = findSurfaceView(root)
    if (surfaceView != null) {
        return captureSurfaceView(surfaceView)?.toSoftwareBitmap()
    }

    // 2️⃣ ComposeView (your Jetpack Compose content: AsyncImage, etc.)
    if (root is ComposeView) {
        println("captureRootView::ComposeView (image/UI)")
        return try {
            if (root.width == 0 || root.height == 0) return null
            root.drawToBitmap(Bitmap.Config.ARGB_8888).toSoftwareBitmap()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // 3️⃣ WebView
    if (root is WebView) {
        return captureViewBitmap(root)?.toSoftwareBitmap()
    }

    // 4️⃣ ImageView
    if (root is ImageView) {
        val drawable = root.drawable
        if (drawable != null) {
            return if (drawable is BitmapDrawable) {
                drawable.bitmap.toSoftwareBitmap()
            } else {
                val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                root.draw(canvas)
                bmp.toSoftwareBitmap()
            }
        }
    }

    // 5️⃣ Default fallback → any ViewGroup
    return captureViewBitmap(root)?.toSoftwareBitmap()
}

fun captureViewBitmap(view: View): Bitmap? {
    return try {
        if (view.width == 0 || view.height == 0) return null

        println("captureSurfaceView::Webview")
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        bmp
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

// Helper: find SurfaceView recursively
fun findSurfaceView(view: View): SurfaceView? {
    if (view is SurfaceView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            val found = findSurfaceView(view.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}

// PixelCopy for SurfaceView
suspend fun captureSurfaceView(surfaceView: SurfaceView): Bitmap? =
    suspendCancellableCoroutine { cont ->
        try {
            println("captureSurfaceView::Video")
            val bitmap = Bitmap.createBitmap(surfaceView.width, surfaceView.height, Bitmap.Config.ARGB_8888)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PixelCopy.request(
                    surfaceView,
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) cont.resume(bitmap)
                        else cont.resume(null)
                    },
                    Handler(surfaceView.context.mainLooper)
                )
            } else {
                cont.resume(null)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            cont.resume(null)
        }
    }
