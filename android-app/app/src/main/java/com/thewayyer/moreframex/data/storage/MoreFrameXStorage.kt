package com.thewayyer.moreframex.data.storage

import android.content.Context
import com.thewayyer.moreframex.domain.BenchmarkRecord
import com.thewayyer.moreframex.domain.BenchmarkStageResult
import com.thewayyer.moreframex.domain.CrashLogEntry
import com.thewayyer.moreframex.domain.DefaultProfiles
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.domain.InterpolationMode
import com.thewayyer.moreframex.domain.OutputQualityCheck
import com.thewayyer.moreframex.domain.OutputQualityVerification
import com.thewayyer.moreframex.domain.PerformanceProfile
import com.thewayyer.moreframex.domain.ProcessingConfig
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import com.thewayyer.moreframex.domain.VideoCodecOption
import com.thewayyer.moreframex.domain.XBackend
import org.json.JSONArray
import org.json.JSONObject

class MoreFrameXStorage(context: Context) {
    private val prefs = context.getSharedPreferences("moreframex_prefs", Context.MODE_PRIVATE)

    var onboardingComplete: Boolean
        get() = prefs.getBoolean("onboarding_complete", false)
        set(value) = prefs.edit().putBoolean("onboarding_complete", value).apply()

    var darkTheme: Boolean
        get() = prefs.getBoolean("dark_theme", true)
        set(value) = prefs.edit().putBoolean("dark_theme", value).apply()

    var activeProfileId: String
        get() = prefs.getString("active_profile_id", "preset-balanced") ?: "preset-balanced"
        set(value) = prefs.edit().putString("active_profile_id", value).apply()

    var preferredBackend: XBackend
        get() = runCatching {
            XBackend.valueOf(prefs.getString("preferred_backend", XBackend.AUTO.name) ?: XBackend.AUTO.name)
        }.getOrDefault(XBackend.AUTO)
        set(value) = prefs.edit().putString("preferred_backend", value.name).apply()

    var updateEndpointUrl: String
        get() = prefs.getString("update_endpoint_url", "") ?: ""
        set(value) = prefs.edit().putString("update_endpoint_url", value.trim()).apply()

    var reducedAnimations: Boolean
        get() = prefs.getBoolean("reduced_animations", false)
        set(value) = prefs.edit().putBoolean("reduced_animations", value).apply()

    var defaultResolutionCap: Int
        get() = prefs.getInt("default_resolution_cap", 1080)
        set(value) = prefs.edit().putInt("default_resolution_cap", value).apply()

    var defaultMultiplier: Int
        get() = prefs.getInt("default_multiplier", 2)
        set(value) = prefs.edit().putInt("default_multiplier", value).apply()

    var defaultCodec: VideoCodecOption
        get() = runCatching {
            VideoCodecOption.valueOf(prefs.getString("default_codec", VideoCodecOption.AVC.name) ?: VideoCodecOption.AVC.name)
        }.getOrDefault(VideoCodecOption.AVC)
        set(value) = prefs.edit().putString("default_codec", value.name).apply()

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
                val f = cfg.optJSONObject("filters") ?: JSONObject()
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
                            codec = runCatching {
                                VideoCodecOption.valueOf(cfg.optString("codec", VideoCodecOption.AVC.name))
                            }.getOrDefault(VideoCodecOption.AVC),
                            bitrateMbps = cfg.optInt("bitrateMbps", 0),
                            blockSize = cfg.optInt("blockSize", 16),
                            searchRadius = cfg.optInt("searchRadius", 8),
                            thermalSafeGuard = cfg.optBoolean("thermalSafeGuard", true),
                            preferredBackend = runCatching {
                                XBackend.valueOf(cfg.optString("preferredBackend", XBackend.AUTO.name))
                            }.getOrDefault(XBackend.AUTO),
                            allowUpscale = cfg.optBoolean("allowUpscale", false),
                            filters = FilterParams(
                                brightness = f.optInt("brightness", 0),
                                contrast = f.optInt("contrast", 0),
                                saturation = f.optInt("saturation", 0),
                                warmth = f.optInt("warmth", 0),
                                sharpness = f.optInt("sharpness", 0),
                                noiseReduction = f.optInt("noiseReduction", 0),
                                temporalDenoise = f.optInt("temporalDenoise", 0)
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
                .put("warmth", p.config.filters.warmth)
                .put("sharpness", p.config.filters.sharpness)
                .put("noiseReduction", p.config.filters.noiseReduction)
                .put("temporalDenoise", p.config.filters.temporalDenoise)
            val cfg = JSONObject()
                .put("interpolationMode", p.config.interpolationMode.name)
                .put("fpsMultiplier", p.config.fpsMultiplier)
                .put("targetFpsCap", p.config.targetFpsCap)
                .put("resolutionCap", p.config.resolutionCap)
                .put("codec", p.config.codec.name)
                .put("bitrateMbps", p.config.bitrateMbps)
                .put("blockSize", p.config.blockSize)
                .put("searchRadius", p.config.searchRadius)
                .put("thermalSafeGuard", p.config.thermalSafeGuard)
                .put("preferredBackend", p.config.preferredBackend.name)
                .put("allowUpscale", p.config.allowUpscale)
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

    fun loadHistory(): List<ProcessingHistoryEntry> {
        val raw = prefs.getString("history_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val vObj = o.optJSONObject("verification")
                    val ver = vObj?.let { v ->
                        val cArr = v.optJSONArray("checks") ?: JSONArray()
                        val checks = buildList {
                            for (j in 0 until cArr.length()) {
                                val c = cArr.getJSONObject(j)
                                add(
                                    OutputQualityCheck(
                                        label = c.optString("label"),
                                        expected = c.optString("expected"),
                                        actual = c.optString("actual"),
                                        passed = c.optBoolean("passed", false),
                                        note = c.optString("note").takeIf { it.isNotEmpty() }
                                    )
                                )
                            }
                        }
                        OutputQualityVerification(
                            overallPassed = v.optBoolean("overallPassed", false),
                            actualWidth = v.optInt("actualWidth", 0),
                            actualHeight = v.optInt("actualHeight", 0),
                            actualDurationMs = v.optLong("actualDurationMs", 0L),
                            actualBitrateMbps = v.optDouble("actualBitrateMbps", 0.0),
                            actualCodec = v.optString("actualCodec", "Unknown"),
                            measuredOutputFps = if (v.has("measuredOutputFps") && !v.isNull("measuredOutputFps")) v.optDouble("measuredOutputFps") else null,
                            sourceCapturedFps = if (v.has("sourceCapturedFps") && !v.isNull("sourceCapturedFps")) v.optDouble("sourceCapturedFps") else null,
                            targetOutputFps = v.optInt("targetOutputFps", 30),
                            audioSyncDeltaMs = if (v.has("audioSyncDeltaMs") && !v.isNull("audioSyncDeltaMs")) v.optLong("audioSyncDeltaMs") else null,
                            checks = checks
                        )
                    }
                    add(
                        ProcessingHistoryEntry(
                            id = o.optString("id"),
                            sourceName = o.optString("sourceName"),
                            outputUri = o.optString("outputUri"),
                            status = o.optString("status"),
                            modeLabel = o.optString("modeLabel"),
                            outputResolution = o.optString("outputResolution"),
                            framesWritten = o.optInt("framesWritten", 0),
                            measuredFps = o.optDouble("measuredFps", 0.0),
                            timestampMs = o.optLong("timestampMs", 0L),
                            errorMessage = o.optString("errorMessage").takeIf { it.isNotEmpty() },
                            verification = ver
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(entries: List<ProcessingHistoryEntry>) {
        val arr = JSONArray()
        entries.take(30).forEach { e ->
            val o = JSONObject()
                .put("id", e.id)
                .put("sourceName", e.sourceName)
                .put("outputUri", e.outputUri)
                .put("status", e.status)
                .put("modeLabel", e.modeLabel)
                .put("outputResolution", e.outputResolution)
                .put("framesWritten", e.framesWritten)
                .put("measuredFps", e.measuredFps)
                .put("timestampMs", e.timestampMs)
                .put("errorMessage", e.errorMessage ?: "")
            e.verification?.let { v ->
                val checksArr = JSONArray()
                v.checks.forEach { c ->
                    checksArr.put(
                        JSONObject()
                            .put("label", c.label)
                            .put("expected", c.expected)
                            .put("actual", c.actual)
                            .put("passed", c.passed)
                            .put("note", c.note ?: "")
                    )
                }
                val vo = JSONObject()
                    .put("overallPassed", v.overallPassed)
                    .put("actualWidth", v.actualWidth)
                    .put("actualHeight", v.actualHeight)
                    .put("actualDurationMs", v.actualDurationMs)
                    .put("actualBitrateMbps", v.actualBitrateMbps)
                    .put("actualCodec", v.actualCodec)
                    .put("targetOutputFps", v.targetOutputFps)
                    .put("checks", checksArr)
                v.measuredOutputFps?.let { vo.put("measuredOutputFps", it) }
                v.sourceCapturedFps?.let { vo.put("sourceCapturedFps", it) }
                v.audioSyncDeltaMs?.let { vo.put("audioSyncDeltaMs", it) }
                o.put("verification", vo)
            }
            arr.put(o)
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }

    fun loadCrashLogs(): List<CrashLogEntry> {
        val raw = prefs.getString("crash_logs_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CrashLogEntry(
                            timestampMs = o.optLong("timestampMs", 0L),
                            module = o.optString("module", "X-Core"),
                            message = o.optString("message", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCrashLogs(logs: List<CrashLogEntry>) {
        val arr = JSONArray()
        logs.take(40).forEach { l ->
            arr.put(
                JSONObject()
                    .put("timestampMs", l.timestampMs)
                    .put("module", l.module)
                    .put("message", l.message)
            )
        }
        prefs.edit().putString("crash_logs_json", arr.toString()).apply()
    }

    fun deleteHistoryEntry(id: String): List<ProcessingHistoryEntry> {
        val updated = loadHistory().filterNot { it.id == id }
        saveHistory(updated)
        return updated
    }

    fun loadBenchmarkHistory(): List<BenchmarkRecord> {
        val raw = prefs.getString("benchmark_history_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val sArr = o.optJSONArray("stages") ?: JSONArray()
                    val stages = buildList {
                        for (j in 0 until sArr.length()) {
                            val s = sArr.getJSONObject(j)
                            add(
                                BenchmarkStageResult(
                                    label = s.optString("label", "Stage"),
                                    avgMsPerFrame = s.optDouble("avgMsPerFrame", 0.0),
                                    fps = s.optDouble("fps", 0.0),
                                    iterations = s.optInt("iterations", 1)
                                )
                            )
                        }
                    }
                    add(
                        BenchmarkRecord(
                            timestampMs = o.optLong("timestampMs", 0L),
                            width = o.optInt("width", 320),
                            height = o.optInt("height", 180),
                            profileName = o.optString("profileName", "Default"),
                            stages = stages
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveBenchmarkHistory(records: List<BenchmarkRecord>) {
        val arr = JSONArray()
        records.take(25).forEach { r ->
            val stagesArr = JSONArray()
            r.stages.forEach { s ->
                stagesArr.put(
                    JSONObject()
                        .put("label", s.label)
                        .put("avgMsPerFrame", s.avgMsPerFrame)
                        .put("fps", s.fps)
                        .put("iterations", s.iterations)
                )
            }
            arr.put(
                JSONObject()
                    .put("timestampMs", r.timestampMs)
                    .put("width", r.width)
                    .put("height", r.height)
                    .put("profileName", r.profileName)
                    .put("stages", stagesArr)
            )
        }
        prefs.edit().putString("benchmark_history_json", arr.toString()).apply()
    }
}
