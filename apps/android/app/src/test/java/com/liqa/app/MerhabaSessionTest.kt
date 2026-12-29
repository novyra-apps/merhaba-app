package com.liqa.app

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The API client is built once and kept. A build that fails must not be kept: one bad moment at
 * launch would otherwise leave every social screen saying "no server" for the whole session.
 */
@RunWith(RobolectricTestRunner::class)
class MerhabaSessionTest {

    private val ctx: Context = RuntimeEnvironment.getApplication()
    private val real: (String, MTokenStore) -> MerhabaApi? = { url, store -> MerhabaApi(url, store) }

    @After fun restore() {
        MerhabaSession.build = real
        MerhabaSession.resetForTest()
    }

    @Test fun aFailedBuildIsNotRemembered() {
        var attempts = 0
        MerhabaSession.resetForTest()
        MerhabaSession.build = { url, store ->
            attempts++
            if (attempts == 1) throw IllegalStateException("boom") else MerhabaApi(url, store)
        }

        assertNull("the first attempt failed, so there is no client yet", MerhabaSession.api(ctx))
        assertEquals(1, attempts)

        assertNotNull("the next call builds again instead of giving up", MerhabaSession.api(ctx))
        assertEquals(2, attempts)

        assertNotNull("the client that worked is kept", MerhabaSession.api(ctx))
        assertEquals("a working client is not rebuilt", 2, attempts)
    }

    @Test fun aClientThatWorksIsBuiltOnlyOnce() {
        var attempts = 0
        MerhabaSession.resetForTest()
        MerhabaSession.build = { url, store -> attempts++; MerhabaApi(url, store) }
        repeat(3) { assertNotNull(MerhabaSession.api(ctx)) }
        assertEquals(1, attempts)
    }
}
