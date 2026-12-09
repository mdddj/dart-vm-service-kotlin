package io.github.mdddj.dartvmservice

import java.net.URI
import java.net.URISyntaxException

/**
 * Normalises any of the usual VM service addresses to a `ws://…/ws` URI.
 *
 * * `http://127.0.0.1:8181/abc=/`  → `ws://127.0.0.1:8181/abc=/ws`
 * * `https://host:1/abc=/`         → `wss://host:1/abc=/ws`
 * * `ws://127.0.0.1:8181/abc=/ws`  → unchanged
 * * `ws://127.0.0.1:8181/abc=/`    → `ws://127.0.0.1:8181/abc=/ws`
 */
fun toWebSocketUrl(input: String): URI {
    fun bad(why: String): Nothing = throw VmServiceException.InvalidUrl(input, why)

    val uri = try {
        URI(input)
    } catch (e: URISyntaxException) {
        bad(e.message ?: "unparsable")
    }

    val scheme = when (uri.scheme?.lowercase()) {
        "http", "ws" -> "ws"
        "https", "wss" -> "wss"
        null -> bad("missing scheme")
        else -> bad("unsupported scheme `${uri.scheme}`")
    }

    val authority = uri.rawAuthority ?: bad("missing host")

    val segments = (uri.rawPath ?: "")
        .split('/')
        .filter { it.isNotEmpty() }
        .toMutableList()
    if (segments.lastOrNull() != "ws") segments.add("ws")
    val path = "/" + segments.joinToString("/")

    val rebuilt = buildString {
        append(scheme).append("://").append(authority).append(path)
        uri.rawQuery?.let { append('?').append(it) }
        uri.rawFragment?.let { append('#').append(it) }
    }
    return try {
        URI(rebuilt)
    } catch (e: URISyntaxException) {
        bad(e.message ?: "cannot rebuild url")
    }
}
