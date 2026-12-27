package com.guardsent.app

import android.app.admin.DevicePolicyManager
import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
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
    fun disablingAdministratorPersistsWarningUntilReenabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences("guardsent_admin_status", Context.MODE_PRIVATE)
        val previousEnabled = preferences.getBoolean("previously_enabled", false)
        val previousDisabled = preferences.getBoolean("disabled_since_activation", false)
        val receiver = GuardsentDeviceAdminReceiver()
        try {
            preferences.edit().clear().commit()
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                receiver.onEnabled(context, Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED))
            }
            assertEquals(true, preferences.getBoolean("previously_enabled", false))
            assertFalse(preferences.getBoolean("disabled_since_activation", true))

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                receiver.onDisabled(context, Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_DISABLED))
            }
            assertEquals(true, preferences.getBoolean("disabled_since_activation", false))

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                receiver.onEnabled(context, Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED))
            }
            assertFalse(preferences.getBoolean("disabled_since_activation", true))
        } finally {
            preferences.edit().putBoolean("previously_enabled", previousEnabled)
                .putBoolean("disabled_since_activation", previousDisabled).commit()
        }
    }

    @Test
    fun administratorIsNotSilentlyEnabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        val component = ComponentName(context, GuardsentDeviceAdminReceiver::class.java)
        assertFalse(manager.isAdminActive(component))
        assertFalse(manager.isDeviceOwnerApp(context.packageName))
    }
}
