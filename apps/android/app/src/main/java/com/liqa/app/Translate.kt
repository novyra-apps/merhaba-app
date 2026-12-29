package com.liqa.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.concurrent.ConcurrentHashMap

/**
 * Translation on the phone, with ML Kit. The text never leaves the device, which is the whole reason
 * this was chosen: no server, no cost, and nothing to leak. A language model is downloaded once, on
 * Wi-Fi, and works offline after that.
 *
 * Results are cached in memory per message, so a message is never translated twice in a session.
 */
object Translate {
    /** Why a translation did not happen, so the screen can say it in one short line. */
    enum class Fail { NO_WIFI, DOWNLOAD_FAILED, TRANSLATE_FAILED }

    private val cache = ConcurrentHashMap<String, String>()
    private val clients = ConcurrentHashMap<String, Translator>()
    // Lazy: touching this object in a plain JVM test must not need a Looper.
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    /** The model download waits for Wi-Fi: tens of megabytes on cellular is money the user did not agree to. */
    private val wifiOnly = DownloadConditions.Builder().requireWifi().build()

    private val ARABIC = setOf("ar", "fa", "ur", "ps", "ckb")
    private val CYRILLIC = setOf("ru", "uk", "bg", "sr", "mk", "be", "kk", "ky", "tg", "mn")
    private val HEBREW = setOf("he", "yi")
    private val OTHER = setOf(
        "zh", "ja", "ko", "th", "hi", "bn", "ta", "te", "ml", "kn", "gu", "pa", "mr", "ne", "si",
        "km", "lo", "my", "am", "ka", "hy", "el", "dv",
    )

    /** The script a language is written in, which is all this app needs to know about it. */
    fun scriptOf(language: String?): String? {
        val l = language?.trim()?.lowercase()?.take(2)?.takeIf { it.length == 2 } ?: return null
        return when (l) {
            in ARABIC -> "ar"
            in CYRILLIC -> "ru"
            in HEBREW -> "he"
            in OTHER -> "other"
            else -> "latin"
        }
    }

    /**
     * The script most of [text] is written in. A majority of letters, not "one Arabic letter is
     * enough": an English sentence with a single Arabic word is an English sentence.
     */
    fun dominantScript(text: String): String? {
        var ar = 0
        var cy = 0
        var he = 0
        var latin = 0
        var other = 0
        for (c in text) {
            when {
                c in '\u0600'..'\u06FF' -> ar++
                c in '\u0400'..'\u04FF' -> cy++
                c in '\u0590'..'\u05FF' -> he++
                c.isLetter() && c.code < 0x250 -> latin++
                c.isLetter() -> other++
            }
        }
        val counts = listOf("ar" to ar, "ru" to cy, "he" to he, "latin" to latin, "other" to other)
        val top = counts.maxByOrNull { it.second } ?: return null
        return if (top.second == 0) null else top.first
    }

    /** The likely language from the script alone. Latin is assumed English; [sourceFor] asks ML Kit instead. */
    fun guessLanguage(text: String): String? = when (dominantScript(text)) {
        "ar" -> "ar"
        "ru" -> "ru"
        "he" -> "he"
        "latin" -> "en"
        else -> null
    }

    /**
     * Whether translating [text] into [myLanguage] could produce anything at all. False means the
     * translate button must not appear: a button that does nothing is worse than no button.
     */
    fun needsTranslation(text: String, myLanguage: String?): Boolean {
        if (text.none { it.isLetter() }) return false
        val script = dominantScript(text) ?: return false
        return script != scriptOf(myLanguage)
    }

    /**
     * Translates [text] from [from] (or the detected language) into [to]. [onDone] gets the text, or
     * null with the reason: the original always stays on screen as the fallback.
     */
    fun translate(context: Context, text: String, from: String?, to: String, onDone: (String?, Fail?) -> Unit) {
        val body = text.trim()
        val dst = to.trim().lowercase().take(2)
        if (body.isEmpty() || dst.length != 2 || !needsTranslation(body, dst)) { onDone(null, null); return }
        sourceFor(body, from) { src ->
            if (src == null || src == dst) onDone(null, null) else run(context, body, src, dst, onDone)
        }
    }

    /**
     * The source language. A language someone stated about themselves is used only when the text is
     * written in that language's script; otherwise the device identifies it. A profile field can be
     * old or wrong, and forcing the wrong source mangles the result instead of translating it.
     */
    private fun sourceFor(body: String, from: String?, onDone: (String?) -> Unit) {
        val script = dominantScript(body) ?: return onDone(null)
        val given = from?.trim()?.lowercase()?.take(2)?.takeIf { it.length == 2 && scriptOf(it) == script }
        if (given != null) return onDone(given)
        when (script) {
            "ar" -> onDone("ar")
            "ru" -> onDone("ru")
            "he" -> onDone("he")
            // Latin and everything else: the identifier ships inside the app, so this is still offline.
            else -> LanguageIdentification.getClient().identifyLanguage(body)
                .addOnSuccessListener { tag -> onDone(if (tag == "und") "en" else tag.trim().lowercase().take(2)) }
                .addOnFailureListener { onDone("en") }
        }
    }

    private fun run(context: Context, body: String, src: String, dst: String, onDone: (String?, Fail?) -> Unit) {
        val key = "$src>$dst|$body"
        cache[key]?.let { onDone(it, null); return }
        val source = TranslateLanguage.fromLanguageTag(src)
        val target = TranslateLanguage.fromLanguageTag(dst)
        if (source == null || target == null) { onDone(null, Fail.TRANSLATE_FAILED); return }
        val id = "$source>$target"
        val client = clients.getOrPut(id) {
            Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build())
        }
        // Already-downloaded models resolve at once, offline: this is only slow the first time.
        client.downloadModelIfNeeded(wifiOnly)
            .addOnSuccessListener {
                client.translate(body)
                    .addOnSuccessListener { r -> cache[key] = r; main.post { onDone(r, null) } }
                    .addOnFailureListener { main.post { onDone(null, Fail.TRANSLATE_FAILED) } }
            }
            .addOnFailureListener { main.post { onDone(null, downloadFail(context)) } }
    }

    /** A download that failed without Wi-Fi is a Wi-Fi problem, not a broken model. */
    private fun downloadFail(context: Context): Fail {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return Fail.DOWNLOAD_FAILED
        val net = cm.activeNetwork ?: return Fail.NO_WIFI
        val caps = cm.getNetworkCapabilities(net) ?: return Fail.NO_WIFI
        val onWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return if (onWifi) Fail.DOWNLOAD_FAILED else Fail.NO_WIFI
    }

    /** Test seam: the cache is in memory only. */
    internal fun clearCache() { cache.clear() }
}
