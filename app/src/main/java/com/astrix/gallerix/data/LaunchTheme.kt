package com.astrix.gallerix.data

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.astrix.gallerix.R
import androidx.core.content.edit

/**
 * The chosen theme, kept where it can be read the instant the app starts. The settings file loads a moment
 * later, and until then the app would follow the phone and could flash the wrong colours.
 */
object LaunchTheme {
    private fun prefs(context: Context) = context.getSharedPreferences("launch", Context.MODE_PRIVATE)

    fun stored(context: Context): String = prefs(context).getString("theme", "system") ?: "system"

    private fun splashTheme(theme: String): Int = when (theme) {
        "light" -> R.style.Theme_Gallerix_Splash_Light
        "dark" -> R.style.Theme_Gallerix_Splash_Dark
        else -> 0   // the one in the manifest, which follows the phone
    }

    /** Call first thing in onCreate, so the startup screen has the chosen colour. */
    fun applyAtStart(activity: Activity) {
        val theme = splashTheme(stored(activity))
        if (theme != 0) activity.setTheme(theme)
    }

    /** Android 12 and newer draws the next startup screen before the app runs, so it is told in advance. */
    fun applyToNextStart(activity: Activity, theme: String) {
        if (Build.VERSION.SDK_INT >= 31) activity.splashScreen.setSplashScreenTheme(splashTheme(theme))
    }

    fun remember(context: Context, theme: String) {
        if (stored(context) != theme) prefs(context).edit { putString("theme", theme) }
        // tells Android which colours this app wants, for things it draws itself
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
                when (theme) {
                    "dark" -> UiModeManager.MODE_NIGHT_YES
                    "light" -> UiModeManager.MODE_NIGHT_NO
                    else -> UiModeManager.MODE_NIGHT_AUTO   // follow the phone
                }
            )
        }
    }
}