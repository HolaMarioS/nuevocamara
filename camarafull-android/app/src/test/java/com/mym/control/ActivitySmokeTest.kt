package com.mym.control

import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24])
class ActivitySmokeTest {
    @Test
    fun mainActivityStartsAndDestroys() {
        LicenseManager.activateForTest(RuntimeEnvironment.getApplication())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        assertNotNull(activity.findViewById<android.view.View>(android.R.id.content))
        controller.pause().stop().destroy()
    }
}
