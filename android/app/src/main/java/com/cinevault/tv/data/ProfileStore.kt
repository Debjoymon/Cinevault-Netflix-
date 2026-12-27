package com.cinevault.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Profile(val id: String, val name: String, val color: Int)

/** "main" uses the original library keys, so existing data stays with it. */
const val MAIN_PROFILE = "main"
fun profileSuffix(id: String) = if (id == MAIN_PROFILE) "" else ".$id"

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("cinevault_profiles", Context.MODE_PRIVATE)

    var activeId: String
        get() = prefs.getString("active", MAIN_PROFILE) ?: MAIN_PROFILE
        set(value) = prefs.edit().putString("active", value).apply()

    fun load(): List<Profile> = runCatching {
        val a = JSONArray(prefs.getString("list", null))
        List(a.length()) { i ->
            a.getJSONObject(i).let { Profile(it.getString("id"), it.getString("name"), it.getInt("color")) }
        }
    }.getOrDefault(listOf(Profile(MAIN_PROFILE, "User", 0)))

    fun save(list: List<Profile>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)) }
        prefs.edit().putString("list", a.toString()).apply()
    }
}
