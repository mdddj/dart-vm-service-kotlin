package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.HttpProfile
import io.github.mdddj.dartvmservice.types.HttpProfileRequest
import io.github.mdddj.dartvmservice.types.HttpProfileRequestSummary
import io.github.mdddj.dartvmservice.types.HttpTimelineLoggingState
import io.github.mdddj.dartvmservice.types.SocketProfile
import io.github.mdddj.dartvmservice.types.SocketProfilingState
import io.github.mdddj.dartvmservice.types.Version
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.KSerializer

/**
 * `dart:io` service extensions: HTTP request monitoring and socket profiling.
 *
 * The VM has no push event for HTTP traffic; tools (DevTools' Network tab
 * included) poll `ext.dart.io.getHttpProfile` with `updatedSince`.
 * [watchHttpRequests] wraps that loop into a [Flow].
 *
 * Only requests made through `dart:io`'s `HttpClient` are visible - that includes
 * `package:http` and `dio` on the VM, but not native stacks such as
 * `cupertino_http`/`cronet_http`. Nothing is recorded before profiling is enabled.
 */
internal const val EXT_IO_PREFIX: String = "ext.dart.io."

/** Settings of [watchHttpRequests]. */
data class HttpWatchOptions(
    /** Pause between polls (default 500 ms). */
    val interval: Duration = 500.milliseconds,
    /** Turn HTTP profiling on before watching (default `true`). */
    val enableLogging: Boolean = true,
    /** Also emit requests recorded before the watch started (default `false`). */
    val includeExisting: Boolean = false,
) {
    fun interval(value: Duration): HttpWatchOptions = copy(interval = value)
    fun enableLogging(value: Boolean): HttpWatchOptions = copy(enableLogging = value)
    fun includeExisting(value: Boolean): HttpWatchOptions = copy(includeExisting = value)
}

private suspend fun <T> VmService.ioExt(
    isolateId: String,
    name: String,
    args: Map<String, String>,
    serializer: KSerializer<T>,
): T = decode(callExtension(isolateId, "$EXT_IO_PREFIX$name", args), serializer)

/** Version of the `dart:io` extension protocol (`ext.dart.io.getVersion`). */
suspend fun VmService.ioGetVersion(isolateId: String): Version =
    ioExt(isolateId, "getVersion", emptyMap(), Version.serializer())

// ---- HTTP ------------------------------------------------------------

/** Whether HTTP profiling is on for this isolate. */
suspend fun VmService.httpLoggingEnabled(isolateId: String): Boolean =
    ioExt(isolateId, "httpEnableTimelineLogging", emptyMap(), HttpTimelineLoggingState.serializer()).enabled

/**
 * Turns HTTP profiling on/off for this isolate. Requests made while it was off are
 * never recorded.
 */
suspend fun VmService.setHttpLoggingEnabled(isolateId: String, enabled: Boolean): Boolean =
    ioExt(
        isolateId,
        "httpEnableTimelineLogging",
        mapOf("enabled" to enabled.toString()),
        HttpTimelineLoggingState.serializer(),
    ).enabled

/**
 * Recorded HTTP requests. With [updatedSince] (a previous [HttpProfile.timestamp])
 * only requests that changed afterwards are returned.
 */
suspend fun VmService.getHttpProfile(isolateId: String, updatedSince: Long? = null): HttpProfile =
    ioExt(
        isolateId,
        "getHttpProfile",
        updatedSince?.let { mapOf("updatedSince" to it.toString()) } ?: emptyMap(),
        HttpProfile.serializer(),
    )

/** One request including captured request/response bodies. */
suspend fun VmService.getHttpProfileRequest(isolateId: String, id: String): HttpProfileRequest =
    ioExt(isolateId, "getHttpProfileRequest", mapOf("id" to id), HttpProfileRequest.serializer())

/** Forgets all recorded HTTP requests. */
suspend fun VmService.clearHttpProfile(isolateId: String) {
    callExtension(isolateId, "${EXT_IO_PREFIX}clearHttpProfile")
}

/**
 * Streams HTTP requests of an isolate as they happen.
 *
 * A request is emitted every time it changes (when it starts, when the response
 * begins, when it finishes), so use [HttpProfileRequestSummary.isFinished] to wait
 * for completion. The flow throws and ends if polling fails (connection closed,
 * isolate gone, ...).
 *
 * ```
 * vm.watchHttpRequests(isolateId).collect { req ->
 *     if (req.isFinished) println("${req.method} ${req.uri} -> ${req.statusCode}")
 * }
 * ```
 */
suspend fun VmService.watchHttpRequests(
    isolateId: String,
    options: HttpWatchOptions = HttpWatchOptions(),
): Flow<HttpProfileRequestSummary> {
    if (options.enableLogging) setHttpLoggingEnabled(isolateId, true)
    // Establish the starting point so old requests are skipped unless asked for.
    var cursor: Long? = if (options.includeExisting) null else getHttpProfile(isolateId, null).timestamp

    return flow {
        var first = true
        while (true) {
            if (!first) delay(options.interval)
            first = false
            val profile = getHttpProfile(isolateId, cursor)
            cursor = profile.timestamp
            profile.requests.forEach { emit(it) }
        }
    }
}

// ---- sockets ---------------------------------------------------------

/** Whether socket profiling is on. */
suspend fun VmService.socketProfilingEnabled(isolateId: String): Boolean =
    ioExt(isolateId, "socketProfilingEnabled", emptyMap(), SocketProfilingState.serializer()).enabled

/** Turns socket profiling on/off. */
suspend fun VmService.setSocketProfilingEnabled(isolateId: String, enabled: Boolean): Boolean =
    ioExt(
        isolateId,
        "socketProfilingEnabled",
        mapOf("enabled" to enabled.toString()),
        SocketProfilingState.serializer(),
    ).enabled

/** Recorded socket statistics. */
suspend fun VmService.getSocketProfile(isolateId: String): SocketProfile =
    ioExt(isolateId, "getSocketProfile", emptyMap(), SocketProfile.serializer())

/** Forgets recorded socket statistics. */
suspend fun VmService.clearSocketProfile(isolateId: String) {
    callExtension(isolateId, "${EXT_IO_PREFIX}clearSocketProfile")
}
