package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** `LogRecord` carried by `Logging` events. */
@Serializable
data class LogRecord(
    val message: InstanceRef,
    val time: Long,
    val level: Long,
    val sequenceNumber: Long,
    val loggerName: InstanceRef,
    val zone: InstanceRef,
    val error: InstanceRef,
    val stackTrace: InstanceRef,
)

/**
 * An asynchronous notification from the VM.
 *
 * Which optional fields are populated depends on [kind]; the field docs follow
 * the spec.
 */
@Serializable
data class Event(
    val kind: EventKind,
    val isolateGroup: IsolateGroupRef? = null,
    val isolate: IsolateRef? = null,
    val vm: VmRef? = null,
    val timestamp: Long = 0,

    // Pause / breakpoint events.
    val breakpoint: Breakpoint? = null,
    val pauseBreakpoints: List<Breakpoint>? = null,
    val topFrame: Frame? = null,
    val exception: InstanceRef? = null,
    val atAsyncSuspension: Boolean? = null,

    /** `Inspect` event payload. */
    val inspectee: InstanceRef? = null,

    /** `WriteEvent`: base64 encoded bytes written to stdout/stderr. */
    val bytes: String? = null,

    /** `GC` event: type of collection. */
    val gcType: String? = null,

    /** `Extension` event (`developer.postEvent`). */
    @SerialName("extensionRPC") val extensionRpc: String? = null,
    val extensionKind: String? = null,
    val extensionData: JsonElement? = null,

    /** `TimelineEvents`. */
    val timelineEvents: List<JsonElement>? = null,

    /** `TimelineStreamSubscriptionsUpdate`. */
    val updatedStreams: List<String>? = null,

    /** `IsolateReload`. */
    val status: String? = null,
    val reloadFailureReason: String? = null,

    /** `Logging`. */
    val logRecord: LogRecord? = null,

    /** `TimerSignificantlyOverdue` and similar. */
    val details: String? = null,

    /** `ServiceRegistered` / `ServiceUnregistered`. */
    val service: String? = null,
    val method: String? = null,
    val alias: String? = null,

    /** `VMFlagUpdate`. */
    val flag: String? = null,
    val newValue: String? = null,

    /** `HeapSnapshot`: whether this is the last chunk. */
    val last: Boolean? = null,

    /** `UserTagChanged`. */
    val updatedTag: String? = null,
    val previousTag: String? = null,

    /** `CpuSamples`. */
    val cpuSamples: CpuSamplesEvent? = null,
) {
    /** Decodes [bytes] (stdout/stderr `WriteEvent`) from base64. */
    fun decodedBytes(): ByteArray? = decodeBase64(bytes)

    /** Decodes [bytes] as lossy UTF-8 text. */
    fun text(): String? = decodedBytes()?.toString(Charsets.UTF_8)
}
