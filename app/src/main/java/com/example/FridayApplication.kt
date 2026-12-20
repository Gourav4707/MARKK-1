package com.example

import android.app.Application
import com.example.di.FridayAppContainer

/**
 * Application entry point holding the shared DI container.
 * NOTE: Firebase App Check is intentionally NOT initialized here — it MUST run inside
 * MainActivity.onCreate() with the launch Intent so debug tokens are preserved.
 */
class FridayApplication : Application() {
    lateinit var container: FridayAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = FridayAppContainer(this)
    }
}
