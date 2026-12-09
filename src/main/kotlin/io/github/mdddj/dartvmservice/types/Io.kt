package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Remote/local endpoint of a connection. */
@Serializable
data class ConnectionInfo(
    val localPort: Long,
    val remoteAddress: String,
    val remotePort: Long,
)

/**
 * Lifecycle marker of a request ("Connection established", "Request sent",
 * "Waiting (TTFB)", "Content Download", …).
 */
@Serializable
data class HttpProfileEvent(
    /** Microseconds on the VM's monotonic clock. */
    val timestamp: Long,
    val event: String,
    val arguments: JsonElement? = null,
)

/** What the app sent. */
@Serializable
data class HttpRequestData(
    val headers: Map<String, List<String>> = emptyMap(),
    val connectionInfo: ConnectionInfo? = null,
    val contentLength: Long? = null,
    val cookies: List<JsonElement> = emptyList(),
    val followRedirects: Boolean? = null,
    val maxRedirects: Long? = null,
    val method: String? = null,
    val persistentConnection: Boolean? = null,
    val uri: String? = null,
    val filterKey: String? = null,
    /**
     * Set when the request failed before a response arrived
     * (connection refused, DNS failure, …).
     */
    val error: String? = null,
    val startTime: Long? = null,
    val endTime: Long? = null,
)

/** What came back. Absent while the response has not started (or for failures). */
@Serializable
data class HttpResponseData(
    val startTime: Long? = null,
    val endTime: Long? = null,
    val headers: Map<String, List<String>> = emptyMap(),
    val statusCode: Long? = null,
    val reasonPhrase: String? = null,
    val contentLength: Long? = null,
    val compressionState: String? = null,
    val cookies: List<JsonElement> = emptyList(),
    val isRedirect: Boolean? = null,
    val persistentConnection: Boolean? = null,
    val redirects: List<JsonElement> = emptyList(),
    val connectionInfo: ConnectionInfo? = null,
    val error: String? = null,
)

/** One HTTP request as listed by `getHttpProfile` (`@HttpProfileRequest`). */
@Serializable
data class HttpProfileRequestSummary(
    /** Pass to `VmService.getHttpProfileRequest`. */
    val id: String,
    val isolateId: String,
    val method: String,
    val uri: String,
    /** Microseconds on the VM's monotonic clock. */
    val startTime: Long,
    /** Absent while the request is still in flight. */
    val endTime: Long? = null,
    val events: List<HttpProfileEvent> = emptyList(),
    val request: HttpRequestData? = null,
    val response: HttpResponseData? = null,
) {
    /** HTTP status code, once a response has started. */
    val statusCode: Long? get() = response?.statusCode

    /** Error message if the request failed before getting a response. */
    val error: String? get() = request?.error

    /** The request is over (completed, failed or cancelled). */
    val isFinished: Boolean get() = endTime != null

    /** Wall time in microseconds, if finished. */
    val durationMicros: Long? get() = endTime?.let { it - startTime }

    /** Request header (case-insensitive name), first value. */
    fun requestHeader(name: String): String? = header(request?.headers, name)

    /** Response header (case-insensitive name), first value. */
    fun responseHeader(name: String): String? = header(response?.headers, name)

    private fun header(headers: Map<String, List<String>>?, name: String): String? =
        headers?.entries?.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()
}

/** `getHttpProfile`. */
@Serializable
data class HttpProfile(
    /** Pass back as `updatedSince` to receive only newer changes. */
    val timestamp: Long,
    val requests: List<HttpProfileRequestSummary>,
)

/**
 * `getHttpProfileRequest`: the [HttpProfileRequestSummary] plus the captured
 * bodies. Decoded by [HttpProfileRequestSerializer] because the protocol flattens
 * the summary into the request object.
 */
@Serializable(with = HttpProfileRequestSerializer::class)
data class HttpProfileRequest(
    val summary: HttpProfileRequestSummary,
    val requestBody: List<Int> = emptyList(),
    val responseBody: List<Int> = emptyList(),
) {
    /** Response body as lossy UTF-8. */
    fun responseText(): String = responseBody.toByteArray().toString(Charsets.UTF_8)

    /** Request body as lossy UTF-8. */
    fun requestText(): String = requestBody.toByteArray().toString(Charsets.UTF_8)
}

private fun List<Int>.toByteArray(): ByteArray = ByteArray(size) { this[it].toByte() }

/** State of `httpEnableTimelineLogging` (which also switches HTTP profiling on). */
@Serializable
data class HttpTimelineLoggingState(val enabled: Boolean)

/** State of `socketProfilingEnabled`. */
@Serializable
data class SocketProfilingState(val enabled: Boolean)

/**
 * `getSocketProfile`. The per-socket entries are kept as raw JSON: their shape
 * was not observable in the reference check (they stayed empty for HTTP traffic).
 */
@Serializable
data class SocketProfile(val sockets: List<JsonElement> = emptyList())
