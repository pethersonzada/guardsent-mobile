package com.guardsent.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Optional, user-controlled Android device administrator.
 * Does not hide the app, block Play Protect or acquire privileges silently.
 */
class GuardsentDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        context.getSharedPreferences("guardsent_admin_status", Context.MODE_PRIVATE).edit()
            .putBoolean("previously_enabled", true).putBoolean("disabled_since_activation", false).commit()
        Toast.makeText(context, "Proteção administrativa do Guardsent ativada", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        context.getSharedPreferences("guardsent_admin_status", Context.MODE_PRIVATE).edit()
            .putBoolean("disabled_since_activation", true).commit()
        Toast.makeText(context, "Proteção administrativa do Guardsent desativada", Toast.LENGTH_SHORT).show()
    }
}
