package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.Serializable

/** A resolved source position (`SourceLocation`). */
@Serializable
data class SourceLocation(
    val script: ScriptRef,
    val tokenPos: Long,
    val endTokenPos: Long? = null,
    val line: Long? = null,
    val column: Long? = null,
)

/** A position that could not be resolved yet (deferred libraries etc.). */
@Serializable
data class UnresolvedSourceLocation(
    val script: ScriptRef? = null,
    val scriptUri: String? = null,
    val tokenPos: Long? = null,
    val line: Long? = null,
    val column: Long? = null,
)

/** Either flavour of breakpoint location. */
@Serializable(with = BreakpointLocationSerializer::class)
sealed interface BreakpointLocation {
    data class Resolved(val location: SourceLocation) : BreakpointLocation
    data class Unresolved(val location: UnresolvedSourceLocation) : BreakpointLocation
}

@Serializable
data class Breakpoint(
    val id: String,
    val breakpointNumber: Long,
    val enabled: Boolean = false,
    val resolved: Boolean = false,
    val isSyntheticAsyncContinuation: Boolean? = null,
    val location: BreakpointLocation,
)

/** A local variable visible in a frame. */
@Serializable
data class BoundVariable(
    val name: String,
    val value: ValueRef,
    val staticType: InstanceRef? = null,
    val declarationTokenPos: Long? = null,
    val scopeStartTokenPos: Long? = null,
    val scopeEndTokenPos: Long? = null,
)

@Serializable
data class Frame(
    val index: Long,
    val function: FuncRef? = null,
    val code: CodeRef? = null,
    val location: SourceLocation? = null,
    val vars: List<BoundVariable>? = null,
    val kind: FrameKind? = null,
)

/** A queued isolate message. */
@Serializable
data class Message(
    val index: Long,
    val name: String,
    val messageObjectId: String,
    val size: Long,
    val handler: FuncRef? = null,
    val location: SourceLocation? = null,
)

@Serializable
data class Stack(
    val frames: List<Frame>,
    val asyncCausalFrames: List<Frame>? = null,
    val awaiterFrames: List<Frame>? = null,
    val messages: List<Message> = emptyList(),
    val truncated: Boolean = false,
)

// ---- Source report ---------------------------------------------------------

@Serializable
data class SourceReportCoverage(
    val hits: List<Long> = emptyList(),
    val misses: List<Long> = emptyList(),
)

@Serializable
data class SourceReportRange(
    val scriptIndex: Long,
    val startPos: Long,
    val endPos: Long,
    val compiled: Boolean = false,
    val error: ErrorRef? = null,
    val coverage: SourceReportCoverage? = null,
    val possibleBreakpoints: List<Long>? = null,
    val branchCoverage: SourceReportCoverage? = null,
)

@Serializable
data class SourceReport(
    val ranges: List<SourceReportRange>,
    val scripts: List<ScriptRef>,
)
