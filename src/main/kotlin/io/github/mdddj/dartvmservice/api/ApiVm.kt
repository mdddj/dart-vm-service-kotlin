package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.FlagList
import io.github.mdddj.dartvmservice.types.IsolateRef
import io.github.mdddj.dartvmservice.types.PerfettoTimeline
import io.github.mdddj.dartvmservice.types.ProcessMemoryUsage
import io.github.mdddj.dartvmservice.types.ProtocolList
import io.github.mdddj.dartvmservice.types.Timeline
import io.github.mdddj.dartvmservice.types.TimelineFlags
import io.github.mdddj.dartvmservice.types.TimelineStream
import io.github.mdddj.dartvmservice.types.Timestamp
import io.github.mdddj.dartvmservice.types.TimeRange
import io.github.mdddj.dartvmservice.types.Version
import io.github.mdddj.dartvmservice.types.Vm
import io.github.mdddj.dartvmservice.types.VmFlag

/** Protocol version of the VM (`getVersion`). */
suspend fun VmService.getVersion(): Version =
    request(RpcMethod.GetVersion, Params(), Version.serializer())

/** Protocols supported, including middleware such as DDS (`getSupportedProtocols`). */
suspend fun VmService.getSupportedProtocols(): ProtocolList =
    request(RpcMethod.GetSupportedProtocols, Params(), ProtocolList.serializer())

/** VM description with its isolates (`getVM`). */
suspend fun VmService.getVm(): Vm =
    request(RpcMethod.GetVm, Params(), Vm.serializer())

/** Renames the VM (`setVMName`). */
suspend fun VmService.setVmName(name: String) {
    requestUnit(RpcMethod.SetVmName, Params().with("name", name))
}

/** All VM command line flags and their values (`getFlagList`). */
suspend fun VmService.getFlagList(): FlagList =
    request(RpcMethod.GetFlagList, Params(), FlagList.serializer())

/**
 * Changes a VM flag at runtime (`setFlag`). Only the flags in [VmFlag] are
 * settable according to the spec.
 *
 * ```
 * vm.setFlag(VmFlag.Profiler, true)
 * vm.setFlag(VmFlag.ProfilePeriod, 250)
 * ```
 */
suspend fun VmService.setFlag(flag: VmFlag, value: Any) {
    requestUnit(RpcMethod.SetFlag, Params().with("name", flag.wire).with("value", value.toString()))
}

/** Memory of the whole process (`getProcessMemoryUsage`). */
suspend fun VmService.getProcessMemoryUsage(): ProcessMemoryUsage =
    request(RpcMethod.GetProcessMemoryUsage, Params(), ProcessMemoryUsage.serializer())

/**
 * Advertises a service other clients can call (`registerService`).
 *
 * Note: this library does not host service handlers; incoming calls to your
 * service are answered with "method not found".
 */
suspend fun VmService.registerService(service: String, alias: String) {
    requestUnit(RpcMethod.RegisterService, Params().with("service", service).with("alias", alias))
}

// ---- timeline --------------------------------------------------------

/** Current value of the VM's monotonic microsecond clock (`getVMTimelineMicros`). */
suspend fun VmService.getVmTimelineMicros(): Timestamp =
    request(RpcMethod.GetVmTimelineMicros, Params(), Timestamp.serializer())

/** Chrome-format timeline events, optionally within a time window (`getVMTimeline`). */
suspend fun VmService.getVmTimeline(range: TimeRange? = null): Timeline =
    request(RpcMethod.GetVmTimeline, timeRange(Params(), range), Timeline.serializer())

/** Perfetto-format timeline (`getPerfettoVMTimeline`). */
suspend fun VmService.getPerfettoVmTimeline(range: TimeRange? = null): PerfettoTimeline =
    request(RpcMethod.GetPerfettoVmTimeline, timeRange(Params(), range), PerfettoTimeline.serializer())

/** Which timeline streams exist / are recorded (`getVMTimelineFlags`). */
suspend fun VmService.getVmTimelineFlags(): TimelineFlags =
    request(RpcMethod.GetVmTimelineFlags, Params(), TimelineFlags.serializer())

/**
 * Selects the timeline streams to record; all others are disabled
 * (`setVMTimelineFlags`).
 */
suspend fun VmService.setVmTimelineFlags(recordedStreams: List<TimelineStream>) {
    requestUnit(
        RpcMethod.SetVmTimelineFlags,
        Params().with("recordedStreams", recordedStreams.map { it.wire }),
    )
}

/** Drops all recorded timeline events (`clearVMTimeline`). */
suspend fun VmService.clearVmTimeline() {
    requestUnit(RpcMethod.ClearVmTimeline, Params())
}

// ---- convenience -----------------------------------------------------

/**
 * The isolate you most likely want: the non-system isolate named `main`, else the
 * first non-system isolate.
 */
suspend fun VmService.mainIsolate(): IsolateRef {
    val vm = getVm()
    return vm.isolates.firstOrNull { !it.isSystemIsolate && it.name == "main" }
        ?: vm.isolates.firstOrNull { !it.isSystemIsolate }
        ?: vm.isolates.firstOrNull()
        ?: throw VmServiceException.NotFound("the VM has no isolates")
}

internal fun timeRange(params: Params, range: TimeRange?): Params = when (range) {
    null -> params
    else -> params
        .with("timeOriginMicros", range.originMicros)
        .with("timeExtentMicros", range.extentMicros)
}
