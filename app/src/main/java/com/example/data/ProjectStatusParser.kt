package com.example.data

import com.example.domain.TailscaleSecurity
import com.example.model.ComponentStatus
import com.example.model.MilestoneEntry
import com.example.model.ProjectStatusSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Port of public/command-center-preview.html project-status.json loader & validator.
 */
object ProjectStatusParser {

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawText: String, sizeBytes: Long, sourceLabel: String): Result<ProjectStatusSnapshot> {
        if (sizeBytes > TailscaleSecurity.MAX_STATUS_FILE_BYTES) {
            return Result.failure(IllegalArgumentException("File too large (exceeds 2 MB limit)."))
        }
        return runCatching {
            val root = json.parseToJsonElement(rawText).jsonObject
            val componentsObj = root["components"] as? JsonObject
                ?: throw IllegalArgumentException("Missing components object in status JSON.")

            val components = componentsObj.entries.mapNotNull { (key, value) ->
                val obj = value as? JsonObject ?: return@mapNotNull null
                val status = obj.stringField("status") ?: "Unknown"
                val next = obj.stringField("next")
                    ?: obj.stringField("notes")
                    ?: obj.stringField("cloud")
                    ?: ""
                val extra = buildString {
                    obj.stringField("test_result")?.let { append(it) }
                    val features = (obj["features"] as? JsonArray)?.mapNotNull {
                        (it as? JsonPrimitive)?.contentOrNull
                    }
                    if (!features.isNullOrEmpty()) {
                        if (isNotEmpty()) append("\n")
                        append("Features: ${features.joinToString(", ")}")
                    }
                    val times = (obj["target_local_times"] as? JsonArray)?.mapNotNull {
                        (it as? JsonPrimitive)?.contentOrNull
                    }
                    if (!times.isNullOrEmpty()) {
                        if (isNotEmpty()) append("\n")
                        val tz = obj.stringField("timezone") ?: "local"
                        append("Schedule: ${times.joinToString(", ")} ($tz)")
                    }
                }
                ComponentStatus(
                    key = key,
                    displayName = key.replace('_', ' '),
                    status = status,
                    nextAction = next,
                    extraNotes = extra
                )
            }

            val milestones = (root["milestones"] as? JsonArray)?.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                MilestoneEntry(
                    date = obj.stringField("date") ?: "",
                    event = obj.stringField("event") ?: ""
                )
            }.orEmpty()

            val nextSteps = (root["next_steps"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            }.orEmpty()

            ProjectStatusSnapshot(
                project = root.stringField("project") ?: "Android Automation",
                edition = root.stringField("edition") ?: "Standard",
                version = root.stringField("version") ?: "1.2.0",
                updatedAt = root.stringField("updated_at") ?: "timestamp unavailable",
                repository = root.stringField("repository") ?: "",
                scope = root.stringField("scope") ?: "",
                components = components,
                milestones = milestones,
                nextSteps = nextSteps,
                sourceLabel = sourceLabel
            )
        }
    }

    private fun JsonObject.stringField(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
