package com.ra.petik.core.backup

import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.tuning.model.PresetDraft
import com.ra.petik.core.tuning.model.searchKey
import com.ra.petik.core.tuning.validator.validated
import java.io.InputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

sealed interface Exchange
data class SinglePreset(val draft: PresetDraft) : Exchange
data class PersonalCopy(
    val id: String,
    val createdAt: Long,
    val updatedAt: Long,
    val favorite: Boolean,
    val draft: PresetDraft,
)
@Serializable
data class BuiltinPreference(val id: String, val favorite: Boolean, val a4Hz: Int?)

data class Backup(
    val custom: List<PersonalCopy>,
    val builtinPreferences: List<BuiltinPreference>,
    val settings: PetikSettings,
) : Exchange {
    val favoriteCount get() = custom.count { it.favorite } + builtinPreferences.count { it.favorite }
}

fun PresetDraft.availableName(taken: Set<String>): PresetDraft {
    if (searchKey(name) !in taken) return this
    var number = 2
    while (true) {
        val suffix = " (${number++})"
        val length = minOf(name.codePointCount(0, name.length), 60 - suffix.length)
        val proposed = name.substring(0, name.offsetByCodePoints(0, length)).trimEnd() + suffix
        if (searchKey(proposed) !in taken) return copy(name = proposed)
    }
}

object ExchangeJson {
    private const val LIMIT = 10 * 1024 * 1024
    private val format = Json { encodeDefaults = true }
    private val order = JsonArray((6 downTo 1).map { JsonPrimitive(it) })
    private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
    private val meta = setOf("id", "createdAt", "updatedAt", "favorite")

    fun encode(file: Exchange): ByteArray {
        val root = buildJsonObject {
            put("schemaVersion", 1)
            put("stringOrder", order)
            when (file) {
                is SinglePreset -> {
                    require(file.draft.a4Hz != null)
                    put("kind", "preset")
                    put("preset", format.encodeToJsonElement(file.draft.validated()))
                }
                is Backup -> {
                    put("kind", "backup")
                    put("catalogVersion", 1)
                    putJsonArray("custom") {
                        for (item in file.custom) addJsonObject {
                            put("id", item.id)
                            put("createdAt", item.createdAt)
                            put("updatedAt", item.updatedAt)
                            put("favorite", item.favorite)
                            for ((key, value) in format.encodeToJsonElement(item.draft).jsonObject) put(key, value)
                        }
                    }
                    put("builtinPreferences", format.encodeToJsonElement(file.builtinPreferences))
                    put("settings", format.encodeToJsonElement(file.settings))
                }
            }
        }
        return root.toString().encodeToByteArray().also { require(it.size <= LIMIT) }
    }

    fun decode(input: InputStream, catalog: Set<String>): Exchange {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(count > 0 && output.size() + count <= LIMIT)
            output.write(buffer, 0, count)
        }
        val text = output.toByteArray().decodeToString(throwOnInvalidSequence = true)
        checkKeys(text)
        val root = format.parseToJsonElement(text).jsonObject
        require(root["schemaVersion"] == JsonPrimitive(1) && root["stringOrder"] == order)
        val header = setOf("schemaVersion", "stringOrder", "kind")
        if (root["kind"] == JsonPrimitive("preset")) {
            require(root.keys == header + "preset")
            val draft = strict<PresetDraft>(root.getValue("preset")).validated()
            require(draft.a4Hz != null)
            return SinglePreset(draft)
        }
        require(root["kind"] == JsonPrimitive("backup") && root["catalogVersion"] == JsonPrimitive(1))
        require(root.keys == header + setOf("catalogVersion", "custom", "builtinPreferences", "settings"))
        val names = mutableSetOf<String>()
        val ids = mutableSetOf<String>()
        val items = root.getValue("custom").jsonArray.map { row ->
            val obj = row.jsonObject
            val draft = strict<PresetDraft>(JsonObject(obj - meta)).validated()
            val id = strict<String>(obj.getValue("id"))
            val created = strict<Long>(obj.getValue("createdAt"))
            val updated = strict<Long>(obj.getValue("updatedAt"))
            require(uuid.matches(id) && ids.add(id) && names.add(searchKey(draft.name)))
            require(created >= 0 && updated >= created)
            PersonalCopy(id, created, updated, strict(obj.getValue("favorite")), draft)
        }
        val builtins = strict<List<BuiltinPreference>>(root.getValue("builtinPreferences"))
        require(builtins.distinctBy { it.id }.size == builtins.size)
        require(builtins.all { it.id in catalog && (it.a4Hz == null || it.a4Hz in 415..466) })
        return Backup(items, builtins, strict(root.getValue("settings")))
    }

    // Serialization accepts missing defaults and some quoted numbers. The wire format does not.
    private inline fun <reified T> strict(element: JsonElement): T {
        val value = format.decodeFromJsonElement<T>(element)
        require(format.encodeToJsonElement(value) == element)
        return value
    }

    // Check key tokens before building a JsonObject, which would collapse duplicate keys.
    private fun checkKeys(text: String) {
        val stack = ArrayDeque<MutableSet<String>?>()
        var i = 0
        while (i < text.length) {
            when (text[i++]) {
                '{' -> stack.add(mutableSetOf())
                '[' -> stack.add(null)
                '}', ']' -> stack.removeLast()
                '"' -> {
                    val start = i - 1
                    while (i < text.length && text[i] != '"') {
                        if (text[i] == '\\') i++
                        i++
                    }
                    require(i < text.length)
                    val end = ++i
                    while (i < text.length && text[i].isWhitespace()) i++
                    if (i < text.length && text[i] == ':') {
                        val name = format.decodeFromString<String>(text.substring(start, end))
                        require(stack.last()?.add(name) == true)
                    }
                }
            }
            require(stack.size <= 12)
        }
        require(stack.isEmpty())
    }
}
