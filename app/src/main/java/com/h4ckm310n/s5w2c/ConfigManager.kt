package com.h4ckm310n.s5w2c

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

val Context.configDataStore by preferencesDataStore(name = "s5w2c_configs")

object ConfigManager {
    private val defaultConfigs = mapOf(
        "timeout" to "10",
        "port" to "3111",
        "forward_buff_size" to "32"
    )
    private val displayNames = mapOf(
        "timeout" to R.string.proxy_setting_timeout,
        "port" to R.string.proxy_setting_port,
        "forward_buff_size" to R.string.proxy_setting_buffer_size
    )
    private val configs = mutableMapOf<String, Any>()
    private val initLock = Mutex()
    private lateinit var dataStore: DataStore<Preferences>

    suspend fun initConfig(newDataStore: DataStore<Preferences>) = initLock.withLock {
        if (::dataStore.isInitialized) return@withLock
        val saved = newDataStore.data.first()
        val preferences = if (saved.contains(stringPreferencesKey("timeout"))) {
            saved
        } else {
            newDataStore.edit { preferences ->
                defaultConfigs.forEach { (key, value) -> preferences[stringPreferencesKey(key)] = value }
            }
        }
        configs.putAll(defaultConfigs)
        preferences.asMap().forEach { (key, value) -> configs[key.name] = value }
        dataStore = newDataStore
    }

    suspend fun update(newConfigs: MutableList<MutableState<SettingItem>>) {
        newConfigs.forEach { item ->
            configs[item.value.name] = item.value.value
        }
        write(configs)
    }

    fun getDefaultConfigs(): MutableList<MutableState<SettingItem>> {
        return getConfigs(defaultConfigs)
    }

    fun getConfigs(): MutableList<MutableState<SettingItem>> {
        return getConfigs(configs)
    }

    fun getConfig(key: String): Any {
        return configs[key]!!
    }

    @StringRes
    fun getDisplayNameRes(configName: String): Int {
        return displayNames.getValue(configName)
    }

    private suspend fun write(newConfigs: Map<String, Any>) {
        dataStore.edit {
            newConfigs.forEach { (key, value) ->
                when (value) {
                    is Boolean -> it[booleanPreferencesKey(key)] = value
                    is Int -> it[intPreferencesKey(key)] = value
                    is String -> it[stringPreferencesKey(key)] = value
                }
            }
        }
    }

    private fun getConfigs(configs: Map<String, Any>): MutableList<MutableState<SettingItem>> {
        val items = mutableStateListOf<MutableState<SettingItem>>()
        configs.forEach { (name, value) ->
            items.add(mutableStateOf(SettingItem(name, value)))
        }
        return items
    }
}
