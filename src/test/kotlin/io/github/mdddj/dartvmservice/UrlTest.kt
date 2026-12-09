package io.github.mdddj.dartvmservice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UrlTest {

    @Test
    fun normalisesTheAddressesAProcessPrints() {
        assertEquals(
            "ws://127.0.0.1:8181/abc=/ws",
            toWebSocketUrl("http://127.0.0.1:8181/abc=/").toString(),
        )
        assertEquals(
            "wss://host:1/abc=/ws",
            toWebSocketUrl("https://host:1/abc=/").toString(),
        )
        assertEquals(
            "ws://127.0.0.1:8181/abc=/ws",
            toWebSocketUrl("ws://127.0.0.1:8181/abc=/ws").toString(),
        )
        assertEquals(
            "ws://127.0.0.1:8181/abc=/ws",
            toWebSocketUrl("ws://127.0.0.1:8181/abc=/").toString(),
        )
        assertEquals(
            "ws://127.0.0.1:8181/ws",
            toWebSocketUrl("http://127.0.0.1:8181").toString(),
        )
    }

    @Test
    fun rejectsUnsupportedSchemes() {
        assertFailsWith<VmServiceException.InvalidUrl> { toWebSocketUrl("ftp://host/x=/ws") }
    }
}
