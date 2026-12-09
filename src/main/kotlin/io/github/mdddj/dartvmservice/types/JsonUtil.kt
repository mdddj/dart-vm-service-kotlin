package io.github.mdddj.dartvmservice.types

import java.util.Base64
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Decodes standard base64, returning `null` for input that is absent or malformed. */
internal fun decodeBase64(value: String?): ByteArray? {
    if (value == null) return null
    return runCatching { Base64.getDecoder().decode(value) }.getOrNull()
}

/**
 * The `type` property with a leading `@` removed, exactly as the VM tags its
 * polymorphic answers (`@Instance`, `@Class`, …).
 */
internal fun JsonElement?.typeName(): String {
    val obj = this as? JsonObject ?: return ""
    val raw = (obj["type"] as? JsonPrimitive)?.contentOrNull ?: return ""
    return raw.removePrefix("@")
}

/**
 * The VM writes missing references either as `null` or as an `@Instance` of kind
 * `Null`; both mean "absent" (mirrors the reference crate's `de_opt_ref`).
 */
internal fun JsonElement?.isNullReference(): Boolean {
    if (this == null || this is JsonNull) return true
    val obj = this as? JsonObject ?: return false
    if (obj.typeName() != "Instance") return false
    return (obj["kind"] as? JsonPrimitive)?.contentOrNull == "Null"
}
