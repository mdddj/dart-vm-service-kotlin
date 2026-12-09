---
name: dart-vm-kotlin-port
description: dart-vm-kotlin is a Kotlin port of ~/dev/dart-vm-service; build stack and API-shape decisions
type: reference
---

**Why**: The signalling crate is the Rust `dart-vm-service` (~/dev/dart-vm-service). The Kotlin port
must stay 1:1 with its RPCs, types, and semantics so the two can be diffed.

**How to apply**:
- Build: Gradle wrapper 8.14.8, Kotlin 2.5.0 + serialization plugin, JDK 21 toolchain.
  Gradle was not installed; the wrapper was bootstrapped from a downloaded 8.14.8 distribution.
- Async: kotlinx-coroutines; transport is the JDK built-in `java.net.http.WebSocket` (no Ktor/tungstenite).
- JSON: kotlinx-serialization. Protocol oddities are handled with custom KSerializers in
  `types/Serializers.kt`: untagged unions (`ValueRef`/`EvalResult`/`Obj`/`BreakpointLocation`),
  flattened objects (`Instance`/`Function`/`Field`/`HttpProfileRequest`/`ReloadReport`),
  and the `@Instance` kind `Null` treated as absent (`LibraryRefOrNullSerializer`).
- Open VM-sent enums (EventKind, InstanceKind, ...) use a `WireEnumSerializer` + `Unknown` variant.
- Package `io.github.mdddj.dartvmservice`, coordinates `io.github.mdddj:dart-vm-service:0.3.2`.
- RPCs are `suspend` extension functions in `api/*.kt`; events are `Flow`/`EventStream`.
- `VmService.close()` must be called explicitly (no Rust-style Drop refcounting).

**Related**: [[dart-vm-service-rust]]
