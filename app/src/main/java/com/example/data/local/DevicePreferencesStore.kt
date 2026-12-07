package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DeviceRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.kindredDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kindred_guard_device_prefs"
)

data class LocalDevicePrefs(
    val role: DeviceRole = DeviceRole.UNSET,
    val activeChildId: String? = null,
)

class DevicePreferencesStore(context: Context) {
    private val dataStore = context.applicationContext.kindredDataStore

    fun observePrefs(userId: String): Flow<LocalDevicePrefs> =
        dataStore.data.map { prefs ->
            val roleKey = stringPreferencesKey("role_$userId")
            val childKey = stringPreferencesKey("child_$userId")
            LocalDevicePrefs(
                role = DeviceRole.fromRaw(prefs[roleKey]),
                activeChildId = prefs[childKey]?.takeIf { it.isNotBlank() }
            )
        }

    suspend fun setDeviceRole(userId: String, role: DeviceRole) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("role_$userId")] = role.storedValue
        }
    }

    suspend fun setActiveChildId(userId: String, childId: String?) {
        dataStore.edit { prefs ->
            val key = stringPreferencesKey("child_$userId")
            if (childId.isNullOrBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = childId
            }
        }
    }
}
