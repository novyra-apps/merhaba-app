package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liqa.app.ui.MerhabaCafeScreen
import com.liqa.app.ui.MerhabaCoffeeInboxScreen
import com.liqa.app.ui.theme.BlatShamiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The cafe shelf and the call screen's filter line, saved as PNGs so they can be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class CafeShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { BlatShamiTheme { content() } }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A flat avatar stand-in: the test has no network and no photos. */
    private fun swatch(c: Long): android.graphics.Bitmap {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(b).drawColor(c.toInt())
        return b
    }

    private val people = listOf(
            MCafePerson("u1", "سارة", 24, "TR", "x", "من إسطنبول"),
            MCafePerson("u2", "ليان", 29, "SA", "x", null),
            MCafePerson("u3", "نور", 21, "EG", null, null),
            MCafePerson("u4", "مريم", 27, "JO", "x", "أحب القهوة"),
            MCafePerson("u5", "هدى", 33, "AE", "x", null),
            MCafePerson("u6", "رنا", 19, "SY", null, null),
        )
    private val imgs = mapOf(
            "u1" to swatch(0xFFB07A5A).asImageBitmap(),
            "u2" to swatch(0xFF5A7AB0).asImageBitmap(),
            "u4" to swatch(0xFF7AB05A).asImageBitmap(),
            "u5" to swatch(0xFF8A5AB0).asImageBitmap(),
        )

    @Test fun cafe() {
        shot("m-cafe") {
            MerhabaCafeScreen(
                shelf = MCafe(people, "2027-01-02T15:30:00Z"),
                avatar = { id -> imgs[id] },
                secondsLeft = 27 * 60 + 12,
                busy = false,
                onBack = {}, onCoffee = {}, onOpen = {}, onRefresh = {}, onOpenInbox = {},
                incoming = 2,
                sent = setOf("u2"),
            )
        }
    }

    /** Nobody has sent a coffee: the door still has to be on the screen. */
    @Test fun cafeQuiet() {
        shot("m-cafe-quiet") {
            MerhabaCafeScreen(
                shelf = MCafe(people, "2027-01-02T15:30:00Z"),
                avatar = { id -> imgs[id] },
                secondsLeft = 27 * 60 + 12,
                busy = false,
                onBack = {}, onCoffee = {}, onOpen = {}, onRefresh = {}, onOpenInbox = {},
                incoming = 0,
                sent = emptySet(),
            )
        }
    }

    @Test fun coffee() {
        shot("m-coffee") {
            MerhabaCoffeeInboxScreen(
                coffees = MCoffees(
                    incoming = listOf(
                        MCoffee("c1", "pending", "2027-01-02T15:02:00Z", MPeer("u1", "سارة", "من إسطنبول", "TR", "ar", "female", "x")),
                        MCoffee("c2", "pending", "2027-01-02T14:40:00Z", MPeer("u4", "مريم", null, "JO", "ar", "female", "x")),
                    ),
                    outgoing = listOf(
                        MCoffee("c3", "accepted", "2027-01-02T13:10:00Z", MPeer("u2", "ليان", null, "SA", "ar", "female", "x")),
                    ),
                ),
                avatar = { id -> imgs[id] },
                onBack = {}, onAccept = {}, onDecline = {}, onOpen = {},
            )
        }
    }
}
