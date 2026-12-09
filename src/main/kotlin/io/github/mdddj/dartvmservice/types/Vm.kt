package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** `@VM`. */
@Serializable
data class VmRef(val name: String)

/** The VM itself (`getVM`). */
@Serializable
data class Vm(
    val name: String,
    val architectureBits: Long,
    @SerialName("hostCPU") val hostCpu: String,
    val operatingSystem: String,
    @SerialName("targetCPU") val targetCpu: String,
    val version: String,
    val pid: Long,
    val startTime: Long,
    val isolates: List<IsolateRef>,
    val isolateGroups: List<IsolateGroupRef> = emptyList(),
    val systemIsolates: List<IsolateRef> = emptyList(),
    val systemIsolateGroups: List<IsolateGroupRef> = emptyList(),
)

/** `@Isolate`. */
@Serializable
data class IsolateRef(
    val id: String,
    val number: String,
    val name: String,
    val isSystemIsolate: Boolean = false,
    val isolateGroupId: String = "",
)

@Serializable
data class IsolateFlag(
    val name: String,
    @SerialName("valueAsString") val valueAsString: String,
)

/** `Isolate` (`getIsolate`). */
@Serializable
data class Isolate(
    val id: String,
    val number: String,
    val name: String,
    val isSystemIsolate: Boolean = false,
    val isolateGroupId: String = "",
    val isolateFlags: List<IsolateFlag> = emptyList(),
    val startTime: Long,
    val runnable: Boolean,
    val livePorts: Long = 0,
    val pauseOnExit: Boolean = false,
    val pauseEvent: Event? = null,
    @Serializable(with = LibraryRefOrNullSerializer::class)
    val rootLib: LibraryRef? = null,
    val libraries: List<LibraryRef> = emptyList(),
    val breakpoints: List<Breakpoint> = emptyList(),
    val error: ErrorObject? = null,
    val exceptionPauseMode: ExceptionPauseMode? = null,
    @SerialName("extensionRPCs") val extensionRpcs: List<String> = emptyList(),
) {
    /** Whether `ext.xxx` has been registered as a service extension on this isolate. */
    fun hasExtension(name: String): Boolean = extensionRpcs.any { it == name }
}

/** `@IsolateGroup`. */
@Serializable
data class IsolateGroupRef(
    val id: String,
    val number: String,
    val name: String,
    val isSystemIsolateGroup: Boolean = false,
)

/** `IsolateGroup` (`getIsolateGroup`). */
@Serializable
data class IsolateGroup(
    val id: String,
    val number: String,
    val name: String,
    val isSystemIsolateGroup: Boolean = false,
    val isolates: List<IsolateRef> = emptyList(),
)

@Serializable
data class MemoryUsage(
    val externalUsage: Long,
    val heapCapacity: Long,
    val heapUsage: Long,
)

@Serializable
data class ProcessMemoryItem(
    val name: String,
    val description: String,
    val size: Long,
    val children: List<ProcessMemoryItem> = emptyList(),
)

@Serializable
data class ProcessMemoryUsage(val root: ProcessMemoryItem)

@Serializable
data class Flag(
    val name: String,
    val comment: String = "",
    val modified: Boolean = false,
    val valueAsString: String? = null,
)

@Serializable
data class FlagList(val flags: List<Flag>)

/**
 * Result of `reloadSources`.
 *
 * The VM may attach extra details (e.g. `notices`); they are kept in [details].
 */
@Serializable(with = ReloadReportSerializer::class)
data class ReloadReport(
    val success: Boolean,
    val details: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class UriList(val uris: List<String?>)

@Serializable
data class PortList(val ports: List<InstanceRef>)

/** `getVMTimelineFlags`. */
@Serializable
data class TimelineFlags(
    val recorderName: String,
    val availableStreams: List<String>,
    val recordedStreams: List<String>,
) {
    /** [availableStreams] as typed values. */
    fun available(): List<TimelineStream> = availableStreams.map(TimelineStream::from)

    /** [recordedStreams] as typed values. */
    fun recorded(): List<TimelineStream> = recordedStreams.map(TimelineStream::from)
}

/** `getVMTimeline`: Chrome trace events. */
@Serializable
data class Timeline(
    val traceEvents: List<JsonElement>,
    val timeOriginMicros: Long,
    val timeExtentMicros: Long,
)

/** `getPerfettoVMTimeline`; [trace] is base64-encoded Perfetto protobuf data. */
@Serializable
data class PerfettoTimeline(
    val trace: String,
    val timeOriginMicros: Long,
    val timeExtentMicros: Long,
)

@Serializable
data class Microtask(
    val id: Long,
    @SerialName("stackTrace") val stackTrace: String,
)

@Serializable
data class QueuedMicrotasks(
    val timestamp: Long,
    val microtasks: List<Microtask>,
)

/** Result of `createIdZone`. */
@Serializable
data class IdZone(
    val id: String,
    val backingBufferKind: IdZoneBackingBufferKind,
    val idAssignmentPolicy: IdAssignmentPolicy,
)
