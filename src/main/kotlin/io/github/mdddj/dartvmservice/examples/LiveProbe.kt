package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import io.github.mdddj.dartvmservice.types.EvalResult
import io.github.mdddj.dartvmservice.types.StreamId
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Read-only-ish probe against a real, running VM service. Every step is isolated:
 * one failure prints and the run continues. Pass the URL as arg 0 or VM_SERVICE_URL.
 */
object LiveProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: return@runBlocking println("no url")
            var pass = 0
            var fail = 0
            suspend fun step(name: String, body: suspend () -> Unit) {
                try {
                    body()
                    pass++
                    println("PASS  $name")
                } catch (e: Throwable) {
                    fail++
                    println("FAIL  $name -> ${e::class.simpleName}: ${e.message}")
                }
            }

            println("== connecting to $url ==")
            VmService.connect(url).use { vm ->
                println("normalised: ${vm.url}")

                step("getVersion") { println("      ${vm.getVersion()}") }
                step("getSupportedProtocols") { println("      ${vm.getSupportedProtocols()}") }
                step("getVm") { println("      ${vm.getVm().let { "${it.name} ${it.version} pid=${it.pid} os=${it.operatingSystem} isolates=${it.isolates.size}" }}") }
                step("getProcessMemoryUsage") { println("      ${vm.getProcessMemoryUsage()}") }
                step("getFlagList") { println("      flags=${vm.getFlagList().flags.size}") }

                val isolate = vm.mainIsolate()
                println("-- main isolate ${isolate.id} '${isolate.name}' --")

                step("getIsolate") {
                    val iso = vm.getIsolate(isolate.id)
                    println("      runnable=${iso.runnable} rootLib=${iso.rootLib?.uri} libs=${iso.libraries.size} extRPCs=${iso.extensionRpcs.size} pause=${iso.pauseEvent?.kind}")
                }
                step("getIsolatePauseEvent") { println("      ${vm.getIsolatePauseEvent(isolate.id).kind}") }
                step("getMemoryUsage") { println("      ${vm.getMemoryUsage(isolate.id)}") }
                step("getPorts") { println("      ${vm.getPorts(isolate.id)}") }
                step("getClassList") { println("      classes=${vm.getClassList(isolate.id).classes.size}") }
                step("getScripts") { println("      scripts=${vm.getScripts(isolate.id).scripts.size}") }
                step("getQueuedMicrotasks") { println("      ${vm.getQueuedMicrotasks(isolate.id)}") }

                step("registeredServices") { vm.registeredServices().forEach { println("      ${it.service} -> ${it.alias}") } }
                step("isFlutter") { println("      isFlutter=${vm.isFlutter(isolate.id)}") }
                step("flutterExtensions") { println("      ${vm.flutterExtensions(isolate.id).size} extensions") }
                step("timeDilation") { println("      ${vm.timeDilation(isolate.id)}") }
                step("flutterToggle(DebugPaint)") { println("      paint=${vm.flutterToggle(isolate.id, FlutterToggle.DebugPaint)}") }
                step("dumpFlutter(App)") {
                    val dump = vm.dumpFlutter(isolate.id, FlutterDump.App)
                    println("      ${dump.lineSequence().count()} lines; first: ${dump.lineSequence().firstOrNull()}")
                }

                step("evaluate 1+2") {
                    val root = vm.getIsolate(isolate.id).rootLib
                    if (root == null) println("      no rootLib") else when (val r = vm.evaluate(isolate.id, root.id, "1 + 2")) {
                        is EvalResult.Instance -> println("      1 + 2 = ${r.value.valueAsString}")
                        is EvalResult.Error -> println("      error: ${r.value.message}")
                    }
                }

                step("getCpuSamples") {
                    val range = io.github.mdddj.dartvmservice.types.TimeRange(0L, 86_400_000_000L)
                    println("      samples=${vm.getCpuSamples(isolate.id, range).samples.size}")
                }

                step("subscribe Logging + collect 2s") {
                    val logs = vm.subscribe(StreamId.Logging)
                    var n = 0
                    withTimeoutOrNull(2_000) { logs.take(3).collect { n++; println("      event ${it.event.kind}") } }
                    println("      received $n logging events")
                }
            }
            println("== done: $pass passed, $fail failed ==")
        }
    }
}
