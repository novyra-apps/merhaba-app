package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What counts as a crash worth telling the user about.
 *
 * Ahmad's phone (Android 17, SM-A566B) showed "the app stopped" on a launch where the app was
 * working: the dialog was built from step markers alone. A backgrounded app that the system
 * reclaims leaves those markers behind every time, so they can never be the reason on their own.
 */
class CrashReportTest {
    private val crumbs = "last steps before exit:\n1798902840122 post_client_ready"

    @Test fun `step markers alone are not a crash`() {
        assertNull(CrashGuard.crashReport(null, null, crumbs))
        assertNull(CrashGuard.crashReport("", "  ", crumbs))
        assertNull(CrashGuard.crashReport(null, null, null))
    }

    @Test fun `an uncaught exception is a crash, with the steps attached`() {
        val trace = "thread: main\njava.lang.IllegalStateException: boom\n\tat com.liqa.app.X.y(X.kt:1)"
        val report = CrashGuard.crashReport(trace, null, crumbs)
        assertTrue(report!!.contains("IllegalStateException"))
        assertTrue(report.contains("post_client_ready"))
        assertTrue(report.startsWith("run: previous"))
    }

    @Test fun `a crash the system recorded is a crash even without a trace`() {
        val exit = "exit reason=4 (ANR) importance=100"
        val report = CrashGuard.crashReport(null, exit, crumbs)
        assertTrue(report!!.contains("ANR"))
        assertTrue(report.contains("post_client_ready"))
    }

    @Test fun `both together are one report, not two`() {
        val report = CrashGuard.crashReport("java.lang.RuntimeException: a", "exit reason=5 (CRASH_NATIVE)", crumbs)
        assertTrue(report!!.contains("RuntimeException"))
        assertTrue(report.contains("CRASH_NATIVE"))
        assertEquals(1, Regex("run: previous").findAll(report).count())
    }
}
