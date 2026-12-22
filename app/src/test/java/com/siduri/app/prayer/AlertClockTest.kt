package com.siduri.app.prayer

import com.siduri.app.prayer.AlertClock.Cmd
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertClockTest {
    private fun run(c: AlertClock, to: Long, pokes: Set<Long> = emptySet()): List<Pair<Long, Cmd>> {
        val out = ArrayList<Pair<Long, Cmd>>()
        for (t in 0..to step 500) {
            if (t in pokes) c.poke(t)
            c.step(t).let { if (it != Cmd.NONE) out += t to it }
        }
        return out
    }

    @Test fun repeatsWithoutAnAnswer() {
        assertEquals(listOf(60_000L to Cmd.START, 65_000L to Cmd.STOP, 125_000L to Cmd.START, 130_000L to Cmd.STOP),
            run(AlertClock(60_000, 5_000, 0), 180_000))
    }

    @Test fun aKeyStopsItAndCountsAgain() {
        assertEquals(listOf(60_000L to Cmd.START, 62_000L to Cmd.STOP, 122_000L to Cmd.START),
            run(AlertClock(60_000, 5_000, 0), 124_000, setOf(62_000L)))
    }

    @Test fun keysKeepItQuiet() {
        assertEquals(emptyList<Pair<Long, Cmd>>(), run(AlertClock(60_000, 5_000, 0), 300_000, (0..300_000L step 50_000).toSet()))
    }
}
