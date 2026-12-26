package com.nbmfa.authenticator

import android.content.Context

/**
 * 主题偏好。和账户密文共用同一个 SharedPreferences 文件，键名不冲突，
 * 所以不需要经过 Vault。
 */
object Prefs {
    private const val File = "nb-mfa"
    private const val Key = "theme_mode"

    fun themeMode(context: Context): ThemeMode {
        val raw = context.applicationContext
            .getSharedPreferences(File, Context.MODE_PRIVATE)
            .getString(Key, null)
        return when (raw) {
            "light" -> ThemeMode.Light
            "dark" -> ThemeMode.Dark
            else -> ThemeMode.System
        }
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        val value = when (mode) {
            ThemeMode.System -> "system"
            ThemeMode.Light -> "light"
            ThemeMode.Dark -> "dark"
        }
        context.applicationContext
            .getSharedPreferences(File, Context.MODE_PRIVATE)
            .edit()
            .putString(Key, value)
            .apply()
    }
}