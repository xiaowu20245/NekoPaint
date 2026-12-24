package io.github.xiaowu20245.nekopaint.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun parsesStandardAndPreReleaseVersions() {
        val beta = AppVersion.parse("v0.1.0-beta")!!
        assertEquals(0, beta.major)
        assertEquals(1, beta.minor)
        assertEquals(0, beta.patch)
        assertTrue(beta.isPreRelease)
        assertEquals(listOf("beta"), beta.preRelease)

        val stable = AppVersion.parse("1.2.3")!!
        assertFalse(stable.isPreRelease)
        assertEquals(AppVersion(1, 2, 3), stable)

        assertNull(AppVersion.parse(""))
        assertNull(AppVersion.parse("release-latest"))
    }

    @Test
    fun comparesPreReleaseAndStableFollowingSemVer() {
        val ordered = listOf(
            "0.1.0-alpha",
            "0.1.0-beta",
            "0.1.0-beta.2",
            "0.1.0-beta.10",
            "0.1.0-rc.1",
            "0.1.0",
            "0.1.1-beta",
            "0.1.1-beta.2",
            "0.1.1",
            "0.2.0",
            "1.0.0",
        ).map { AppVersion.parse(it)!! }

        for (i in 0 until ordered.lastIndex) {
            assertTrue(
                "Expected ${ordered[i]} < ${ordered[i + 1]}",
                ordered[i] < ordered[i + 1],
            )
        }
    }
}
