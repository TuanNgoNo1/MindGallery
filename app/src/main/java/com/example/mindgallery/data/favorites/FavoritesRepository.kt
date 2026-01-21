package com.example.mindgallery.data.favorites

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.favDataStore by preferencesDataStore(name = "favorites")

class FavoritesRepository(private val appContext: Context) {
    private val KEY: Preferences.Key<Set<String>> =
        stringSetPreferencesKey("favorite_uris")

    /** Dòng dữ liệu sống: Set<uriString> */
    val favoritesFlow: Flow<Set<String>> =
        appContext.favDataStore.data.map { it[KEY] ?: emptySet() }

    suspend fun toggle(uri: String): Boolean {
        var isFav = false
        appContext.favDataStore.edit { pref ->
            val cur = pref[KEY] ?: emptySet()
            isFav = if (cur.contains(uri)) {
                pref[KEY] = cur - uri
                false
            } else {
                pref[KEY] = cur + uri
                true
            }
        }
        return isFav
    }

    suspend fun set(uri: String, fav: Boolean) {
        appContext.favDataStore.edit { pref ->
            val cur = pref[KEY] ?: emptySet()
            pref[KEY] = if (fav) cur + uri else cur - uri
        }
    }
}
