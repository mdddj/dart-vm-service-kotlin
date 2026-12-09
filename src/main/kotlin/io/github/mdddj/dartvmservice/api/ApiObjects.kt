package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.ClassList
import io.github.mdddj.dartvmservice.types.InboundReferences
import io.github.mdddj.dartvmservice.types.Instance
import io.github.mdddj.dartvmservice.types.InstanceRef
import io.github.mdddj.dartvmservice.types.InstanceSet
import io.github.mdddj.dartvmservice.types.Obj
import io.github.mdddj.dartvmservice.types.RetainingPath
import io.github.mdddj.dartvmservice.types.Script
import io.github.mdddj.dartvmservice.types.ScriptList
import io.github.mdddj.dartvmservice.types.SourceReport
import io.github.mdddj.dartvmservice.types.SourceReportKind
import io.github.mdddj.dartvmservice.types.UriList

/** Fetches any object by id (`getObject`). */
suspend fun VmService.getObject(
    isolateId: String,
    objectId: String,
    options: GetObjectOptions = GetObjectOptions(),
): Obj = request(
    RpcMethod.GetObject,
    options.apply(isolateParams(isolateId).with("objectId", objectId)),
    Obj.serializer(),
)

/** Library by id, a typed shortcut over [getObject]. */
suspend fun VmService.getLibrary(isolateId: String, libraryId: String): io.github.mdddj.dartvmservice.types.Library =
    when (val obj = getObject(isolateId, libraryId)) {
        is Obj.Library -> obj.value
        else -> throw unexpected("Library", obj)
    }

/** Class by id. */
suspend fun VmService.getClass(isolateId: String, classId: String): io.github.mdddj.dartvmservice.types.Class =
    when (val obj = getObject(isolateId, classId)) {
        is Obj.Class -> obj.value
        else -> throw unexpected("Class", obj)
    }

/** Script (including its source) by id. */
suspend fun VmService.getScript(isolateId: String, scriptId: String): Script =
    when (val obj = getObject(isolateId, scriptId)) {
        is Obj.Script -> obj.value
        else -> throw unexpected("Script", obj)
    }

/** Instance by id. */
suspend fun VmService.getInstance(
    isolateId: String,
    instanceId: String,
    options: GetObjectOptions = GetObjectOptions(),
): Instance = when (val obj = getObject(isolateId, instanceId, options)) {
    is Obj.Instance -> obj.value
    else -> throw unexpected("Instance", obj)
}

/** All classes of the isolate (`getClassList`). */
suspend fun VmService.getClassList(isolateId: String): ClassList =
    request(RpcMethod.GetClassList, isolateParams(isolateId), ClassList.serializer())

/** All scripts of the isolate (`getScripts`). */
suspend fun VmService.getScripts(isolateId: String): ScriptList =
    request(RpcMethod.GetScripts, isolateParams(isolateId), ScriptList.serializer())

/** Live instances of a class (`getInstances`). */
suspend fun VmService.getInstances(
    isolateId: String,
    classId: String,
    limit: Long,
    options: InstancesOptions = InstancesOptions(),
): InstanceSet = request(
    RpcMethod.GetInstances,
    options.apply(isolateParams(isolateId).with("objectId", classId).with("limit", limit)),
    InstanceSet.serializer(),
)

/** Live instances of a class packed into one Dart `List` (`getInstancesAsList`). */
suspend fun VmService.getInstancesAsList(
    isolateId: String,
    classId: String,
    options: InstancesOptions = InstancesOptions(),
): InstanceRef = request(
    RpcMethod.GetInstancesAsList,
    options.apply(isolateParams(isolateId).with("objectId", classId)),
    InstanceRef.serializer(),
)

/** Who points at the object (`getInboundReferences`). */
suspend fun VmService.getInboundReferences(
    isolateId: String,
    targetId: String,
    limit: Long,
    idZoneId: String? = null,
): InboundReferences = request(
    RpcMethod.GetInboundReferences,
    isolateParams(isolateId)
        .with("targetId", targetId)
        .with("limit", limit)
        .opt("idZoneId", idZoneId),
    InboundReferences.serializer(),
)

/** Why the object is alive (`getRetainingPath`). */
suspend fun VmService.getRetainingPath(
    isolateId: String,
    targetId: String,
    limit: Long,
    idZoneId: String? = null,
): RetainingPath = request(
    RpcMethod.GetRetainingPath,
    isolateParams(isolateId)
        .with("targetId", targetId)
        .with("limit", limit)
        .opt("idZoneId", idZoneId),
    RetainingPath.serializer(),
)

/** Coverage / possible-breakpoint report (`getSourceReport`). */
suspend fun VmService.getSourceReport(
    isolateId: String,
    reports: List<SourceReportKind>,
    options: SourceReportOptions = SourceReportOptions(),
): SourceReport = request(
    RpcMethod.GetSourceReport,
    options.apply(isolateParams(isolateId).with("reports", reports.wires())),
    SourceReport.serializer(),
)

/**
 * Maps `package:` URIs (or file URIs) to resolved ones
 * (`lookupResolvedPackageUris`); [local] asks for local file paths.
 */
suspend fun VmService.lookupResolvedPackageUris(
    isolateId: String,
    uris: List<String>,
    local: Boolean? = null,
): UriList = request(
    RpcMethod.LookupResolvedPackageUris,
    isolateParams(isolateId).with("uris", uris).opt("local", local),
    UriList.serializer(),
)

/** The inverse mapping, resolved -> `package:` (`lookupPackageUris`). */
suspend fun VmService.lookupPackageUris(isolateId: String, uris: List<String>): UriList =
    request(
        RpcMethod.LookupPackageUris,
        isolateParams(isolateId).with("uris", uris),
        UriList.serializer(),
    )

private fun unexpected(wanted: String, got: Obj): VmServiceException =
    VmServiceException.Protocol("expected a $wanted object, got $got")
