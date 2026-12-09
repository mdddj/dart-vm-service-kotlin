package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.StreamId

/**
 * Starts delivery of a stream's events to this connection (`streamListen`).
 * Fails with code 103 if already subscribed; prefer [VmService.subscribe] which
 * tolerates that.
 */
suspend fun VmService.streamListen(stream: StreamId) {
    val isService = stream == StreamId.Service
    requestUnit(RpcMethod.StreamListen, Params().with("streamId", stream.wire))
    if (isService) setServiceStreamListening()
}

/** Stops delivery of a stream (`streamCancel`). */
suspend fun VmService.streamCancel(stream: StreamId) {
    requestUnit(RpcMethod.StreamCancel, Params().with("streamId", stream.wire))
}
