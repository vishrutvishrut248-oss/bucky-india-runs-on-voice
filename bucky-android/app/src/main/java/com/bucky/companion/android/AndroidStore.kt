package com.bucky.companion.android

import android.content.Context
import android.content.SharedPreferences
import com.bucky.companion.data.KeyValueStore

class PrefsStore(private val prefs: SharedPreferences) : KeyValueStore {
    constructor(context: Context) : this(context.getSharedPreferences("bucky", Context.MODE_PRIVATE))
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) { prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply() }
}
