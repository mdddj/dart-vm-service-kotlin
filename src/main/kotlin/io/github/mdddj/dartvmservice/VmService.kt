package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.ErrorObject
import io.github.mdddj.dartvmservice.types.Sentinel
import io.github.mdddj.dartvmservice.types.StreamEvent
import io.github.mdddj.dartvmservice.types.StreamId
import java.net.http.HttpClient
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val DEFAULT_EVENT_BUFFER = 1024
private val DEFAULT_REQUEST_TIMEOUT: Duration = 30.seconds

/** Configures and opens a [VmService] connection. */
class VmServiceBuilder internal constructor() {

    private var requestTimeout: Duration? = DEFAULT_REQUEST_TIMEOUT
    private var eventBuffer: Int = DEFAULT_EVENT_BUFFER
    private var dispatcher: CoroutineDispatcher = Dispatchers.IO

    /** Per-request timeout (default 30 s). */
    fun requestTimeout(timeout: Duration): VmServiceBuilder = apply { requestTimeout = timeout }

    /** Wait forever for answers. */
    fun noRequestTimeout(): VmServiceBuilder = apply { requestTimeout = null }

    /**
     * How many events a slow [EventStream] may lag behind before it starts losing
     * the oldest ones (default 1024).
     */
    fun eventBuffer(capacity: Int): VmServiceBuilder = apply { eventBuffer = capacity }

    /** Dispatcher used for socket callbacks and outbound replies (default [Dispatchers.IO]). */
    fun dispatcher(dispatcher: CoroutineDispatcher): VmServiceBuilder = apply { this.dispatcher = dispatcher }

    /**
     * Connects to [url]: the `http://…/token=/` address printed by
     * `dart run --observe` / `flutter run`, or the `ws://…/ws` form.
     */
    suspend fun connect(url: String): VmService {
        val client = HttpClient.newBuilder().executor(dispatcher.asExecutor()).build()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val connection = openConnection(url, client, scope, requestTimeout, eventBuffer)
        return VmService(connection, requestTimeout)
    }
}

/**
 * A connection to a Dart VM Service.
 *
 * The connection closes when [close] is called (or the VM exits); there is no
 * implicit reference counting — keep one handle and pass it around freely, it is
 * cheap to share and safe to use from many coroutines.
 */
class VmService internal constructor(
    private val connection: VmConnection,
    private val requestTimeout: Duration?,
) : AutoCloseable {

    /** The (normalised) WebSocket URL in use. */
    val url: String get() = connection.url.toString()

    /** `true` once the socket has ended. */
    val isClosed: Boolean get() = connection.isClosed

    /** Resolves when the socket ends (VM exited, network error, [close]). */
    suspend fun awaitClosed() = connection.awaitClosed()

    /** Closes the connection. Pending requests fail with [VmServiceException.Closed]. */
    override fun close() = connection.close()

    // ---- raw access ------------------------------------------------------

    /**
     * Calls any RPC from the [RpcMethod] enum with hand-built params.
     * `Sentinel` answers become [VmServiceException.Sentinel].
     */
    suspend fun callMethod(method: RpcMethod, params: JsonElement): JsonElement {
        val value = connection.send(method.wire, params)
        checkSentinel(value)
        return value
    }

    /**
     * Calls a service extension (`ext.*`, e.g. `ext.flutter.debugPaint`) on an
     * isolate. Extension parameters are `string -> string`; `isolateId` is added
     * for you. Returns the raw JSON result.
     */
    suspend fun callExtension(
        isolateId: String,
        method: String,
        args: Map<String, String> = emptyMap(),
    ): JsonElement {
        val params = Params().with("isolateId", isolateId)
        args.forEach { (key, value) -> params.with(key, value) }
        return connection.send(method, params.toJson())
    }

    /**
     * Escape hatch: call any method name (including ones newer than this library)
     * and get the raw JSON result without any interpretation.
     */
    suspend fun callRaw(method: String, params: JsonElement): JsonElement = connection.send(method, params)

    // ---- internals shared with the typed API -----------------------------

    internal suspend fun <T> request(method: RpcMethod, params: Params, serializer: KSerializer<T>): T {
        val value = callMethod(method, params.toJson())
        return decode(value, serializer)
    }

    internal fun <T> decode(value: JsonElement, serializer: KSerializer<T>): T = try {
        VmJson.decodeFromJsonElement(serializer, value)
    } catch (e: Throwable) {
        throw VmServiceException.Json(e)
    }

    /** For RPCs returning `Success` (or `Success|Error`). */
    internal suspend fun requestUnit(method: RpcMethod, params: Params) {
        val value = callMethod(method, params.toJson())
        val type = (value as? JsonObject)?.get("type").let { (it as? JsonPrimitive)?.contentOrNull }
        if (type == "Error") {
            throw VmServiceException.Vm(decode(value, ErrorObject.serializer()))
        }
    }

    private fun checkSentinel(value: JsonElement) {
        val obj = value as? JsonObject ?: return
        if ((obj["type"] as? JsonPrimitive)?.contentOrNull == "Sentinel") {
            throw VmServiceException.Sentinel(decode(value, Sentinel.serializer()))
        }
    }

    // ---- events ----------------------------------------------------------

    /** All events of all streams you have subscribed to on this connection. */
    fun events(): EventStream = connection.events()

    /**
     * Events of a single stream. Does **not** call `streamListen`; see
     * [subscribe].
     */
    fun stream(stream: StreamId): EventStream = connection.stream(stream)

    /**
     * `streamListen` + a filtered [EventStream] in one step. Subscribing twice is
     * fine (error 103 is swallowed).
     */
    suspend fun subscribe(stream: StreamId): EventStream {
        // Create the receiver first so no event between listen and collect is lost.
        val events = this.stream(stream)
        try {
            streamListen(stream)
        } catch (e: VmServiceException) {
            if (e.rpcCode != RpcErrorCode.StreamAlreadySubscribed) throw e
        }
        return events
    }

    internal fun registeredServicesNow() = connection.services()

    internal fun setServiceStreamListening() = connection.setServiceStreamListening()

    internal fun isServiceStreamListening() = connection.isServiceStreamListening()

    companion object {
        /** Connects with default settings. See [VmServiceBuilder] to customise. */
        suspend fun connect(url: String): VmService = VmServiceBuilder().connect(url)

        fun builder(): VmServiceBuilder = VmServiceBuilder()
    }
}
