package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.Breakpoint
import io.github.mdddj.dartvmservice.types.EvalResult
import io.github.mdddj.dartvmservice.types.Stack
import io.github.mdddj.dartvmservice.types.StepOption

// ---- breakpoints -----------------------------------------------------

/** Breakpoint on `line` (1-based) of a script identified by id (`addBreakpoint`). */
suspend fun VmService.addBreakpoint(
    isolateId: String,
    scriptId: String,
    line: Long,
    column: Long? = null,
): Breakpoint = request(
    RpcMethod.AddBreakpoint,
    isolateParams(isolateId)
        .with("scriptId", scriptId)
        .with("line", line)
        .opt("column", column),
    Breakpoint.serializer(),
)

/**
 * Like [addBreakpoint] but by script URI; works before the script is loaded
 * (`addBreakpointWithScriptUri`).
 */
suspend fun VmService.addBreakpointWithScriptUri(
    isolateId: String,
    scriptUri: String,
    line: Long,
    column: Long? = null,
): Breakpoint = request(
    RpcMethod.AddBreakpointWithScriptUri,
    isolateParams(isolateId)
        .with("scriptUri", scriptUri)
        .with("line", line)
        .opt("column", column),
    Breakpoint.serializer(),
)

/** Breakpoint at the entry of a function (`addBreakpointAtEntry`). */
suspend fun VmService.addBreakpointAtEntry(isolateId: String, functionId: String): Breakpoint =
    request(
        RpcMethod.AddBreakpointAtEntry,
        isolateParams(isolateId).with("functionId", functionId),
        Breakpoint.serializer(),
    )

suspend fun VmService.removeBreakpoint(isolateId: String, breakpointId: String) {
    requestUnit(
        RpcMethod.RemoveBreakpoint,
        isolateParams(isolateId).with("breakpointId", breakpointId),
    )
}

/** Enables or disables a breakpoint (`setBreakpointState`). */
suspend fun VmService.setBreakpointState(
    isolateId: String,
    breakpointId: String,
    enable: Boolean,
): Breakpoint = request(
    RpcMethod.SetBreakpointState,
    isolateParams(isolateId)
        .with("breakpointId", breakpointId)
        .with("enable", enable),
    Breakpoint.serializer(),
)

/** Marks a library (non-)debuggable (`setLibraryDebuggable`). */
suspend fun VmService.setLibraryDebuggable(
    isolateId: String,
    libraryId: String,
    isDebuggable: Boolean,
) {
    requestUnit(
        RpcMethod.SetLibraryDebuggable,
        isolateParams(isolateId)
            .with("libraryId", libraryId)
            .with("isDebuggable", isDebuggable),
    )
}

// ---- execution control ----------------------------------------------

/** Interrupts the isolate (`pause`). */
suspend fun VmService.pause(isolateId: String) {
    requestUnit(RpcMethod.Pause, isolateParams(isolateId))
}

/** Resumes a paused isolate (`resume`). */
suspend fun VmService.resume(isolateId: String) {
    requestUnit(RpcMethod.Resume, isolateParams(isolateId))
}

/** Resumes with a single step (`resume` with a [StepOption]). */
suspend fun VmService.step(isolateId: String, step: StepOption) {
    requestUnit(RpcMethod.Resume, isolateParams(isolateId).with("step", step.wire))
}

/**
 * Rewinds to a frame, `frameIndex` 1 is the caller of the top frame
 * (`resume` with [StepOption.Rewind]).
 */
suspend fun VmService.rewind(isolateId: String, frameIndex: Long) {
    requestUnit(
        RpcMethod.Resume,
        isolateParams(isolateId)
            .with("step", StepOption.Rewind.wire)
            .with("frameIndex", frameIndex),
    )
}

/** Current stack, optionally truncated to `limit` frames (`getStack`). */
suspend fun VmService.getStack(
    isolateId: String,
    limit: Long? = null,
    idZoneId: String? = null,
): Stack = request(
    RpcMethod.GetStack,
    isolateParams(isolateId)
        .opt("limit", limit)
        .opt("idZoneId", idZoneId),
    Stack.serializer(),
)

// ---- evaluation ------------------------------------------------------

/**
 * Evaluates `expression` in the context of a library, class or instance
 * (`evaluate`).
 *
 * ```
 * when (val result = vm.evaluate(iso, lib, "1 + 2")) {
 *     is EvalResult.Instance -> println(result.value.valueAsString)
 *     is EvalResult.Error -> println("runtime error: ${result.value.message}")
 * }
 * ```
 */
suspend fun VmService.evaluate(
    isolateId: String,
    targetId: String,
    expression: String,
    options: EvalOptions = EvalOptions(),
): EvalResult = request(
    RpcMethod.Evaluate,
    options.apply(
        isolateParams(isolateId)
            .with("targetId", targetId)
            .with("expression", expression),
    ),
    EvalResult.serializer(),
)

/**
 * Evaluates in a stack frame of a paused isolate; frame 0 is the top
 * (`evaluateInFrame`).
 */
suspend fun VmService.evaluateInFrame(
    isolateId: String,
    frameIndex: Long,
    expression: String,
    options: EvalOptions = EvalOptions(),
): EvalResult = request(
    RpcMethod.EvaluateInFrame,
    options.apply(
        isolateParams(isolateId)
            .with("frameIndex", frameIndex)
            .with("expression", expression),
    ),
    EvalResult.serializer(),
)

/**
 * Calls a method on a library, class or instance (`invoke`). Getters, setters and
 * constructors are not supported by the protocol.
 */
suspend fun VmService.invoke(
    isolateId: String,
    targetId: String,
    selector: String,
    argumentIds: List<String>,
    options: InvokeOptions = InvokeOptions(),
): EvalResult = request(
    RpcMethod.Invoke,
    options.apply(
        isolateParams(isolateId)
            .with("targetId", targetId)
            .with("selector", selector)
            .with("argumentIds", argumentIds),
    ),
    EvalResult.serializer(),
)
