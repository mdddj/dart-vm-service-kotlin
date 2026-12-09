package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.Serializable

/**
 * "This object is gone" answer returned instead of the requested type.
 */
@Serializable
data class Sentinel(
    val kind: SentinelKind,
    val valueAsString: String = "",
)

/** Protocol version spoken by the VM (`getVersion`). */
@Serializable
data class Version(val major: Long, val minor: Long)

/** One protocol (core or a middleware extension such as DDS). */
@Serializable
data class Protocol(val protocolName: String, val major: Long, val minor: Long)

@Serializable
data class ProtocolList(val protocols: List<Protocol>)

/** Monotonic microsecond clock (`getVMTimelineMicros`). */
@Serializable
data class Timestamp(val timestamp: Long)

/** A `[origin, origin + extent]` window on the VM's monotonic microsecond clock. */
@Serializable
data class TimeRange(val originMicros: Long, val extentMicros: Long)
