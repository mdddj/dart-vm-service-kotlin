package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/**
 * How `resume` should step. See `resume`.
 */
@Serializable
enum class StepOption(val wire: String) {
    Into("Into"),
    Over("Over"),
    OverAsyncSuspension("OverAsyncSuspension"),
    Out("Out"),

    /** Rewind to a frame (pair with a frame index, see `VmService.rewind`). */
    Rewind("Rewind"),
}

/** When an isolate pauses on exceptions. */
@Serializable
enum class ExceptionPauseMode(val wire: String) {
    None("None"),
    Unhandled("Unhandled"),
    All("All"),
}

/** Kind of report requested from `getSourceReport`. */
@Serializable
enum class SourceReportKind(val wire: String) {
    Coverage("Coverage"),
    PossibleBreakpoints("PossibleBreakpoints"),
    BranchCoverage("BranchCoverage"),
}

/** Backing storage of an ID zone (`createIdZone`). */
@Serializable
enum class IdZoneBackingBufferKind(val wire: String) {
    Ring("Ring"),
}

/** How an ID zone assigns temporary ids (`createIdZone`). */
@Serializable
enum class IdAssignmentPolicy(val wire: String) {
    AlwaysAllocate("AlwaysAllocate"),
    ReuseExisting("ReuseExisting"),
}

/**
 * Flags that the spec says may be changed at runtime with `setFlag`.
 *
 * Use [Other] for any flag name not modelled here (the VM rejects it if it is not
 * settable).
 */
sealed interface VmFlag {
    val wire: String

    data object PauseIsolatesOnStart : VmFlag { override val wire = "pause_isolates_on_start" }
    data object PauseIsolatesOnExit : VmFlag { override val wire = "pause_isolates_on_exit" }
    data object PauseIsolatesOnUnhandledExceptions : VmFlag {
        override val wire = "pause_isolates_on_unhandled_exceptions"
    }

    /** Sampling period in microseconds (the VM clamps it to a minimum of 50). */
    data object ProfilePeriod : VmFlag { override val wire = "profile_period" }

    /** Enables / disables the profiler. */
    data object Profiler : VmFlag { override val wire = "profiler" }

    data class Other(override val wire: String) : VmFlag
}

/**
 * Timeline streams accepted by `setVMTimelineFlags`.
 *
 * The spec only says "list of timeline stream names"; this set is what a Dart VM
 * reports in `TimelineFlags.availableStreams`. Use [Other] for names newer VMs
 * may add.
 */
sealed interface TimelineStream {
    val wire: String

    data object Api : TimelineStream { override val wire = "API" }
    data object Compiler : TimelineStream { override val wire = "Compiler" }
    data object CompilerVerbose : TimelineStream { override val wire = "CompilerVerbose" }
    data object Dart : TimelineStream { override val wire = "Dart" }
    data object Debugger : TimelineStream { override val wire = "Debugger" }
    data object Embedder : TimelineStream { override val wire = "Embedder" }
    data object Gc : TimelineStream { override val wire = "GC" }
    data object Isolate : TimelineStream { override val wire = "Isolate" }
    data object Microtask : TimelineStream { override val wire = "Microtask" }
    data object Vm : TimelineStream { override val wire = "VM" }
    data class Other(override val wire: String) : TimelineStream

    companion object {
        /** Parses a wire name, falling back to [Other]. */
        fun from(name: String): TimelineStream = when (name) {
            "API" -> Api
            "Compiler" -> Compiler
            "CompilerVerbose" -> CompilerVerbose
            "Dart" -> Dart
            "Debugger" -> Debugger
            "Embedder" -> Embedder
            "GC" -> Gc
            "Isolate" -> Isolate
            "Microtask" -> Microtask
            "VM" -> Vm
            else -> Other(name)
        }
    }
}

/**
 * Shared decoding behaviour of enums the VM sends: a value this library does not
 * know yet decodes to [Unknown] instead of failing, as the spec requires.
 */
internal class WireEnumSerializer<E : Enum<E>>(
    private val values: Array<E>,
    private val unknown: E,
    private val wire: (E) -> String,
) : KSerializer<E> {
    override val descriptor = kotlinx.serialization.descriptors.PrimitiveSerialDescriptor(
        "io.github.mdddj.dartvmservice.WireEnum",
        kotlinx.serialization.descriptors.PrimitiveKind.STRING,
    )

    override fun serialize(encoder: kotlinx.serialization.encoding.Encoder, value: E) {
        encoder.encodeString(wire(value))
    }

    override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): E {
        val name = decoder.decodeString()
        return values.firstOrNull { wire(it) == name } ?: unknown
    }
}

/** Kind of an [Event]. */
@Serializable(with = EventKindSerializer::class)
enum class EventKind(val wire: String, val isPause: Boolean = false) {
    VMUpdate("VMUpdate"),
    VMFlagUpdate("VMFlagUpdate"),
    IsolateStart("IsolateStart"),
    IsolateRunnable("IsolateRunnable"),
    IsolateExit("IsolateExit"),
    IsolateUpdate("IsolateUpdate"),
    IsolateReload("IsolateReload"),
    ServiceExtensionAdded("ServiceExtensionAdded"),
    PauseStart("PauseStart", isPause = true),
    PauseExit("PauseExit", isPause = true),
    PauseBreakpoint("PauseBreakpoint", isPause = true),
    PauseInterrupted("PauseInterrupted", isPause = true),
    PauseException("PauseException", isPause = true),
    PausePostRequest("PausePostRequest", isPause = true),
    Resume("Resume"),
    None("None"),
    BreakpointAdded("BreakpointAdded"),
    BreakpointResolved("BreakpointResolved"),
    BreakpointRemoved("BreakpointRemoved"),
    BreakpointUpdated("BreakpointUpdated"),
    GC("GC"),
    WriteEvent("WriteEvent"),
    Inspect("Inspect"),
    Extension("Extension"),
    Logging("Logging"),
    TimerSignificantlyOverdue("TimerSignificantlyOverdue"),
    TimelineEvents("TimelineEvents"),
    TimelineStreamSubscriptionsUpdate("TimelineStreamSubscriptionsUpdate"),
    ServiceRegistered("ServiceRegistered"),
    ServiceUnregistered("ServiceUnregistered"),
    UserTagChanged("UserTagChanged"),
    CpuSamples("CpuSamples"),

    /** A value this library does not know yet. */
    Unknown(""),
}

internal object EventKindSerializer : KSerializer<EventKind> by WireEnumSerializer(
    EventKind.entries.toTypedArray(),
    EventKind.Unknown,
    EventKind::wire,
)

/** Kind of an [InstanceRef]. */
@Serializable(with = InstanceKindSerializer::class)
enum class InstanceKind(val wire: String) {
    PlainInstance("PlainInstance"),
    Null("Null"),
    Bool("Bool"),
    Double("Double"),
    Int("Int"),
    String("String"),
    List("List"),
    Map("Map"),
    Set("Set"),
    Float32x4("Float32x4"),
    Float64x2("Float64x2"),
    Int32x4("Int32x4"),
    Uint8ClampedList("Uint8ClampedList"),
    Uint8List("Uint8List"),
    Uint16List("Uint16List"),
    Uint32List("Uint32List"),
    Uint64List("Uint64List"),
    Int8List("Int8List"),
    Int16List("Int16List"),
    Int32List("Int32List"),
    Int64List("Int64List"),
    Float32List("Float32List"),
    Float64List("Float64List"),
    Int32x4List("Int32x4List"),
    Float32x4List("Float32x4List"),
    Float64x2List("Float64x2List"),
    Record("Record"),
    StackTrace("StackTrace"),
    Closure("Closure"),
    MirrorReference("MirrorReference"),
    RegExp("RegExp"),
    WeakProperty("WeakProperty"),
    WeakReference("WeakReference"),
    Type("Type"),
    TypeParameter("TypeParameter"),
    TypeRef("TypeRef"),
    FunctionType("FunctionType"),
    RecordType("RecordType"),
    BoundedType("BoundedType"),
    ReceivePort("ReceivePort"),
    UserTag("UserTag"),
    Finalizer("Finalizer"),
    NativeFinalizer("NativeFinalizer"),
    FinalizerEntry("FinalizerEntry"),
    Pointer("Pointer"),
    Unknown(""),
}

internal object InstanceKindSerializer : KSerializer<InstanceKind> by WireEnumSerializer(
    InstanceKind.entries.toTypedArray(),
    InstanceKind.Unknown,
    InstanceKind::wire,
)

/** Why a [Sentinel] was returned. */
@Serializable(with = SentinelKindSerializer::class)
enum class SentinelKind(val wire: String) {
    Collected("Collected"),
    Expired("Expired"),
    NotInitialized("NotInitialized"),
    BeingInitialized("BeingInitialized"),
    OptimizedOut("OptimizedOut"),
    Free("Free"),
    Unknown(""),
}

internal object SentinelKindSerializer : KSerializer<SentinelKind> by WireEnumSerializer(
    SentinelKind.entries.toTypedArray(),
    SentinelKind.Unknown,
    SentinelKind::wire,
)

/** Kind of an [ErrorRef] / [ErrorObject]. */
@Serializable(with = ErrorKindSerializer::class)
enum class ErrorKind(val wire: String) {
    UnhandledException("UnhandledException"),
    LanguageError("LanguageError"),
    InternalError("InternalError"),
    TerminationError("TerminationError"),
    Unknown(""),
}

internal object ErrorKindSerializer : KSerializer<ErrorKind> by WireEnumSerializer(
    ErrorKind.entries.toTypedArray(),
    ErrorKind.Unknown,
    ErrorKind::wire,
)

/** Kind of a [CodeRef]. */
@Serializable(with = CodeKindSerializer::class)
enum class CodeKind(val wire: String) {
    Dart("Dart"),
    Native("Native"),
    Stub("Stub"),
    Tag("Tag"),
    Collected("Collected"),
    Unknown(""),
}

internal object CodeKindSerializer : KSerializer<CodeKind> by WireEnumSerializer(
    CodeKind.entries.toTypedArray(),
    CodeKind.Unknown,
    CodeKind::wire,
)

/** Kind of a [Frame]. */
@Serializable(with = FrameKindSerializer::class)
enum class FrameKind(val wire: String) {
    Regular("Regular"),
    AsyncCausal("AsyncCausal"),
    AsyncSuspensionMarker("AsyncSuspensionMarker"),
    AsyncActivation("AsyncActivation"),
    Unknown(""),
}

internal object FrameKindSerializer : KSerializer<FrameKind> by WireEnumSerializer(
    FrameKind.entries.toTypedArray(),
    FrameKind.Unknown,
    FrameKind::wire,
)
