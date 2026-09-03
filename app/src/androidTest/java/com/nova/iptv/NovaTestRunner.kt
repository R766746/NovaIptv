package com.nova.iptv

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner

/**
 * Instrumentation runner backed by the generated Hilt test application.
 */
class NovaTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application {
        return super.newApplication(cl, NovaHiltTestApplication_Application::class.java.name, context)
    }
}
