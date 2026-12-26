package com.guardsent.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceAdminRegistrationInstrumentedTest {
    @Test
    fun receiverRequiresSystemDeviceAdminPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val component = ComponentName(context, GuardsentDeviceAdminReceiver::class.java)
        val info = context.packageManager.getReceiverInfo(component, PackageManager.GET_META_DATA)
        assertEquals("android.permission.BIND_DEVICE_ADMIN", info.permission)
        assertNotNull(info.metaData)
        assertEquals(
            com.guardsent.app.R.xml.guardsent_device_admin,
            info.metaData.getInt("android.app.device_admin")
        )
    }

    @Test
    fun administratorIsNotSilentlyEnabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        val component = ComponentName(context, GuardsentDeviceAdminReceiver::class.java)
        assertFalse(manager.isAdminActive(component))
    }
}
