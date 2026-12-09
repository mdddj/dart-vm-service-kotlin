package io.github.mdddj.dartvmservice

import kotlinx.serialization.json.Json

/**
 * The [Json] instance every decoder in the library uses.
 *
 * * `ignoreUnknownKeys` mirrors serde's tolerance of fields the spec added later.
 * * `isLenient` accepts the minor deviations a live VM sometimes produces.
 * * `coerceInputValues` maps a `null` where a non-nullable field with a default is
 *   declared back onto that default, mirroring `#[serde(default)]`.
 * * `explicitNulls = false` keeps outgoing payloads free of `null`s.
 */
internal val VmJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = false
    allowTrailingComma = true
}
