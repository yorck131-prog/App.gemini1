package com.shaderemote.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedPcProfile(
    val name: String,
    val url: String,
    val lastConnected: Long = System.currentTimeMillis()
)

class SessionStorage(context: Context) {
    private val prefs = context.getSharedPreferences("shade_remote_prefs", Context.MODE_PRIVATE)

    fun getLastUrl(): String = prefs.getString("last_url", "") ?: ""

    fun saveLastUrl(url: String) {
        prefs.edit().putString("last_url", url.trim()).apply()
        if (url.isNotBlank()) {
            addOrUpdateProfile("PC ShadeTube", url.trim())
        }
    }

    fun getProfiles(): List<SavedPcProfile> {
        val raw = prefs.getString("saved_profiles", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SavedPcProfile(
                            name = obj.optString("name", "PC Windows"),
                            url = obj.optString("url", ""),
                            lastConnected = obj.optLong("lastConnected", 0L)
                        )
                    )
                }
            }.filter { it.url.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addOrUpdateProfile(name: String, url: String) {
        val cleanUrl = normalizeUrl(url)
        val existing = getProfiles().filterNot { it.url == cleanUrl }.toMutableList()
        existing.add(0, SavedPcProfile(name = name, url = cleanUrl, lastConnected = System.currentTimeMillis()))
        val trimmed = existing.take(5)
        val arr = JSONArray()
        trimmed.forEach { profile ->
            arr.put(
                JSONObject().apply {
                    put("name", profile.name)
                    put("url", profile.url)
                    put("lastConnected", profile.lastConnected)
                }
            )
        }
        prefs.edit()
            .putString("saved_profiles", arr.toString())
            .putString("last_url", cleanUrl)
            .apply()
    }

    fun removeProfile(url: String) {
        val remaining = getProfiles().filterNot { it.url == url }
        val arr = JSONArray()
        remaining.forEach { profile ->
            arr.put(
                JSONObject().apply {
                    put("name", profile.name)
                    put("url", profile.url)
                    put("lastConnected", profile.lastConnected)
                }
            )
        }
        prefs.edit().putString("saved_profiles", arr.toString()).apply()
    }

    companion object {
        fun normalizeUrl(input: String): String {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }
    }
}
