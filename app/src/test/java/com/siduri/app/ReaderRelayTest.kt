package com.siduri.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every reader callback must pass through ReaderWeb's relay, or the screen never hears it. */
class ReaderRelayTest {
    @Test
    fun relayForwardsEveryCallback() {
        val src = File("src/main/java/com/siduri/app/ui/ReaderWeb.kt").readText()
        val iface = src.substringAfter("interface Listener {").substringBefore("\n    }")
        val names = Regex("fun (on\\w+)\\(").findAll(iface).map { it.groupValues[1] }.toList()
        val relay = src.substringAfter("private val relay = object : ReaderBridge.Listener {").substringBefore("\n    }")
        for (n in names) assertTrue("relay misses $n", relay.contains("override fun $n("))
        assertTrue(names.size >= 10)
    }
}
