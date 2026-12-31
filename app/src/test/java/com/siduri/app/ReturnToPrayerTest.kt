package com.siduri.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coming back by the app's icon in the middle of a prayer. */
class ReturnToPrayerTest {
    private val min = 60_000L

    @Test
    fun staysOpenAfterAShortBreak() {
        assertTrue(MainActivity.staysOpen(5_000, otherByRule = false))
        assertTrue(MainActivity.staysOpen(20 * min, otherByRule = false))
        assertFalse(MainActivity.staysOpen(60 * min, otherByRule = false))
    }

    @Test
    fun aRuleForAnotherPrayerWinsAfterThreeMinutes() {
        assertTrue(MainActivity.staysOpen(1 * min, otherByRule = true))
        assertFalse(MainActivity.staysOpen(5 * min, otherByRule = true))
    }
}
