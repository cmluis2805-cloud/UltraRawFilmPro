package com.ultraraw.filmpro.camera

import android.content.Context
import android.content.SharedPreferences

object AppPreferences {
    private const val PREFS_NAME = "ultraraw_film_pro_prefs"

    private fun prefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun saveFavoriteFilms(context: Context, films: Set<String>) {
        prefs(context).edit().putStringSet("favorite_films", films).apply()
    }

    fun getFavoriteFilms(context: Context): Set<String> {
        return prefs(context).getStringSet("favorite_films", emptySet()) ?: emptySet()
    }

    fun saveActiveRoll(context: Context, enabled: Boolean, capacity: Int, used: Int) {
        prefs(context).edit()
            .putBoolean("roll_enabled", enabled)
            .putInt("roll_capacity", capacity)
            .putInt("roll_used", used)
            .apply()
    }

    fun getActiveRoll(context: Context): Triple<Boolean, Int, Int> {
        val p = prefs(context)
        val enabled = p.getBoolean("roll_enabled", false)
        val capacity = p.getInt("roll_capacity", 36)
        val used = p.getInt("roll_used", 0)
        return Triple(enabled, capacity, used)
    }

    fun savePreference(context: Context, key: String, value: String) {
        prefs(context).edit().putString(key, value).apply()
    }

    fun getPreference(context: Context, key: String, defaultVal: String): String {
        return prefs(context).getString(key, defaultVal) ?: defaultVal
    }
}
