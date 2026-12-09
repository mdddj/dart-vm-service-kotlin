package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.Event
import io.github.mdddj.dartvmservice.types.RegisteredService
import io.github.mdddj.dartvmservice.types.StreamEvent
import io.github.mdddj.dartvmservice.types.StreamId
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.net.http.WebSocketHandshakeException
import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

private const val MAX_REDIRECTS = 5

/** Awaits a [CompletionStage] without pulling in `kotlinx-coroutines-jdk8`. */
internal suspend fun <T> CompletionStage<T>.awaitStage(): T =
    suspendCancellableCoroutine { cont ->
        whenComplete { value, error ->
            if (error != null) cont.resumeWithException(unwrapCompletion(error)) else cont.resume(value)
        }
    }

private fun unwrapCompletion(error: Throwable): Throwable {
    var e = error
    while ((e is CompletionException || e is ExecutionException) && e.cause != null) e = e.cause!!
    return e
}

internal sealed interface Handshake {
    data object Ok : Handshake
    data class Redirect(val location: String) : Handshake
}

/**
 * Connects (following the redirect a DDS issues in "single client mode") and
 * returns the live connection.
 */
internal suspend fun openConnection(
    url: String,
    client: HttpClient,
    scope: CoroutineScope,
    requestTimeout: Duration?,
    eventBuffer: Int,
): VmConnection {
    var wsUri = toWebSocketUrl(url)
    var redirects = 0
    while (true) {
        val connection = VmConnection(wsUri, client, scope, requestTimeout, eventBuffer)
        when (val outcome = connection.start()) {
            is Handshake.Ok -> return connection
            is Handshake.Redirect -> {
                redirects++
                if (redirects > MAX_REDIRECTS) {
                    throw VmServiceException.Protocol("too many redirects")
                }
                wsUri = toWebSocketUrl(outcome.location)
            }
        }
    }
}

/**
 * Owns one WebSocket. One instance per connection; [VmService] is the cheap
 * handle around it.
 *
 * The JDK's `WebSocket` is push based: the listener callbacks below are the
 * equivalent of the reference crate's reader task. Outbound frames are serialised
 * with [sendMutex] so requests cannot interleave.
 */
internal class VmConnection(
    val url: URI,
    private val client: HttpClient,
    private val scope: CoroutineScope,
    private val requestTimeout: Duration?,
    eventBuffer: Int,
) : WebSocket.Listener {

    private val pending = ConcurrentHashMap<String, CompletableDeferred<JsonElement>>()
    private val sendMutex = Mutex()
    private val closedFlag = AtomicBoolean(false)
    private val closedSignal = CompletableDeferred<Unit>()
    private val services = ConcurrentHashMap<String, RegisteredService>()
    private val serviceStreamListening = AtomicBoolean(false)
    private val hub = EventHub(eventBuffer)
    private val nextId = AtomicLong(1)

    @Volatile
    private var socket: WebSocket? = null

    private val textBuffer = StringBuilder()
    private val binaryBuffer = ByteArrayOutputStream()

    internal val isClosed: Boolean get() = closedFlag.get()

    internal suspend fun awaitClosed() { closedSignal.await() }

    internal fun events(): EventStream = hub.subscribe(null)

    internal fun stream(id: StreamId): EventStream = hub.subscribe(id)

    internal fun services(): List<RegisteredService> = services.values.toList()

    internal fun setServiceStreamListening() { serviceStreamListening.set(true) }

    internal fun isServiceStreamListening(): Boolean = serviceStreamListening.get()

    // ---- handshake -------------------------------------------------------

    internal suspend fun start(): Handshake {
        val future: CompletableFuture<WebSocket> = client.newWebSocketBuilder().buildAsync(url, this)
        return try {
            future.awaitStage()
            Handshake.Ok
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val cause = unwrapCompletion(e)
            if (cause is WebSocketHandshakeException && cause.response.statusCode() in 300..399) {
                val location = cause.response.headers().firstValue("location").orElse(null)
                    ?: throw VmServiceException.Protocol("redirect without Location header")
                return Handshake.Redirect(url.resolve(location).toString())
            }
            throw VmServiceException.WebSocket(cause)
        }
    }

    // ---- requests --------------------------------------------------------

    internal suspend fun send(method: String, params: JsonElement): JsonElement {
        if (closedFlag.get()) throw VmServiceException.Closed
        val id = nextId.getAndIncrement().toString()
        val payload = buildJsonObject {
            put("jsonrpc", JsonPrimitive("2.0"))
            put("id", JsonPrimitive(id))
            put("method", JsonPrimitive(method))
            put("params", params)
        }.toString()

        val answer = CompletableDeferred<JsonElement>()
        pending[id] = answer
        try {
            sendText(payload)
            return if (requestTimeout != null) {
                try {
                    withTimeout(requestTimeout) { answer.await() }
                } catch (e: TimeoutCancellationException) {
                    throw VmServiceException.Timeout(requestTimeout)
                }
            } else {
                answer.await()
            }
        } finally {
            pending.remove(id)
        }
    }

    private suspend fun sendText(payload: String) {
        sendMutex.withLock {
            val ws = socket ?: throw VmServiceException.Closed
            try {
                ws.sendText(payload, true).awaitStage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                throw VmServiceException.WebSocket(unwrapCompletion(e))
            }
        }
    }

    // ---- shutdown --------------------------------------------------------

    internal fun close() {
        if (!closedFlag.compareAndSet(false, true)) return
        socket?.let { ws -> runCatching { ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye") } }
        failAll(VmServiceException.Closed)
        runCatching { client.close() }
    }

    private fun failClosed(cause: Throwable) {
        if (!closedFlag.compareAndSet(false, true)) return
        failAll(cause)
    }

    private fun failAll(cause: Throwable) {
        pending.values.forEach { it.completeExceptionally(cause) }
        pending.clear()
        hub.close()
        closedSignal.complete(Unit)
    }

    // ---- WebSocket.Listener ---------------------------------------------

    override fun onOpen(webSocket: WebSocket) {
        socket = webSocket
        webSocket.request(1)
    }

    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
        textBuffer.append(data)
        if (last) {
            val text = textBuffer.toString()
            textBuffer.setLength(0)
            runCatching { handleMessage(text, null) }
        }
        webSocket.request(1)
        return null
    }

    override fun onBinary(webSocket: WebSocket, data: ByteBuffer, last: Boolean): CompletionStage<*>? {
        val chunk = ByteArray(data.remaining())
        data.get(chunk)
        binaryBuffer.write(chunk)
        if (last) {
            val payload = binaryBuffer.toByteArray()
            binaryBuffer.reset()
            runCatching { handleBinary(payload) }
        }
        webSocket.request(1)
        return null
    }

    override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
        failClosed(VmServiceException.Closed)
        return null
    }

    override fun onError(webSocket: WebSocket, error: Throwable) {
        failClosed(VmServiceException.WebSocket(error))
    }

    // ---- message handling ------------------------------------------------

    private fun handleMessage(text: String, binaryData: ByteArray?) {
        val message = VmJson.parseToJsonElement(text) as? JsonObject ?: return
        val method = (message["method"] as? JsonPrimitive)?.contentOrNull
        if (method != null) {
            val id = message["id"]
            if (id == null || id is JsonNull) {
                if (method == "streamNotify") dispatchEvent(message, binaryData)
            } else {
                // The VM (or DDS) is calling a service *we* would have registered.
                // This client does not host services, so say so.
                val reply = buildJsonObject {
                    put("jsonrpc", JsonPrimitive("2.0"))
                    put("id", id)
                    put("error", buildJsonObject {
                        put("code", JsonPrimitive(-32601))
                        put("message", JsonPrimitive("Method not found: $method"))
                    })
                }
                scope.launch { runCatching { sendText(reply.toString()) } }
            }
            return
        }

        val id = idKey(message["id"]) ?: return
        val answer = pending.remove(id) ?: return
        val error = message["error"]
        if (error != null && error !is JsonNull) {
            val rpc = try {
                VmJson.decodeFromJsonElement(RpcError.serializer(), error)
            } catch (e: Throwable) {
                answer.completeExceptionally(VmServiceException.Json(e))
                return
            }
            answer.completeExceptionally(VmServiceException.Rpc(rpc))
        } else {
            answer.complete(message["result"] ?: JsonNull)
        }
    }

    /**
     * Binary event layout: `u32 dataOffset | metadata (dataOffset-4 bytes JSON) | data`.
     *
     * The spec does not state the byte order of `dataOffset`; the VM writes it
     * little-endian.
     */
    private fun handleBinary(bytes: ByteArray) {
        if (bytes.size < 4) return
        val offset = (bytes[0].toInt() and 0xFF) or
            ((bytes[1].toInt() and 0xFF) shl 8) or
            ((bytes[2].toInt() and 0xFF) shl 16) or
            ((bytes[3].toInt() and 0xFF) shl 24)
        if (offset < 4 || offset > bytes.size) return
        val metadata = String(bytes, 4, offset - 4, Charsets.UTF_8)
        val data = bytes.copyOfRange(offset, bytes.size)
        handleMessage(metadata, data)
    }

    private fun dispatchEvent(message: JsonObject, binaryData: ByteArray?) {
        val params = message["params"] as? JsonObject ?: return
        val streamName = (params["streamId"] as? JsonPrimitive)?.contentOrNull ?: return
        val eventElement = params["event"] ?: return
        val event = try {
            VmJson.decodeFromJsonElement(Event.serializer(), eventElement)
        } catch (e: Throwable) {
            return
        }
        trackServices(event)
        hub.publish(StreamEvent(StreamId.from(streamName), event, binaryData))
    }

    private fun trackServices(event: Event) {
        when (event.kind) {
            io.github.mdddj.dartvmservice.types.EventKind.ServiceRegistered ->
                RegisteredService.fromEvent(event)?.let { services[it.method] = it }
            io.github.mdddj.dartvmservice.types.EventKind.ServiceUnregistered ->
                event.method?.let { services.remove(it) }
            else -> Unit
        }
    }

    /** JSON-RPC ids may be strings or numbers; we key on the string form. */
    private fun idKey(value: JsonElement?): String? = when (value) {
        is JsonPrimitive -> value.contentOrNull ?: value.content
        else -> null
    }
}
