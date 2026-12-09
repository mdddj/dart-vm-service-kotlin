package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.IsolateRef
import io.github.mdddj.dartvmservice.types.RegisteredService
import io.github.mdddj.dartvmservice.types.ReloadReport
import io.github.mdddj.dartvmservice.types.StreamId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Hot reload and hot restart helpers.
 *
 * These two operations are **not** a single VM RPC:
 *
 * * The VM only knows `reloadSources` - it re-reads the sources *already on the
 *   device*. It never compiles anything and does not rebuild Flutter widgets.
 * * When the app was started by `flutter run`, the Flutter tool registers the
 *   services `reloadSources` and `hotRestart` (alias `Flutter Tools`) with the VM
 *   service. Calling those makes the tool recompile, sync the files, reload (or
 *   restart) and reassemble the widget tree, exactly like pressing `r` / `R`.
 * * A bare `dart run` VM has no hot restart at all.
 */

/** Alias the Flutter tool registers its services under. */
const val FLUTTER_TOOLS_ALIAS: String = "Flutter Tools"

private const val RELOAD_SERVICE = "reloadSources"
private const val RESTART_SERVICE = "hotRestart"
private const val REASSEMBLE_EXTENSION = "ext.flutter.reassemble"

/** How long without a new `ServiceRegistered` event counts as "replay finished". */
private val REPLAY_IDLE: Duration = 250.milliseconds

/** Which mechanism [hotReload] should use. */
enum class HotReloadStrategy {
    /** Flutter Tools if it is attached, otherwise the plain VM reload. */
    Auto,

    /** Require the `reloadSources` service of the Flutter tool. */
    FlutterTools,

    /** Always use the VM's own `reloadSources` RPC (no recompilation). */
    Vm,
}

/** Options for [hotReload]. */
data class HotReloadOptions(
    val strategy: HotReloadStrategy = HotReloadStrategy.Auto,
    /** Reload even unchanged sources (VM path; the Flutter tool ignores it). */
    val force: Boolean = false,
    /** Pause the isolate after the reload. */
    val pause: Boolean = false,
    /** VM path only. */
    val rootLibUri: String? = null,
    /** VM path only. */
    val packagesUri: String? = null,
    /**
     * VM path only: call `ext.flutter.reassemble` after a successful reload so
     * Flutter rebuilds the widget tree (default `true`; skipped for non-Flutter
     * isolates).
     */
    val reassemble: Boolean = true,
) {
    fun strategy(value: HotReloadStrategy): HotReloadOptions = copy(strategy = value)
    fun force(value: Boolean): HotReloadOptions = copy(force = value)
    fun pause(value: Boolean): HotReloadOptions = copy(pause = value)
    fun rootLibUri(value: String): HotReloadOptions = copy(rootLibUri = value)
    fun packagesUri(value: String): HotReloadOptions = copy(packagesUri = value)
    fun reassemble(value: Boolean): HotReloadOptions = copy(reassemble = value)
}

/** Outcome of [hotReload]. */
sealed interface HotReloadResult {
    /**
     * The Flutter tool did the whole job (compile, sync, reload, reassemble). It
     * reports only success; failures come back as an exception.
     */
    data object FlutterTools : HotReloadResult

    /** Plain VM reload. */
    data class Vm(
        val report: ReloadReport,
        /** `ext.flutter.reassemble` was called afterwards. */
        val reassembled: Boolean,
    ) : HotReloadResult

    /** `false` if the VM rejected the new code (for example a compile error). */
    val isSuccess: Boolean
        get() = when (this) {
            FlutterTools -> true
            is Vm -> report.success
        }
}

/** Options for [hotRestart]. */
data class HotRestartOptions(
    /** Pause the isolate at start after the restart. */
    val pause: Boolean = false,
    /** How long to wait for the restarted app's isolate to become runnable (default 15 s). */
    val waitTimeout: Duration = 15.seconds,
) {
    fun pause(value: Boolean): HotRestartOptions = copy(pause = value)
    fun waitTimeout(value: Duration): HotRestartOptions = copy(waitTimeout = value)
}

/**
 * Services other clients registered with `registerService` (the Flutter tool's
 * `reloadSources` / `hotRestart`, IDE services, ...).
 *
 * The first call subscribes to the `Service` stream, so the list is complete after
 * a short settle time (~250 ms); later calls are instant and stay up to date.
 */
suspend fun VmService.registeredServices(): List<RegisteredService> {
    if (!isServiceStreamListening()) {
        val replay = subscribe(StreamId.Service)
        // The VM/DDS replays existing registrations right after subscribing.
        withTimeoutOrNull(REPLAY_IDLE) { replay.collect { } }
    }
    return registeredServicesNow()
}

/**
 * Looks up a registered service by its name (`hotRestart`, ...). If several
 * clients registered it, the Flutter tool's one wins.
 */
suspend fun VmService.findRegisteredService(service: String): RegisteredService? {
    val matches = registeredServices().filter { it.service == service }
    val first = matches.firstOrNull() ?: return null
    return if (first.alias == FLUTTER_TOOLS_ALIAS) {
        first
    } else {
        matches.firstOrNull { it.alias == FLUTTER_TOOLS_ALIAS } ?: first
    }
}

/**
 * `true` when a Flutter tool (`flutter run` / `flutter attach`) is attached and
 * offers hot reload and hot restart.
 */
suspend fun VmService.hasFlutterTools(): Boolean = findRegisteredService(RESTART_SERVICE) != null

/**
 * Hot reload.
 *
 * With [HotReloadStrategy.Auto] (default): if the Flutter tool is attached it
 * recompiles your changes and reloads; otherwise the VM re-reads the sources on
 * disk and, for Flutter isolates, Flutter is told to reassemble.
 *
 * ```
 * val isolate = vm.mainIsolate()
 * val result = vm.hotReload(isolate.id)
 * check(result.isSuccess)
 * ```
 */
suspend fun VmService.hotReload(
    isolateId: String,
    options: HotReloadOptions = HotReloadOptions(),
): HotReloadResult {
    val tool = when (options.strategy) {
        HotReloadStrategy.Vm -> null
        HotReloadStrategy.Auto -> findRegisteredService(RELOAD_SERVICE)
        HotReloadStrategy.FlutterTools -> findRegisteredService(RELOAD_SERVICE)
            ?: throw VmServiceException.Unsupported(
                "no Flutter tool is attached (service `reloadSources` is not registered)",
            )
    }

    if (tool != null) {
        val params = buildJsonObject {
            put("isolateId", JsonPrimitive(isolateId))
            put("force", JsonPrimitive(options.force))
            put("pause", JsonPrimitive(options.pause))
        }
        callRaw(tool.method, params)
        return HotReloadResult.FlutterTools
    }

    val report = reloadSources(
        isolateId,
        ReloadOptions(
            force = options.force,
            pause = options.pause,
            rootLibUri = options.rootLibUri,
            packagesUri = options.packagesUri,
        ),
    )

    var reassembled = false
    if (report.success && options.reassemble) {
        val isolate = getIsolate(isolateId)
        if (isolate.hasExtension(REASSEMBLE_EXTENSION)) {
            callExtension(isolateId, REASSEMBLE_EXTENSION)
            reassembled = true
        }
    }
    return HotReloadResult.Vm(report, reassembled)
}

/**
 * Hot restart: throws away the app state and runs `main()` again.
 *
 * Needs the Flutter tool (`flutter run` / `flutter attach`); a plain Dart VM cannot
 * restart itself and yields [VmServiceException.Unsupported].
 *
 * A restart creates a new isolate, so old isolate ids stop working. This function
 * waits for the new one and returns it (`null` if it did not show up in
 * [HotRestartOptions.waitTimeout]); subscriptions on the old isolate must be
 * renewed.
 */
suspend fun VmService.hotRestart(options: HotRestartOptions = HotRestartOptions()): IsolateRef? {
    val service = findRegisteredService(RESTART_SERVICE) ?: throw VmServiceException.Unsupported(
        "hot restart needs the Flutter tool (`flutter run`/`flutter attach`); " +
            "service `hotRestart` is not registered",
    )

    val before = getVm().isolates.map { it.id }
    callRaw(service.method, buildJsonObject { put("pause", JsonPrimitive(options.pause)) })
    return waitForNewIsolate(before, options.waitTimeout)
}

/** Polls until a runnable, non-system isolate that was not in `before` appears. */
private suspend fun VmService.waitForNewIsolate(
    before: List<String>,
    timeout: Duration,
): IsolateRef? {
    val deadline = System.nanoTime() + timeout.inWholeNanoseconds
    while (true) {
        runCatching { getVm() }.getOrNull()?.let { vm ->
            for (candidate in vm.isolates.filter { !it.isSystemIsolate }) {
                if (candidate.id in before) continue
                val isolate = runCatching { getIsolate(candidate.id) }.getOrNull()
                if (isolate?.runnable == true) return candidate
            }
        }
        if (System.nanoTime() >= deadline) return null
        delay(100)
    }
}
