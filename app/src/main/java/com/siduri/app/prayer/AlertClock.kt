package com.siduri.app.prayer

/**
 * שמירת ערנות as a plain state machine, so it can be tested without a device.
 * [step] is called often (every half second); it says when to start and stop vibrating.
 * [poke] is a key or a touch, and nothing else: text that moves by itself is not a sign of life.
 * After each alert, answered or not, counting starts again, so it repeats for the whole prayer.
 */
class AlertClock(private val idleMs: Long, private val buzzMs: Long, now: Long) {
    enum class Cmd { NONE, START, STOP }

    private var lastActive = now
    private var buzzStart = -1L

    fun poke(now: Long) { lastActive = now }

    fun step(now: Long): Cmd {
        if (buzzStart < 0) {
            if (now - lastActive < idleMs) return Cmd.NONE
            buzzStart = now
            return Cmd.START
        }
        if (lastActive > buzzStart || now - buzzStart >= buzzMs) {
            buzzStart = -1L
            lastActive = maxOf(lastActive, now)  // count again from now
            return Cmd.STOP
        }
        return Cmd.NONE
    }
}
