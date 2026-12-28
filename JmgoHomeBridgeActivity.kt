package com.custom.gtvlauncher

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

class JmgoHomeBridgeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            component = ComponentName(
                "com.spocky.projengmenu",
                "com.spocky.projengmenu.ui.home.MainActivity"
            )
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            packageManager.getLaunchIntentForPackage("com.spocky.projengmenu")?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(it)
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
