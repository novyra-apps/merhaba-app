package com.liqa.app

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.URL

/** Only https images served by Google's photo CDN are fetched. Anything else is ignored, so a stored URL can never point the app at another host. */
fun isGooglePhotoUrl(u: String?): Boolean = try {
    val x = URL(u); x.protocol == "https" && x.port == -1 && x.userInfo == null && (x.host == "googleusercontent.com" || x.host.endsWith(".googleusercontent.com"))
} catch (e: Exception) { false }

/** True for a photo this app stored itself: a path, not a host. */
fun isStoredPhotoUrl(u: String?): Boolean = u != null && u.startsWith("/v1/users/") && u.contains("/photo")

/** A photo from our own server. Blocking, max 2 MB. Null on any problem. */
fun loadStoredPhoto(path: String): ImageBitmap? = try {
    val base = BuildConfig.MERHABA_API_URL.trimEnd('/')
    val c = URL(base + path).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }
    val bytes = c.getInputStream().use { it.readNBytes(2_000_001) }
    if (bytes.size > 2_000_000) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
} catch (e: Exception) { null }

/** Whichever photo the profile carries: one we stored, or the Google one. */
fun loadProfilePhoto(u: String?): ImageBitmap? = when {
    isStoredPhotoUrl(u) -> loadStoredPhoto(u!!)
    else -> loadGooglePhoto(u)
}

/** The user's own Google profile photo. Blocking, max 1 MB. Null on any problem. */
fun loadGooglePhoto(u: String?): ImageBitmap? {
    if (!isGooglePhotoUrl(u)) return null
    return try {
        val c = URL(u).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }
        val bytes = c.getInputStream().use { it.readNBytes(1_000_001) }
        if (bytes.size > 1_000_000) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) { null }
}
