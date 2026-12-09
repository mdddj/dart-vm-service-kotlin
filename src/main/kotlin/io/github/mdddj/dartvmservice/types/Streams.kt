package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.Serializable

/** Well-known stream ids accepted by `streamListen` / `streamCancel`. */
sealed interface StreamId {
    val wire: String

    /** `VMUpdate`, `VMFlagUpdate`. */
    data object Vm : StreamId { override val wire = "VM" }

    /** `IsolateStart`, `IsolateRunnable`, `IsolateExit`, `IsolateUpdate`, `IsolateReload`, `ServiceExtensionAdded`. */
    data object Isolate : StreamId { override val wire = "Isolate" }

    /** Pause*, Resume, Breakpoint*, Inspect, None. */
    data object Debug : StreamId { override val wire = "Debug" }

    /** `CpuSamples`, `UserTagChanged`. */
    data object Profiler : StreamId { override val wire = "Profiler" }

    /** `GC`. */
    data object Gc : StreamId { override val wire = "GC" }

    /** `Extension` (events posted with `developer.postEvent`). */
    data object Extension : StreamId { override val wire = "Extension" }

    /** `TimelineEvents`, `TimelineStreamSubscriptionsUpdate`. */
    data object Timeline : StreamId { override val wire = "Timeline" }

    /** `Logging`. */
    data object Logging : StreamId { override val wire = "Logging" }

    /** `ServiceRegistered`, `ServiceUnregistered`. */
    data object Service : StreamId { override val wire = "Service" }

    /** `HeapSnapshot`. */
    data object HeapSnapshot : StreamId { override val wire = "HeapSnapshot" }

    /** `TimerSignificantlyOverdue`. */
    data object Timer : StreamId { override val wire = "Timer" }

    /** `WriteEvent` for stdout (only some embedders). */
    data object Stdout : StreamId { override val wire = "Stdout" }

    /** `WriteEvent` for stderr (only some embedders). */
    data object Stderr : StreamId { override val wire = "Stderr" }

    /** A stream this library does not know. */
    data class Other(override val wire: String) : StreamId

    companion object {
        fun from(name: String): StreamId = when (name) {
            "VM" -> Vm
            "Isolate" -> Isolate
            "Debug" -> Debug
            "Profiler" -> Profiler
            "GC" -> Gc
            "Extension" -> Extension
            "Timeline" -> Timeline
            "Logging" -> Logging
            "Service" -> Service
            "HeapSnapshot" -> HeapSnapshot
            "Timer" -> Timer
            "Stdout" -> Stdout
            "Stderr" -> Stderr
            else -> Other(name)
        }
    }
}

/** One `streamNotify` delivery. */
data class StreamEvent(
    val streamId: StreamId,
    val event: Event,
    /** Bulk payload of a *binary event* (e.g. heap snapshot chunks); `null` for ordinary text events. */
    val binaryData: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StreamEvent) return false
        return streamId == other.streamId && event == other.event &&
            (binaryData?.contentEquals(other.binaryData) ?: (other.binaryData == null))
    }

    override fun hashCode(): Int {
        var result = streamId.hashCode()
        result = 31 * result + event.hashCode()
        result = 31 * result + (binaryData?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * A service another client registered with `registerService` (for example the
 * Flutter tool's `reloadSources` / `hotRestart`). Announced by `ServiceRegistered`
 * events on the `Service` stream.
 */
@Serializable
data class RegisteredService(
    /** Service name, e.g. `hotRestart`. */
    val service: String,
    /** Method to call, e.g. `s0.hotRestart` (the VM/DDS namespaces it). */
    val method: String,
    /** Human readable owner, e.g. `Flutter Tools`. */
    val alias: String = "",
) {
    internal companion object {
        fun fromEvent(event: Event): RegisteredService? {
            val service = event.service ?: return null
            val method = event.method ?: return null
            return RegisteredService(service, method, event.alias ?: "")
        }
    }
}
