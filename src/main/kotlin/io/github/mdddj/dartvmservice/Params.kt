package io.github.mdddj.dartvmservice

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Tiny helper for building JSON-RPC named parameters. */
internal class Params {
    private val map = LinkedHashMap<String, JsonElement>()

    /** Adds a required parameter. */
    fun with(key: String, value: String): Params = apply { map[key] = JsonPrimitive(value) }

    fun with(key: String, value: Boolean): Params = apply { map[key] = JsonPrimitive(value) }

    fun with(key: String, value: Long): Params = apply { map[key] = JsonPrimitive(value) }

    fun with(key: String, value: Int): Params = with(key, value.toLong())

    fun with(key: String, value: Double): Params = apply { map[key] = JsonPrimitive(value) }

    fun with(key: String, value: JsonElement): Params = apply { map[key] = value }

    fun with(key: String, values: List<String>): Params =
        apply { map[key] = JsonArray(values.map { JsonPrimitive(it) }) }

    /** Adds an optional parameter; `null` is omitted from the request. */
    fun opt(key: String, value: String?): Params = apply { if (value != null) map[key] = JsonPrimitive(value) }

    fun opt(key: String, value: Boolean?): Params = apply { if (value != null) map[key] = JsonPrimitive(value) }

    fun opt(key: String, value: Long?): Params = apply { if (value != null) map[key] = JsonPrimitive(value) }

    fun opt(key: String, values: List<String>?): Params = apply {
        if (values != null) map[key] = JsonArray(values.map { JsonPrimitive(it) })
    }

    fun optJson(key: String, value: JsonElement?): Params = apply { if (value != null) map[key] = value }

    fun toJson(): JsonObject = JsonObject(map)
}
