package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import io.github.mdddj.dartvmservice.types.EvalResult
import kotlinx.coroutines.runBlocking

/** Evaluates dart:io / dart:ui on the live app to identify the device it runs on. */
object DeviceInfoProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: return@runBlocking println("no url")
            VmService.connect(url).use { vm ->
                println("== host device (from iproxy + devicectl) ==")
                runCatching { vm.hostDevice() }.getOrNull()?.let { h ->
                    println("  ${h.describe()}")
                    println("  udid=${h.udid} physical=${h.isPhysicalDevice}")
                } ?: println("  not resolved")

                val isolate = vm.mainIsolate()
                val iso = vm.getIsolate(isolate.id)

                suspend fun eval(lib: String, expr: String) {
                    val ref = iso.libraries.firstOrNull { it.uri == lib }
                    if (ref == null) {
                        println("  $lib: not found")
                        return
                    }
                    when (val r = vm.evaluate(isolate.id, ref.id, expr)) {
                        is EvalResult.Instance -> println("  $expr = ${r.value.valueAsString}")
                        is EvalResult.Error -> println("  $expr -> ERROR ${r.value.message}")
                    }
                }

                println("== dart:io ==")
                eval("dart:io", "Platform.localHostname")
                eval("dart:io", "Platform.operatingSystemVersion")
                eval("dart:io", "Platform.numberOfProcessors")
                eval("dart:io", "Platform.environment['SIMULATOR_DEVICE_NAME'] ?? 'not-a-simulator'")
                eval("dart:io", "Platform.environment['SIMULATOR_UDID'] ?? 'not-a-simulator'")

                println("== dart:ui ==")
                eval("dart:ui", "PlatformDispatcher.instance.views.first.physicalSize")
                eval("dart:ui", "PlatformDispatcher.instance.views.first.devicePixelRatio")
                eval("dart:ui", "PlatformDispatcher.instance.implicitView?.physicalSize")
                eval("dart:ui", "PlatformDispatcher.instance.displays.first.size")
                eval("dart:ui", "PlatformDispatcher.instance.displays.first.devicePixelRatio")
                eval("dart:io", "Platform.executable")
            }
        }
    }
}
