package kr.stonecold.roottapper.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kr.stonecold.roottapper.model.TapConfig
import kr.stonecold.roottapper.model.TapPoint
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TapProfile(val id: String, val name: String, val config: TapConfig)
data class ProfileState(val profiles: List<TapProfile>, val selectedId: String) {
    val selected: TapProfile get() = profiles.first { it.id == selectedId }
}

class TapConfigRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("root_tapper_prefs", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()
    private val _config = MutableStateFlow(_state.value.selected.config)
    val config: StateFlow<TapConfig> = _config.asStateFlow()

    fun reload() { publish(loadState()) }

    fun selectProfile(id: String) {
        val state = loadState()
        if (state.profiles.any { it.id == id }) save(state.copy(selectedId = id))
    }

    fun addProfile(name: String): Boolean {
        val state = loadState()
        val trimmed = name.trim()
        if (trimmed.isEmpty() || state.profiles.any { it.name.equals(trimmed, ignoreCase = true) }) return false
        val profile = TapProfile(UUID.randomUUID().toString(), trimmed, state.selected.config)
        save(ProfileState(state.profiles + profile, profile.id))
        return true
    }

    fun deleteSelectedProfile() {
        val state = loadState()
        if (state.profiles.size <= 1) return
        val remaining = state.profiles.filterNot { it.id == state.selectedId }
        save(ProfileState(remaining, remaining.first().id))
    }

    fun updateConfig(newConfig: TapConfig, profileId: String = loadState().selectedId) {
        val state = loadState()
        if (state.profiles.none { it.id == profileId }) return
        val count = newConfig.count.coerceIn(1, TapConfig.MAX_POINTS)
        val points = List(count) { newConfig.points.getOrElse(it) { TapConfig.defaultPoint(it) } }
        val sanitized = newConfig.copy(count = count, intervalMs = newConfig.intervalMs.coerceAtLeast(10), points = points)
        save(state.copy(profiles = state.profiles.map {
            if (it.id == profileId) it.copy(config = sanitized) else it
        }))
    }

    private fun publish(state: ProfileState) {
        _state.value = state
        _config.value = state.selected.config
    }

    private fun save(state: ProfileState) {
        val profiles = JSONArray()
        state.profiles.forEach { profile ->
            val points = JSONArray()
            profile.config.points.forEach { points.put(JSONObject().put("x", it.x).put("y", it.y)) }
            profiles.put(JSONObject().put("id", profile.id).put("name", profile.name)
                .put("count", profile.config.count).put("interval", profile.config.intervalMs).put("points", points))
        }
        prefs.edit {
            putString("profiles", profiles.toString())
            putString("selected_profile", state.selectedId)
        }
        publish(state)
    }

    private fun loadState(): ProfileState {
        val profiles = runCatching {
            val array = JSONArray(prefs.getString("profiles", null) ?: "[]")
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                val count = item.getInt("count").coerceIn(1, TapConfig.MAX_POINTS)
                val points = item.getJSONArray("points")
                TapProfile(item.getString("id"), item.getString("name"), TapConfig(count,
                    item.getLong("interval").coerceAtLeast(10), List(count) { i ->
                        val point = points.optJSONObject(i)
                        val fallback = TapConfig.defaultPoint(i)
                        TapPoint(point?.optInt("x", fallback.x) ?: fallback.x, point?.optInt("y", fallback.y) ?: fallback.y)
                    }))
            }
        }.getOrDefault(emptyList())
        if (profiles.isNotEmpty()) {
            val selected = prefs.getString("selected_profile", null)
            return ProfileState(profiles, profiles.firstOrNull { it.id == selected }?.id ?: profiles.first().id)
        }
        val oldCount = if (prefs.getString("mode", "THREE") == "SIX") 6 else 3
        val count = prefs.getInt("count", oldCount).coerceIn(1, TapConfig.MAX_POINTS)
        val points = List(count) { index ->
            val default = TapConfig.defaultPoint(index)
            TapPoint(prefs.getInt("point_x_$index", default.x), prefs.getInt("point_y_$index", default.y))
        }
        val profile = TapProfile("default", "기본", TapConfig(count, prefs.getLong("interval_ms", 100).coerceAtLeast(10), points))
        return ProfileState(listOf(profile), profile.id)
    }
}
