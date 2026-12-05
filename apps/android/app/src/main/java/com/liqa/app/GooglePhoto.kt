package com.liqa.app

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.URL

/** Only https images served by Google's photo CDN are fetched. Anything else is ignored, so a stored URL can never point the app at another host. */
fun isGooglePhotoUrl(u: String?): Boolean = try {
    val x = URL(u); x.protocol == "https" && x.port == -1 && x.userInfo == null && (x.host == "googleusercontent.com" || x.host.endsWith(".googleusercontent.com"))
} catch (e: Exception) { false }

/** The user's own Google profile photo. Blocking, max 1 MB. Null on any problem. */
fun loadGooglePhoto(u: String?): ImageBitmap? {
    if (!isGooglePhotoUrl(u)) return null
    return try {
        val c = URL(u).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }
        val bytes = c.getInputStream().use { it.readNBytes(1_000_001) }
        if (bytes.size > 1_000_000) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) { null }
}
