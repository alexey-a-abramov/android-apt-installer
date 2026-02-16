package com.devupdater.utils

import android.content.Context
import android.content.SharedPreferences
import com.devupdater.model.ApkInfo
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val gson = Gson()

    fun saveRecentApks(apks: List<ApkInfo>) {
        val json = gson.toJson(apks.take(MAX_RECENT_APKS))
        prefs.edit().putString(KEY_RECENT_APKS, json).apply()
    }

    fun getRecentApks(): List<ApkInfo> {
        val json = prefs.getString(KEY_RECENT_APKS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ApkInfo>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addApk(apkInfo: ApkInfo) {
        val currentApks = getRecentApks().toMutableList()

        // Remove existing entry with same package name if exists
        currentApks.removeAll { it.packageName == apkInfo.packageName && it.filePath == apkInfo.filePath }

        // Add new entry at the beginning
        currentApks.add(0, apkInfo)

        // Save limited list
        saveRecentApks(currentApks.take(MAX_RECENT_APKS))
    }

    companion object {
        private const val PREFS_NAME = "devupdater_prefs"
        private const val KEY_RECENT_APKS = "recent_apks"
        private const val MAX_RECENT_APKS = 20
    }
}
