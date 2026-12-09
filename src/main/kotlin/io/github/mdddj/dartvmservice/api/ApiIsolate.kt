package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.ExceptionPauseMode
import io.github.mdddj.dartvmservice.types.IdAssignmentPolicy
import io.github.mdddj.dartvmservice.types.IdZone
import io.github.mdddj.dartvmservice.types.IdZoneBackingBufferKind
import io.github.mdddj.dartvmservice.types.Isolate
import io.github.mdddj.dartvmservice.types.IsolateGroup
import io.github.mdddj.dartvmservice.types.Event
import io.github.mdddj.dartvmservice.types.MemoryUsage
import io.github.mdddj.dartvmservice.types.PortList
import io.github.mdddj.dartvmservice.types.QueuedMicrotasks
import io.github.mdddj.dartvmservice.types.ReloadReport

internal fun isolateParams(id: String): Params = Params().with("isolateId", id)

/** Details of an isolate (`getIsolate`). */
suspend fun VmService.getIsolate(isolateId: String): Isolate =
    request(RpcMethod.GetIsolate, isolateParams(isolateId), Isolate.serializer())

/** Details of an isolate group (`getIsolateGroup`). */
suspend fun VmService.getIsolateGroup(isolateGroupId: String): IsolateGroup =
    request(
        RpcMethod.GetIsolateGroup,
        Params().with("isolateGroupId", isolateGroupId),
        IsolateGroup.serializer(),
    )

/** The event that paused the isolate, or a `None` event (`getIsolatePauseEvent`). */
suspend fun VmService.getIsolatePauseEvent(isolateId: String): Event =
    request(RpcMethod.GetIsolatePauseEvent, isolateParams(isolateId), Event.serializer())

/** Heap usage of one isolate (`getMemoryUsage`). */
suspend fun VmService.getMemoryUsage(isolateId: String): MemoryUsage =
    request(RpcMethod.GetMemoryUsage, isolateParams(isolateId), MemoryUsage.serializer())

/** Heap usage of an isolate group (`getIsolateGroupMemoryUsage`). */
suspend fun VmService.getIsolateGroupMemoryUsage(isolateGroupId: String): MemoryUsage =
    request(
        RpcMethod.GetIsolateGroupMemoryUsage,
        Params().with("isolateGroupId", isolateGroupId),
        MemoryUsage.serializer(),
    )

/** Open ports of the isolate (`getPorts`). */
suspend fun VmService.getPorts(isolateId: String): PortList =
    request(RpcMethod.GetPorts, isolateParams(isolateId), PortList.serializer())

/**
 * Microtasks queued in the isolate (`getQueuedMicrotasks`).
 *
 * Needs the VM flag `--profile-microtasks`; without it the VM answers
 * [RpcErrorCode.FeatureDisabled] (100), which `flutter run` and a plain
 * `dart run` do not set.
 */
suspend fun VmService.getQueuedMicrotasks(isolateId: String): QueuedMicrotasks =
    request(RpcMethod.GetQueuedMicrotasks, isolateParams(isolateId), QueuedMicrotasks.serializer())

/** Renames the isolate (`setName`). */
suspend fun VmService.setName(isolateId: String, name: String) {
    requestUnit(RpcMethod.SetName, isolateParams(isolateId).with("name", name))
}

/** Terminates the isolate (`kill`). */
suspend fun VmService.kill(isolateId: String) {
    requestUnit(RpcMethod.Kill, isolateParams(isolateId))
}

/** Hot reload (`reloadSources`). */
suspend fun VmService.reloadSources(isolateId: String, options: ReloadOptions = ReloadOptions()): ReloadReport =
    request(
        RpcMethod.ReloadSources,
        options.apply(isolateParams(isolateId)),
        ReloadReport.serializer(),
    )

/**
 * Asks the isolate to produce a heap snapshot, delivered on the `HeapSnapshot`
 * stream as binary events (`requestHeapSnapshot`).
 */
suspend fun VmService.requestHeapSnapshot(isolateId: String) {
    requestUnit(RpcMethod.RequestHeapSnapshot, isolateParams(isolateId))
}

/** Controls pausing on exceptions and at exit (`setIsolatePauseMode`). */
suspend fun VmService.setIsolatePauseMode(
    isolateId: String,
    exceptionPauseMode: ExceptionPauseMode? = null,
    shouldPauseOnExit: Boolean? = null,
) {
    requestUnit(
        RpcMethod.SetIsolatePauseMode,
        isolateParams(isolateId)
            .opt("exceptionPauseMode", exceptionPauseMode?.wire)
            .opt("shouldPauseOnExit", shouldPauseOnExit),
    )
}

/** Deprecated by the spec; use [setIsolatePauseMode]. */
@Deprecated("use setIsolatePauseMode")
suspend fun VmService.setExceptionPauseMode(isolateId: String, mode: ExceptionPauseMode) {
    requestUnit(RpcMethod.SetExceptionPauseMode, isolateParams(isolateId).with("mode", mode.wire))
}

// ---- ID zones --------------------------------------------------------

/** Creates a zone for temporary object ids (`createIdZone`). */
suspend fun VmService.createIdZone(
    isolateId: String,
    backingBufferKind: IdZoneBackingBufferKind,
    idAssignmentPolicy: IdAssignmentPolicy,
    capacity: Long? = null,
): IdZone = request(
    RpcMethod.CreateIdZone,
    isolateParams(isolateId)
        .with("backingBufferKind", backingBufferKind.wire)
        .with("idAssignmentPolicy", idAssignmentPolicy.wire)
        .opt("capacity", capacity),
    IdZone.serializer(),
)

/** Expires every id allocated in the zone but keeps the zone (`invalidateIdZone`). */
suspend fun VmService.invalidateIdZone(isolateId: String, idZoneId: String) {
    requestUnit(RpcMethod.InvalidateIdZone, isolateParams(isolateId).with("idZoneId", idZoneId))
}

/** Frees the zone for good (`deleteIdZone`). */
suspend fun VmService.deleteIdZone(isolateId: String, idZoneId: String) {
    requestUnit(RpcMethod.DeleteIdZone, isolateParams(isolateId).with("idZoneId", idZoneId))
}
