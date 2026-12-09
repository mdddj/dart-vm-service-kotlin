# dart-vm-service (Kotlin)

A coroutines client for the **Dart VM Service Protocol** — the JSON-RPC 2.0 over
WebSocket interface that Dart and Flutter debuggers, DevTools and `flutter attach`
talk to. Kotlin port of the Rust crate [`dart-vm-service`](https://github.com/mdddj/dart-vm-service).

Use it to build tooling in Kotlin/JVM that can:

- inspect isolates, libraries, classes and objects
- set breakpoints, pause, step, evaluate expressions
- hot reload and hot restart (through the Flutter tool, or the plain VM where possible)
- profile CPU, memory and allocations, fetch timelines and heap snapshots
- subscribe to VM events (logs, stdout/stderr, GC, debug, isolate lifecycle)
- call service extensions such as `ext.flutter.*` and monitor `dart:io` HTTP requests

## Install

```kotlin
// build.gradle.kts
dependencies {
    implementation("io.github.mdddj:dart-vm-service:0.3.2")
}
```

Build, test and install locally:

```sh
./gradlew build               # compile + tests (33 tests) + jar
./gradlew publishToMavenLocal  # install into ~/.m2
```

Requires JDK 21 (the WebSocket transport is the JDK's built-in
`java.net.http.WebSocket`, so there is no transport dependency).

## Quick start

Start a Dart program with the VM service enabled; it prints an address:

```text
$ dart --observe=0 app.dart
The Dart VM service is listening on http://127.0.0.1:59260/6jEJRXniY7s=/
```

```kotlin
import io.github.mdddj.dartvmservice.*
import io.github.mdddj.dartvmservice.types.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.collect

fun main() = runBlocking {
    // `http://.../token=/` and `ws://.../ws` addresses are both accepted.
    val vm = VmService.connect("http://127.0.0.1:59260/6jEJRXniY7s=/")

    val isolate = vm.mainIsolate()
    val root = vm.getIsolate(isolate.id).rootLib!!

    // Evaluate an expression in the app's root library.
    when (val result = vm.evaluate(isolate.id, root.id, "1 + 2")) {
        is EvalResult.Instance -> println("1 + 2 = ${result.value.valueAsString}")
        is EvalResult.Error -> println("runtime error: ${result.value.message}")
    }

    // Hot reload.
    val report = vm.reloadSources(isolate.id)
    println("reload ok: ${report.success}")

    // Typed event streams are Flows.
    val logs = vm.subscribe(StreamId.Logging)
    logs.collect { println(it.event.kind) }

    vm.close()
}
```

## Events

`subscribe(stream)` calls `streamListen` and returns an `EventStream` (a `Flow<StreamEvent>`).
Each stream has its own buffered channel, so no event is lost between `streamListen` and the
first `collect`; if a collector lags behind, the oldest buffered events are dropped.

```kotlin
import kotlinx.coroutines.flow.collect

val debug = vm.subscribe(StreamId.Debug)
debug.collect { event ->
    if (event.event.kind.isPause) println("paused: ${event.event.topFrame?.function?.name}")
}

// All streams you subscribed to on this connection:
vm.events().collect { /* ... */ }
```

## Hot reload and hot restart

These are not single VM RPCs. When the app was started by `flutter run`, the Flutter
tool registers `reloadSources` and `hotRestart` services; the helpers use whichever is
available.

```kotlin
val result = vm.hotReload(isolate.id)             // Auto: Flutter tool, else VM reload
check(result.isSuccess)

// Needs the Flutter tool; returns the new main isolate (a restart creates a new one).
val newIsolate = vm.hotRestart()
```

On a plain `dart run` VM, `hotRestart` throws `VmServiceException.Unsupported`.

## Monitoring HTTP requests

Requests made through `dart:io`'s `HttpClient` (and therefore `package:http` and `dio` on the
Dart VM) are recorded by the VM and exposed through the `ext.dart.io.*` extensions.

```kotlin
vm.watchHttpRequests(isolate.id).collect { req ->
    if (req.isFinished) println("${req.method} ${req.uri} -> ${req.statusCode} in ${req.durationMicros}us")
}
```

`getHttpProfileRequest` additionally returns the captured request and response bodies.

## Flutter extensions

`ext.flutter.*` extensions answer with top-level string values. The wrappers decode them:

```kotlin
vm.setFlutterToggle(isolate.id, FlutterToggle.DebugPaint, true)
println(vm.dumpFlutter(isolate.id, FlutterDump.App))
vm.setTimeDilation(isolate.id, 2.0)
vm.evict(isolate.id, "AssetManifest.bin")
```

## Which device is this?

The VM service never reveals the hardware: `getVM` reports only `operatingSystem` and
`targetCPU`. The SDK resolves a `127.0.0.1:<port>` address back to the real device by
reading the host's `iproxy` tunnel table and querying the connected hardware:

```kotlin
val host = vm.hostDevice()
println(host?.describe())
// iPhone 12 Pro Max (iPhone13,4) "my iPhone" iOS 27.2.1 [wired] via iproxy 59736->55112
println(host?.isPhysicalDevice) // true: USB-forwarded, not a simulator
```

These helpers are host-side only (they shell out to `ps`/PowerShell, `xcrun`, and
libimobiledevice) and are not part of the wire protocol. Platform support:

| Platform | `iproxy` lookup | Device info |
| --- | --- | --- |
| macOS | `ps` | `devicectl` (physical + simulators) + libimobiledevice |
| Linux | `ps` | libimobiledevice (`libimobiledevice-utils`) |
| Windows | PowerShell `Get-CimInstance Win32_Process` | libimobiledevice (`idevice_id.exe`, `ideviceinfo.exe`) |

Missing tools are skipped: `hostDevice()` returns `null` rather than throwing. The
marketing name for physical devices comes from a built-in `ProductType` table when
`devicectl` is unavailable. Lower-level pieces: `portForwards()`, `connectedDevices()`,
`hostDeviceForServicePort(port)`.

## Design

- `VmService` is a handle around one WebSocket (JDK `java.net.http.WebSocket`); share it freely
  and call `close()` when done. The JDK client is push based, so the listener callbacks play the
  role of the Rust crate's reader task; outbound frames are serialized with a `Mutex`.
- Every public RPC of the spec has a typed `suspend` extension function; RPC names live in
  `RpcMethod`.
- Fixed argument sets are enums: `StreamId`, `StepOption`, `ExceptionPauseMode`,
  `SourceReportKind`, `VmFlag`, `TimelineStream`, `IdAssignmentPolicy`, ...
- RPCs with many optional parameters take an options data class (`ReloadOptions`, `EvalOptions`, ...)
  with fluent setters (`EvalOptions().force(false)`-style is `copy`-based).
- `X|Sentinel` results map `Sentinel` to `VmServiceException.Sentinel`.
- Enums the VM sends carry an `Unknown` variant, so a newer VM never breaks decoding.
- Errors are the sealed `VmServiceException` hierarchy (`Rpc`, `Sentinel`, `Vm`, `Closed`, ...).
- Escape hatches: `callMethod`, `callExtension`, `callRaw`.

## Examples

The `examples` package mirrors the Rust crate's `examples/`:

```sh
VM_SERVICE_URL='http://127.0.0.1:59260/6jEJRXniY7s=/' ./gradlew runSmoke
./gradlew runInspect
./gradlew runHot
./gradlew runHttpMonitor
./gradlew runFlutter
./gradlew runLiveProbe  -Purl=ws://127.0.0.1:<port>/<token>=/ws   # broad RPC probe
./gradlew runDeviceProbe -Purl=...                                # device + real hot reload
./gradlew runDeviceInfoProbe -Purl=...                            # host device + Platform info
```

## Publishing

Mirrors the `sdks/java` setup in `dd_server_rust`: artifacts are published to Maven
Central through the Central Portal **bundle** workflow (no Nexus uploader).

Credentials live in `~/.central-portal.env` (0600): `CENTRAL_USER`, `CENTRAL_PASS`,
`GPG_KEY_ID`, `GPG_PASSPHRASE`.

```sh
./scripts/publish-central.sh --dry-run   # build + sign + zip into build/central-bundle.zip
./scripts/publish-central.sh             # build + sign + upload + wait for PUBLISHED
```

Bump `version=` in `gradle.properties` before a release; an already-published version
cannot be overwritten on Central.
