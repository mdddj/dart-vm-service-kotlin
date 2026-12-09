package io.github.mdddj.dartvmservice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ErrorsTest {

    @Test
    fun mapsStandardJsonRpcCodes() {
        assertEquals(RpcErrorCode.ParseError, RpcErrorCode.from(-32700L))
        assertEquals(RpcErrorCode.InvalidRequest, RpcErrorCode.from(-32600L))
        assertEquals(RpcErrorCode.MethodNotFound, RpcErrorCode.from(-32601L))
        assertEquals(RpcErrorCode.InvalidParams, RpcErrorCode.from(-32602L))
        assertEquals(RpcErrorCode.InternalError, RpcErrorCode.from(-32603L))
    }

    @Test
    fun mapsVmSpecificCodes() {
        assertEquals(RpcErrorCode.StreamAlreadySubscribed, RpcErrorCode.from(103L))
        assertEquals(RpcErrorCode.IsolateIsReloading, RpcErrorCode.from(108L))
        assertEquals(RpcErrorCode.Other(999L), RpcErrorCode.from(999L))
    }

    @Test
    fun readsDetailsFromData() {
        val error = RpcError(113L, "compile error", buildJsonObject { put("details", "oops") })
        assertEquals("oops", error.details)
        assertEquals(RpcErrorCode.ExpressionCompilationError, error.typedCode)
    }

    @Test
    fun exposesTheCodeThroughTheException() {
        val e = VmServiceException.Rpc(RpcError(103L, "already subscribed"))
        assertEquals(RpcErrorCode.StreamAlreadySubscribed, e.rpcCode)
    }
}
