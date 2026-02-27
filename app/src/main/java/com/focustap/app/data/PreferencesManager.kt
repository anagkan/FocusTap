package com.focustap.app.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("FocusTap", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun saveBlockedApps(apps: Set<String>) {
        prefs.edit().putStringSet("blocked_apps", apps).apply()
    }

    fun getBlockedApps(): Set<String> {
        return prefs.getStringSet("blocked_apps", emptySet()) ?: emptySet()
    }

    fun saveBlockSession(session: BlockSession?) {
        if (session == null) {
            android.util.Log.d("PreferencesManager", "Clearing session")
            prefs.edit().remove("block_session").apply()
        } else {
            android.util.Log.d("PreferencesManager", "Saving session: Active=${session.isActive}, Apps=${session.blockedApps.size}, EndTime=${session.endTime}")
            android.util.Log.d("PreferencesManager", "Apps to save: ${session.blockedApps.joinToString(", ")}")
            val json = gson.toJson(session)
            android.util.Log.d("PreferencesManager", "Session JSON: $json")
            prefs.edit().putString("block_session", json).apply()

            // Verify it was saved
            val saved = prefs.getString("block_session", null)
            android.util.Log.d("PreferencesManager", "Verified saved JSON: $saved")
        }
    }

    fun getBlockSession(): BlockSession? {
        val json = prefs.getString("block_session", null) ?: return null
        android.util.Log.d("PreferencesManager", "Loading session JSON: $json")
        return try {
            val session = gson.fromJson(json, BlockSession::class.java)
            android.util.Log.d("PreferencesManager", "Loaded session: Active=${session?.isActive}, Apps=${session?.blockedApps?.size}, EndTime=${session?.endTime}")
            if (session != null) {
                android.util.Log.d("PreferencesManager", "Blocked apps: ${session.blockedApps.joinToString(", ")}")
            }
            session
        } catch (e: Exception) {
            android.util.Log.e("PreferencesManager", "Error loading session", e)
            null
        }
    }

    fun clearBlockSession() {
        saveBlockSession(null)
    }

    fun getMotivationalMessages(): List<String> {
        val defaultMessages = listOf(
            "Stay focused! You've got this!",
            "Great things take time and effort.",
            "Your future self will thank you.",
            "Discipline is choosing between what you want now and what you want most.",
            "Every moment of focus counts.",
            "You're building better habits!",
            "Success is the sum of small efforts repeated daily.",
            "Stay strong! Your goals are waiting.",
            "Focus now, celebrate later.",
            "You're in control of your time."
        )

        val customMessages = getCustomMessages()
        val useDefaultMessages = getUseDefaultMessages()

        return when {
            customMessages.isEmpty() -> defaultMessages
            useDefaultMessages -> customMessages + defaultMessages
            else -> customMessages
        }
    }

    fun getCustomMessages(): List<String> {
        val json = prefs.getString("custom_messages", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveCustomMessages(messages: List<String>) {
        val json = gson.toJson(messages)
        prefs.edit().putString("custom_messages", json).apply()
    }

    fun getUseDefaultMessages(): Boolean {
        return prefs.getBoolean("use_default_messages", true)
    }

    fun setUseDefaultMessages(use: Boolean) {
        prefs.edit().putBoolean("use_default_messages", use).apply()
    }

    fun getRegisteredCards(): List<NfcCard> {
        val json = prefs.getString("registered_cards", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<NfcCard>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveRegisteredCards(cards: List<NfcCard>) {
        val json = gson.toJson(cards)
        prefs.edit().putString("registered_cards", json).apply()
    }

    fun addRegisteredCard(card: NfcCard) {
        val cards = getRegisteredCards().toMutableList()
        cards.add(card)
        saveRegisteredCards(cards)
    }

    fun removeRegisteredCard(tagId: String) {
        val cards = getRegisteredCards().filter { it.tagId != tagId }
        saveRegisteredCards(cards)
    }

    fun isTagRegistered(): Boolean {
        return getRegisteredCards().isNotEmpty()
    }

    fun isTagIdRegistered(tagId: String): Boolean {
        return getRegisteredCards().any { it.tagId == tagId }
    }

    fun clearRegisteredTag() {
        prefs.edit().remove("registered_cards").apply()
        prefs.edit().remove("registered_tag_id").apply() // Clear legacy too
    }

    fun isFirstLaunch(): Boolean {
        return prefs.getBoolean("is_first_launch", true)
    }

    fun setFirstLaunchComplete() {
        prefs.edit().putBoolean("is_first_launch", false).apply()
    }

    // Legacy support - migrate old single card to new format
    init {
        val oldTagId = prefs.getString("registered_tag_id", null)
        if (oldTagId != null && getRegisteredCards().isEmpty()) {
            addRegisteredCard(NfcCard(oldTagId, "Card 1"))
            prefs.edit().remove("registered_tag_id").apply()
        }

        // Clear any expired sessions on initialization
        try {
            val sessionJson = prefs.getString("block_session", null)
            if (sessionJson != null) {
                val session = gson.fromJson(sessionJson, BlockSession::class.java)
                if (session != null && System.currentTimeMillis() > session.endTime) {
                    android.util.Log.d("PreferencesManager", "Clearing expired session in init")
                    clearBlockSession()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("PreferencesManager", "Error checking session in init", e)
        }
    }
}
