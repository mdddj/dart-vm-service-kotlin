package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.AllocationProfile
import io.github.mdddj.dartvmservice.types.CpuSamples
import io.github.mdddj.dartvmservice.types.PerfettoCpuSamples
import io.github.mdddj.dartvmservice.types.TimeRange

/**
 * CPU samples inside a time window (`getCpuSamples`). Errors if the profiler is
 * disabled (see [io.github.mdddj.dartvmservice.types.VmFlag.Profiler]).
 */
suspend fun VmService.getCpuSamples(isolateId: String, range: TimeRange): CpuSamples =
    request(
        RpcMethod.GetCpuSamples,
        timeRange(isolateParams(isolateId), range),
        CpuSamples.serializer(),
    )

/** CPU samples in Perfetto format (`getPerfettoCpuSamples`). */
suspend fun VmService.getPerfettoCpuSamples(
    isolateId: String,
    range: TimeRange? = null,
): PerfettoCpuSamples = request(
    RpcMethod.GetPerfettoCpuSamples,
    timeRange(isolateParams(isolateId), range),
    PerfettoCpuSamples.serializer(),
)

/** Discards all collected samples (`clearCpuSamples`). */
suspend fun VmService.clearCpuSamples(isolateId: String) {
    requestUnit(RpcMethod.ClearCpuSamples, isolateParams(isolateId))
}

/**
 * Deprecated by the protocol (`streamCpuSamplesWithUserTag`).
 *
 * The VM ignores `userTags` and answers `Success`; it only returns an RPC error
 * when the argument is not a `string[]`. Kept so the library covers every public
 * RPC of the spec.
 */
@Deprecated(
    "deprecated by the VM Service Protocol: calling it has no effect; " +
        "filter CPU samples from getCpuSamples yourself instead",
)
suspend fun VmService.streamCpuSamplesWithUserTag(userTags: List<String>) {
    requestUnit(RpcMethod.StreamCpuSamplesWithUserTag, Params().with("userTags", userTags))
}

/** Per-class allocation statistics (`getAllocationProfile`). */
suspend fun VmService.getAllocationProfile(
    isolateId: String,
    options: AllocationProfileOptions = AllocationProfileOptions(),
): AllocationProfile = request(
    RpcMethod.GetAllocationProfile,
    options.apply(isolateParams(isolateId)),
    AllocationProfile.serializer(),
)

/**
 * Allocation stack traces for classes enabled with [setTraceClassAllocation]
 * (`getAllocationTraces`).
 */
suspend fun VmService.getAllocationTraces(
    isolateId: String,
    range: TimeRange? = null,
    classId: String? = null,
): CpuSamples = request(
    RpcMethod.GetAllocationTraces,
    timeRange(isolateParams(isolateId), range).opt("classId", classId),
    CpuSamples.serializer(),
)

/** Starts/stops recording allocation traces for a class (`setTraceClassAllocation`). */
suspend fun VmService.setTraceClassAllocation(isolateId: String, classId: String, enable: Boolean) {
    requestUnit(
        RpcMethod.SetTraceClassAllocation,
        isolateParams(isolateId).with("classId", classId).with("enable", enable),
    )
}
