package com.mym.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24])
class LicenseTest {
    @Test
    fun offlineAdminLicenseIsHashedAndRequiredOnce() {
        val app = RuntimeEnvironment.getApplication()
        assertFalse(LicenseManager.isActivated(app))
        assertFalse(LicenseManager.activate(app, "Mario_Ingeniero", "wrong-password"))
        assertFalse(LicenseManager.activate(app, "otro", "wrong-password"))
        assertFalse(LicenseManager.isActivated(app))
        LicenseManager.activateForTest(app)
        assertTrue(LicenseManager.isActivated(app))
        val prefs = app.getSharedPreferences("mym_license_v1", 0)
        assertTrue(prefs.getBoolean("active", false))
        assertEquals(64, prefs.getString("admin_hash", "")!!.length)
        assertEquals(LicenseManager.expectedHashForTest(), prefs.getString("admin_hash", ""))
    }
}
