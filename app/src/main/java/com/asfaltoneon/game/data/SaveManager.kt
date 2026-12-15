package com.asfaltoneon.game.data

import android.content.Context
import org.json.JSONObject

data class SaveData(
    val money: Int = 5000,
    val reputation: Int = 0,
    val missionIndex: Int = 0,
    val timeOfDay: Float = 17.5f
)

class SaveManager(context: Context) {
    private val prefs = context.getSharedPreferences("asfalto_neon_save", Context.MODE_PRIVATE)

    fun save(data: SaveData) {
        val json = JSONObject().apply {
            put("money", data.money)
            put("reputation", data.reputation)
            put("missionIndex", data.missionIndex)
            put("timeOfDay", data.timeOfDay.toDouble())
        }
        prefs.edit().putString("save_slot_0", json.toString()).apply()
    }

    fun load(): SaveData {
        val raw = prefs.getString("save_slot_0", null) ?: return SaveData()
        return try {
            val json = JSONObject(raw)
            SaveData(
                money = json.optInt("money", 5000),
                reputation = json.optInt("reputation", 0),
                missionIndex = json.optInt("missionIndex", 0),
                timeOfDay = json.optDouble("timeOfDay", 17.5).toFloat()
            )
        } catch (_: Exception) {
            SaveData()
        }
    }
}
