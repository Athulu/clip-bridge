package pl.clipbridge.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Aktualizacja bez odinstalowania wymaga dodatniego, rosnącego versionCode widocznego też w nazwie. */
class VersionTest {
    @Test
    fun versionNameEndsWithVersionCode() {
        assertTrue(BuildConfig.VERSION_CODE >= 1)
        assertEquals(BuildConfig.VERSION_CODE.toString(), BuildConfig.VERSION_NAME.substringAfterLast('.'))
    }
}
