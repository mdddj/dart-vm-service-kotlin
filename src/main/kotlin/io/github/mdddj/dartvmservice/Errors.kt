package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.ErrorObject
import io.github.mdddj.dartvmservice.types.Sentinel
import kotlin.time.Duration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Every error this library can produce.
 *
 * Named [VmServiceException] rather than `Error` to avoid clashing with
 * [kotlin.Error]. The sealed hierarchy mirrors the reference crate's `Error` enum
 * one to one.
 */
sealed class VmServiceException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    /** The URL given to [VmService.connect] is unusable. */
    class InvalidUrl(val url: String, val reason: String) :
        VmServiceException("invalid VM service url `$url`: $reason")

    /** WebSocket transport failure. */
    class WebSocket(cause: Throwable) :
        VmServiceException("websocket error: ${cause.message}", cause)

    /** A payload could not be (de)serialized. */
    class Json(cause: Throwable) :
        VmServiceException("json error: ${cause.message}", cause)

    /** The VM answered with a JSON-RPC `error` object. */
    class Rpc(val error: RpcError) : VmServiceException("rpc error: $error")

    /** The VM answered with a [Sentinel] (e.g. the isolate/object was collected or expired). */
    class Sentinel(val sentinel: io.github.mdddj.dartvmservice.types.Sentinel) :
        VmServiceException("sentinel returned: ${sentinel.kind} (${sentinel.valueAsString})")

    /** The VM answered a `Success|Error` RPC (such as `setFlag`) with an `Error` object. */
    class Vm(val error: ErrorObject) : VmServiceException("VM reported an error: ${error.message}")

    /** The operation needs something the connected VM / tooling does not offer. */
    class Unsupported(message: String) : VmServiceException("unsupported: $message")

    /** A lookup (e.g. "the main isolate") came back empty. */
    class NotFound(message: String) : VmServiceException("not found: $message")

    /** The connection is closed (by either side). */
    data object Closed : VmServiceException("connection closed")

    /** No response arrived in time. */
    class Timeout(val duration: Duration) : VmServiceException("request timed out after $duration")

    /** The peer sent something that violates the protocol. */
    class Protocol(message: String) : VmServiceException("protocol violation: $message")

    /** The RPC error code if this is [Rpc]. */
    val rpcCode: RpcErrorCode? get() = (this as? Rpc)?.error?.typedCode

    /** `true` when this is the `Collected`/`Expired`/... sentinel answer. */
    val isSentinel: Boolean get() = this is Sentinel
}

/** A JSON-RPC `error` object as sent by the VM. */
@Serializable
data class RpcError(
    val code: Long,
    val message: String,
    val data: JsonElement? = null,
) {
    /** Typed view of [code]. */
    val typedCode: RpcErrorCode get() = RpcErrorCode.from(code)

    /** The `data.details` string the VM usually attaches, if any. */
    val details: String?
        get() = ((data as? JsonObject)?.get("details") as? JsonPrimitive)?.contentOrNull

    override fun toString(): String = "[$code] $message"
}

/**
 * Error codes: the JSON-RPC 2.0 standard ones plus the VM-specific 100..=115
 * range documented in the Service Protocol ("RPCs, Requests, and Responses").
 */
sealed interface RpcErrorCode {
    /** Numeric wire value. */
    val value: Long

    // --- JSON-RPC 2.0 standard ---
    data object ParseError : RpcErrorCode { override val value = -32700L }
    data object InvalidRequest : RpcErrorCode { override val value = -32600L }
    data object MethodNotFound : RpcErrorCode { override val value = -32601L }
    data object InvalidParams : RpcErrorCode { override val value = -32602L }
    data object InternalError : RpcErrorCode { override val value = -32603L }

    // --- Dart VM specific ---
    /** 100: the operation is unable to complete because a feature is disabled. */
    data object FeatureDisabled : RpcErrorCode { override val value = 100L }

    /** 101: this operation is only valid when the VM is paused. */
    data object VmMustBePaused : RpcErrorCode { override val value = 101L }

    /** 102: the VM is unable to add a breakpoint at the specified line or function. */
    data object CannotAddBreakpoint : RpcErrorCode { override val value = 102L }

    /** 103: the client is already subscribed to the specified stream. */
    data object StreamAlreadySubscribed : RpcErrorCode { override val value = 103L }

    /** 104: the client is not subscribed to the specified stream. */
    data object StreamNotSubscribed : RpcErrorCode { override val value = 104L }

    /** 105: this operation cannot happen until the isolate is runnable. */
    data object IsolateMustBeRunnable : RpcErrorCode { override val value = 105L }

    /** 106: this operation is only valid when the isolate is paused. */
    data object IsolateMustBePaused : RpcErrorCode { override val value = 106L }

    /** 107: the isolate could not be resumed. */
    data object CannotResume : RpcErrorCode { override val value = 107L }

    /** 108: the isolate is currently processing another reload request. */
    data object IsolateIsReloading : RpcErrorCode { override val value = 108L }

    /** 109: the isolate has an unhandled exception and can no longer be reloaded. */
    data object IsolateCannotBeReloaded : RpcErrorCode { override val value = 109L }

    /** 110: failed to find differences in the last hot reload request. */
    data object IsolateMustHaveReloaded : RpcErrorCode { override val value = 110L }

    /** 111: a service with this name was already registered by this client. */
    data object ServiceAlreadyRegistered : RpcErrorCode { override val value = 111L }

    /** 112: failed to fulfil a service request, the handler is probably gone. */
    data object ServiceDisappeared : RpcErrorCode { override val value = 112L }

    /** 113: request to compile an expression failed. */
    data object ExpressionCompilationError : RpcErrorCode { override val value = 113L }

    /** 114: the timeline request could not be completed with the current configuration. */
    data object InvalidTimelineRequest : RpcErrorCode { override val value = 114L }

    /** 115: information about queued microtasks cannot be retrieved. */
    data object CannotGetQueuedMicrotasks : RpcErrorCode { override val value = 115L }

    /** Any code not listed above (service extensions use their own codes). */
    data class Other(override val value: Long) : RpcErrorCode

    companion object {
        /** Maps a numeric wire code onto its typed value. */
        fun from(code: Long): RpcErrorCode = when (code) {
            -32700L -> ParseError
            -32600L -> InvalidRequest
            -32601L -> MethodNotFound
            -32602L -> InvalidParams
            -32603L -> InternalError
            100L -> FeatureDisabled
            101L -> VmMustBePaused
            102L -> CannotAddBreakpoint
            103L -> StreamAlreadySubscribed
            104L -> StreamNotSubscribed
            105L -> IsolateMustBeRunnable
            106L -> IsolateMustBePaused
            107L -> CannotResume
            108L -> IsolateIsReloading
            109L -> IsolateCannotBeReloaded
            110L -> IsolateMustHaveReloaded
            111L -> ServiceAlreadyRegistered
            112L -> ServiceDisappeared
            113L -> ExpressionCompilationError
            114L -> InvalidTimelineRequest
            115L -> CannotGetQueuedMicrotasks
            else -> Other(code)
        }
    }
}
