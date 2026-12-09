---
name: live-flutter-test-target
description: How to exercise dart-vm-kotlin against the real running Flutter app (fstore on a physical iPhone); iproxy ports and probe tasks
---

**Why**: The only real end-to-end validation of the SDK is a live Flutter app, not the
unit tests. On this machine a real target is usually already running.

**How to apply**:
- The VM service often sits behind `iproxy` (libimobiledevice), not a simulator: the
  `127.0.0.1:<port>` address is a USB-forwarded port on a **physical iPhone**.
  Confirm with `xcrun devicectl list devices` and `ps -ax -o args | grep iproxy`
  (shows `iproxy <macport>:<deviceport> --udid <UDID>`).
- A process running *on the device* is not visible in `ps` on the Mac, and the app's
  `Platform.executable` starts with `/var/containers/Bundle/Application/...` (a
  simulator path instead contains `CoreSimulator/Devices`). Evaluate that via the SDK
  to prove physical vs simulator.
- In-app probes live in `examples/` (stripped from the published jar): `LiveProbe`,
  `DeviceProbe` (device report + real hot reload), `DeviceInfoProbe`. Run them with
  `./gradlew runLiveProbe -Purl=ws://127.0.0.1:<port>/<token>=/ws -q`.
- `hotReload()` with `HotReloadStrategy.Auto` goes through Flutter Tools'
  `reloadSources` (recompiles + reassembles); it needs `flutter run` attached. It takes
  ~2 s and leaves the isolate alive.
- `getQueuedMicrotasks` returns VM error `[100] Feature is disabled` on Flutter — that
  is the VM, not the SDK.
- `VmService.hostDevice()` (host helper, new) resolves the device from the `iproxy`
  table + device query; the VM service itself never exposes the model. Cross-platform:
  `ps` on macOS/Linux, PowerShell on Windows, `xcrun devicectl` on macOS (simulators +
  marketing name), libimobiledevice (`ideviceinfo`) everywhere. For the fstore target it
  reports `iPhone 12 Pro Max (iPhone13,4) "梁典典的iPhone" iOS 27.2.1 [wired] via iproxy 59736->55112`.

**Related**: [[dart-vm-kotlin-port]]
