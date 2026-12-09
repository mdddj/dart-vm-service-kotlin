package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import kotlinx.coroutines.runBlocking

object Flutter {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: "http://127.0.0.1:8181/"
            VmService.connect(url).use { vm ->
                val isolate = vm.mainIsolate()
                if (!vm.isFlutter(isolate.id)) {
                    println("${isolate.name} is not a Flutter isolate")
                    return@use
                }

                println("available extensions: ${vm.flutterExtensions(isolate.id).size}")
                println("debugPaint: ${vm.flutterToggle(isolate.id, FlutterToggle.DebugPaint)}")
                vm.setFlutterToggle(isolate.id, FlutterToggle.DebugPaint, true)

                println("timeDilation: ${vm.timeDilation(isolate.id)}")
                vm.setTimeDilation(isolate.id, 2.0)

                val dump = vm.dumpFlutter(isolate.id, FlutterDump.App)
                println("--- debugDumpApp (first 20 lines) ---")
                println(dump.lineSequence().take(20).joinToString("\n"))

                vm.setTimeDilation(isolate.id, 1.0)
                vm.setFlutterToggle(isolate.id, FlutterToggle.DebugPaint, false)
            }
        }
    }
}
