package app.snore.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    @Test
    fun parsesBuildTag() {
        assertEquals(8, Updates.buildNumber("build-8"))
        assertEquals(120, Updates.buildNumber(" build-120 "))
    }

    @Test
    fun rejectsForeignTags() {
        assertNull(Updates.buildNumber("v1.0"))
        assertNull(Updates.buildNumber("build-"))
        assertNull(Updates.buildNumber("build-8-beta"))
        assertNull(Updates.buildNumber("xbuild-8"))
    }

    @Test
    fun comparesBuilds() {
        assertTrue(Updates.isNewer(8, 7))
        assertFalse(Updates.isNewer(7, 7))
        assertFalse(Updates.isNewer(6, 7))
    }
}
