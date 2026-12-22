package com.siduri.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every component the manifest names must exist (v0.5.0 lost the widget receivers and widgets crashed the app). */
class ManifestClassesTest {
    @Test
    fun manifestComponentsExist() {
        val xml = File("src/main/AndroidManifest.xml").readText()
        val names = Regex("""<(activity|receiver|service|provider)[^>]*android:name="([^"]+)"""").findAll(xml)
            .map { it.groupValues[2] }.filter { !it.startsWith("androidx.") }.toList()
        assertTrue(names.size >= 4)
        val missing = names.map { if (it.startsWith(".")) "com.siduri.app$it" else it }
            .filter { runCatching { Class.forName(it, false, javaClass.classLoader) }.isFailure }
        assertTrue("missing: $missing", missing.isEmpty())
    }
}
