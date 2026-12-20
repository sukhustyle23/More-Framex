package com.thewayyer.moreframex.data.storage

import android.content.Context
import com.thewayyer.moreframex.domain.DefaultProfiles
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.domain.InterpolationMode
import com.thewayyer.moreframex.domain.PerformanceProfile
import com.thewayyer.moreframex.domain.ProcessingConfig
import org.json.JSONArray
import org.json.JSONObject

class MoreFrameXStorage(context: Context) {
    private val prefs = context.getSharedPreferences("moreframex_prefs", Context.MODE_PRIVATE)

    var redmiSafeMode: Boolean
        get() = prefs.getBoolean("redmi_safe_mode", true)
        set(value) = prefs.edit().putBoolean("redmi_safe_mode", value).apply()

    var darkTheme: Boolean
        get() = prefs.getBoolean("dark_theme", true)
        set(value) = prefs.edit().putBoolean("dark_theme", value).apply()

    var activeProfileId: String
        get() = prefs.getString("active_profile_id", "preset-balanced") ?: "preset-balanced"
        set(value) = prefs.edit().putString("active_profile_id", value).apply()

    var updateEndpointUrl: String
        get() = prefs.getString("update_endpoint_url", "") ?: ""
        set(value) = prefs.edit().putString("update_endpoint_url", value.trim()).apply()

    fun loadProfiles(): List<PerformanceProfile> {
        val builtIns = DefaultProfiles.builtIns()
        val raw = prefs.getString("profiles_json", null) ?: return builtIns
        return runCatching {
            val arr = JSONArray(raw)
            val custom = mutableListOf<PerformanceProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optBoolean("isBuiltIn", false)) continue
                val cfg = o.getJSONObject("config")
                val f = cfg.getJSONObject("filters")
                custom.add(
                    PerformanceProfile(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        description = o.optString("description", "Custom profile"),
                        isBuiltIn = false,
                        config = ProcessingConfig(
                            interpolationMode = runCatching {
                                InterpolationMode.valueOf(cfg.getString("interpolationMode"))
                            }.getOrDefault(InterpolationMode.MOTION_COMPENSATED),
                            fpsMultiplier = cfg.optInt("fpsMultiplier", 2),
                            targetFpsCap = cfg.optInt("targetFpsCap", 30),
                            resolutionCap = cfg.optInt("resolutionCap", 480),
                            blockSize = cfg.optInt("blockSize", 16),
                            searchRadius = cfg.optInt("searchRadius", 8),
                            thermalSafeGuard = cfg.optBoolean("thermalSafeGuard", true),
                            filters = FilterParams(
                                brightness = f.optInt("brightness", 0),
                                contrast = f.optInt("contrast", 0),
                                saturation = f.optInt("saturation", 0),
                                sharpness = f.optInt("sharpness", 0),
                                noiseReduction = f.optInt("noiseReduction", 0)
                            )
                        )
                    )
                )
            }
            builtIns + custom
        }.getOrDefault(builtIns)
    }

    fun saveProfiles(profiles: List<PerformanceProfile>) {
        val arr = JSONArray()
        profiles.filter { !it.isBuiltIn }.forEach { p ->
            val filters = JSONObject()
                .put("brightness", p.config.filters.brightness)
                .put("contrast", p.config.filters.contrast)
                .put("saturation", p.config.filters.saturation)
                .put("sharpness", p.config.filters.sharpness)
                .put("noiseReduction", p.config.filters.noiseReduction)
            val cfg = JSONObject()
                .put("interpolationMode", p.config.interpolationMode.name)
                .put("fpsMultiplier", p.config.fpsMultiplier)
                .put("targetFpsCap", p.config.targetFpsCap)
                .put("resolutionCap", p.config.resolutionCap)
                .put("blockSize", p.config.blockSize)
                .put("searchRadius", p.config.searchRadius)
                .put("thermalSafeGuard", p.config.thermalSafeGuard)
                .put("filters", filters)
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("isBuiltIn", false)
                    .put("config", cfg)
            )
        }
        prefs.edit().putString("profiles_json", arr.toString()).apply()
    }
}
