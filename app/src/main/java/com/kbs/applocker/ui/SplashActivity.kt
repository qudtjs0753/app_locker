package com.kbs.applocker.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/**
 * Cold-start splash. Uses the SplashScreen API on Android 12+, with the
 * `androidx.core:core-splashscreen` compat lib backporting the same look to
 * earlier versions via Theme.AppLocker.Splash.
 */
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // MUST be called before super.onCreate
        installSplashScreen()
        super.onCreate(savedInstanceState)

        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
