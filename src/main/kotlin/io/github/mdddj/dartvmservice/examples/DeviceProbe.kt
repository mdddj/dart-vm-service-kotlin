package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Polls a live Flutter app for the device it runs on and exercises a real hot reload. */
object DeviceProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: return@runBlocking println("no url")
            VmService.connect(url).use { vm ->
                val vmInfo = vm.getVm()
                println("== VM ==")
                println("  name          ${vmInfo.name}")
                println("  engine        ${vmInfo.version}")
                println("  os            ${vmInfo.operatingSystem}")
                println("  hostCPU       ${vmInfo.hostCpu}")
                println("  targetCPU     ${vmInfo.targetCpu}")
                println("  bits          ${vmInfo.architectureBits}")
                println("  pid           ${vmInfo.pid}")
                println("  startTime     ${vmInfo.startTime}")
                println("  isolates      ${vmInfo.isolates.joinToString { "${it.name}(${it.id})" }}")

                val isolate = vm.mainIsolate()
                val iso = vm.getIsolate(isolate.id)
                println("== isolate ==")
                println("  rootLib       ${iso.rootLib?.uri}")
                println("  runnable      ${iso.runnable}")
                println("  pauseEvent    ${iso.pauseEvent?.kind}")

                // Device model / screen: Flutter exposes the render views.
                println("== _flutter.listViews ==")
                runCatching { vm.callRaw("_flutter.listViews", buildJsonObject {}) }
                    .onSuccess { println("  $it") }
                    .onFailure { println("  FAIL ${it.message}") }

                println("== ext.flutter.platformOverride ==")
                runCatching { vm.callExtension(isolate.id, "ext.flutter.platformOverride") }
                    .onSuccess { println("  $it") }
                    .onFailure { println("  FAIL ${it.message}") }

                println("== flutterVersion service ==")
                runCatching {
                    val svc = vm.findRegisteredService("flutterVersion")
                    if (svc == null) println("  not registered")
                    else vm.callRaw(svc.method, buildJsonObject { put("isolateId", JsonPrimitive(isolate.id)) })
                }.onSuccess { println("  $it") }.onFailure { println("  FAIL ${it.message}") }

                // --- real hot reload ---
                println("== hot reload ==")
                println("  hasFlutterTools=${vm.hasFlutterTools()}")
                vm.registeredServices().forEach { println("    ${it.service} -> ${it.method} (${it.alias})") }
                val start = System.nanoTime()
                val result = withTimeoutOrNull(120_000) {
                    runCatching { vm.hotReload(isolate.id) }
                }
                val ms = (System.nanoTime() - start) / 1_000_000
                when {
                    result == null -> println("  TIMEOUT after ${ms}ms")
                    result.isFailure -> println("  FAIL ${result.exceptionOrNull()?.let { "${it::class.simpleName}: ${it.message}" }} (${ms}ms)")
                    else -> {
                        val r = result.getOrThrow()
                        println("  result=${r::class.simpleName} success=${r.isSuccess} (${ms}ms)")
                    }
                }

                // App must still be healthy after the reload.
                val after = runCatching { vm.getIsolate(isolate.id) }
                println("  isolate still alive=${after.isSuccess} runnable=${after.getOrNull()?.runnable} rootLib=${after.getOrNull()?.rootLib?.uri}")
                runCatching { vm.evaluate(isolate.id, iso.rootLib!!.id, "1 + 2") }
                    .onSuccess { println("  post-reload eval: $it") }
                    .onFailure { println("  post-reload eval FAIL ${it.message}") }
            }
        }
    }
}
