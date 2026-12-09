package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.SourceReportKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Option structs for RPCs with several optional parameters.
 *
 * All of them have every field optional, so `EvalOptions()` works; the fluent
 * `foo(value)` helpers mirror the reference crate's builder style, and
 * `copy(...)` is always available too.
 */

/** Options for [VmService.invoke]. */
data class InvokeOptions(
    /** Ignore breakpoints hit while invoking. */
    val disableBreakpoints: Boolean? = null,
    /** ID zone in which temporary ids of the response are allocated. */
    val idZoneId: String? = null,
) {
    fun disableBreakpoints(value: Boolean): InvokeOptions = copy(disableBreakpoints = value)
    fun idZoneId(value: String): InvokeOptions = copy(idZoneId = value)

    internal fun apply(params: Params): Params = params
        .opt("disableBreakpoints", disableBreakpoints)
        .opt("idZoneId", idZoneId)
}

/** Options for `evaluate` / `evaluateInFrame`. */
data class EvalOptions(
    /** Extra bindings, identifier -> object id. */
    val scope: Map<String, String>? = null,
    val disableBreakpoints: Boolean? = null,
    val idZoneId: String? = null,
) {
    fun scope(value: Map<String, String>): EvalOptions = copy(scope = value)
    fun disableBreakpoints(value: Boolean): EvalOptions = copy(disableBreakpoints = value)
    fun idZoneId(value: String): EvalOptions = copy(idZoneId = value)

    /** Adds one `identifier -> object id` binding to the scope. */
    fun bind(name: String, objectId: String): EvalOptions =
        copy(scope = (scope ?: emptyMap()) + (name to objectId))

    internal fun apply(params: Params): Params = params
        .optJson("scope", scope?.let { s -> JsonObject(s.mapValues { JsonPrimitive(it.value) }) })
        .opt("disableBreakpoints", disableBreakpoints)
        .opt("idZoneId", idZoneId)
}

/** Options for `getAllocationProfile`. */
data class AllocationProfileOptions(
    /** Reset the allocation accumulators first. */
    val reset: Boolean? = null,
    /** Attempt a GC first (not guaranteed to run). */
    val gc: Boolean? = null,
) {
    fun reset(value: Boolean): AllocationProfileOptions = copy(reset = value)
    fun gc(value: Boolean): AllocationProfileOptions = copy(gc = value)

    internal fun apply(params: Params): Params = params
        .opt("reset", reset)
        .opt("gc", gc)
}

/** Options for `getInstances` / `getInstancesAsList`. */
data class InstancesOptions(
    val includeSubclasses: Boolean? = null,
    val includeImplementers: Boolean? = null,
    val idZoneId: String? = null,
) {
    fun includeSubclasses(value: Boolean): InstancesOptions = copy(includeSubclasses = value)
    fun includeImplementers(value: Boolean): InstancesOptions = copy(includeImplementers = value)
    fun idZoneId(value: String): InstancesOptions = copy(idZoneId = value)

    internal fun apply(params: Params): Params = params
        .opt("includeSubclasses", includeSubclasses)
        .opt("includeImplementers", includeImplementers)
        .opt("idZoneId", idZoneId)
}

/** Options for `getObject` (paging of lists/maps/strings). */
data class GetObjectOptions(
    val offset: Long? = null,
    val count: Long? = null,
    val idZoneId: String? = null,
) {
    fun offset(value: Long): GetObjectOptions = copy(offset = value)
    fun count(value: Long): GetObjectOptions = copy(count = value)
    fun idZoneId(value: String): GetObjectOptions = copy(idZoneId = value)

    internal fun apply(params: Params): Params = params
        .opt("offset", offset)
        .opt("count", count)
        .opt("idZoneId", idZoneId)
}

/** Options for `getSourceReport` (besides the report kinds). */
data class SourceReportOptions(
    val scriptId: String? = null,
    val tokenPos: Long? = null,
    val endTokenPos: Long? = null,
    val forceCompile: Boolean? = null,
    val reportLines: Boolean? = null,
    val libraryFilters: List<String>? = null,
    val librariesAlreadyCompiled: List<String>? = null,
) {
    fun scriptId(value: String): SourceReportOptions = copy(scriptId = value)
    fun tokenPos(value: Long): SourceReportOptions = copy(tokenPos = value)
    fun endTokenPos(value: Long): SourceReportOptions = copy(endTokenPos = value)
    fun forceCompile(value: Boolean): SourceReportOptions = copy(forceCompile = value)
    fun reportLines(value: Boolean): SourceReportOptions = copy(reportLines = value)
    fun libraryFilters(value: List<String>): SourceReportOptions = copy(libraryFilters = value)
    fun librariesAlreadyCompiled(value: List<String>): SourceReportOptions =
        copy(librariesAlreadyCompiled = value)

    internal fun apply(params: Params): Params = params
        .opt("scriptId", scriptId)
        .opt("tokenPos", tokenPos)
        .opt("endTokenPos", endTokenPos)
        .opt("forceCompile", forceCompile)
        .opt("reportLines", reportLines)
        .opt("libraryFilters", libraryFilters)
        .opt("librariesAlreadyCompiled", librariesAlreadyCompiled)
}

/** Options for `reloadSources` (hot reload). */
data class ReloadOptions(
    /** Reload even unchanged sources. */
    val force: Boolean? = null,
    /** Pause the isolate after the reload. */
    val pause: Boolean? = null,
    val rootLibUri: String? = null,
    val packagesUri: String? = null,
) {
    fun force(value: Boolean): ReloadOptions = copy(force = value)
    fun pause(value: Boolean): ReloadOptions = copy(pause = value)
    fun rootLibUri(value: String): ReloadOptions = copy(rootLibUri = value)
    fun packagesUri(value: String): ReloadOptions = copy(packagesUri = value)

    internal fun apply(params: Params): Params = params
        .opt("force", force)
        .opt("pause", pause)
        .opt("rootLibUri", rootLibUri)
        .opt("packagesUri", packagesUri)
}

/** Builds the `reports` argument of `getSourceReport` from typed kinds. */
internal fun List<SourceReportKind>.wires(): List<String> = map { it.wire }
