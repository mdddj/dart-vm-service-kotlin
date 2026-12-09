package io.github.mdddj.dartvmservice

/**
 * Every public RPC of the VM Service Protocol.
 *
 * Using the enum with [VmService.callMethod] avoids typos in method names; the
 * typed wrappers on [VmService] use it internally.
 */
enum class RpcMethod(val wire: String) {
    AddBreakpoint("addBreakpoint"),
    AddBreakpointWithScriptUri("addBreakpointWithScriptUri"),
    AddBreakpointAtEntry("addBreakpointAtEntry"),
    ClearCpuSamples("clearCpuSamples"),
    ClearVmTimeline("clearVMTimeline"),
    CreateIdZone("createIdZone"),
    DeleteIdZone("deleteIdZone"),
    InvalidateIdZone("invalidateIdZone"),
    Invoke("invoke"),
    Evaluate("evaluate"),
    EvaluateInFrame("evaluateInFrame"),
    GetAllocationProfile("getAllocationProfile"),
    GetAllocationTraces("getAllocationTraces"),
    GetClassList("getClassList"),
    GetCpuSamples("getCpuSamples"),
    GetFlagList("getFlagList"),
    GetInboundReferences("getInboundReferences"),
    GetInstances("getInstances"),
    GetInstancesAsList("getInstancesAsList"),
    GetIsolate("getIsolate"),
    GetIsolateGroup("getIsolateGroup"),
    GetIsolatePauseEvent("getIsolatePauseEvent"),
    GetMemoryUsage("getMemoryUsage"),
    GetIsolateGroupMemoryUsage("getIsolateGroupMemoryUsage"),
    GetScripts("getScripts"),
    GetObject("getObject"),
    GetPerfettoCpuSamples("getPerfettoCpuSamples"),
    GetPerfettoVmTimeline("getPerfettoVMTimeline"),
    GetPorts("getPorts"),
    GetRetainingPath("getRetainingPath"),
    GetProcessMemoryUsage("getProcessMemoryUsage"),
    GetQueuedMicrotasks("getQueuedMicrotasks"),
    GetStack("getStack"),
    GetSupportedProtocols("getSupportedProtocols"),
    GetSourceReport("getSourceReport"),
    GetVersion("getVersion"),
    GetVm("getVM"),
    GetVmTimeline("getVMTimeline"),
    GetVmTimelineFlags("getVMTimelineFlags"),
    GetVmTimelineMicros("getVMTimelineMicros"),
    Pause("pause"),
    Kill("kill"),
    LookupResolvedPackageUris("lookupResolvedPackageUris"),
    LookupPackageUris("lookupPackageUris"),
    RegisterService("registerService"),
    ReloadSources("reloadSources"),
    RemoveBreakpoint("removeBreakpoint"),
    RequestHeapSnapshot("requestHeapSnapshot"),
    Resume("resume"),
    SetBreakpointState("setBreakpointState"),

    /** Deprecated by the spec in favour of [SetIsolatePauseMode]. */
    SetExceptionPauseMode("setExceptionPauseMode"),
    SetIsolatePauseMode("setIsolatePauseMode"),
    SetFlag("setFlag"),
    SetLibraryDebuggable("setLibraryDebuggable"),
    SetName("setName"),
    SetTraceClassAllocation("setTraceClassAllocation"),
    SetVmName("setVMName"),
    SetVmTimelineFlags("setVMTimelineFlags"),
    StreamCancel("streamCancel"),

    /** Deprecated by the spec; calling it has no effect. */
    StreamCpuSamplesWithUserTag("streamCpuSamplesWithUserTag"),
    StreamListen("streamListen"),
    ;

    override fun toString(): String = wire

    companion object {
        /** All methods, handy for tooling and tests. */
        val ALL: List<RpcMethod> get() = entries
    }
}
