package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import kotlinx.coroutines.runBlocking

object Hot {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: "http://127.0.0.1:8181/"
            VmService.connect(url).use { vm ->
                val services = vm.registeredServices()
                println("registered services:")
                services.forEach { println("  ${it.service} -> ${it.method} (${it.alias})") }
                println("flutter tools attached: ${vm.hasFlutterTools()}")

                val isolate = vm.mainIsolate()
                val reload = vm.hotReload(isolate.id)
                println("hot reload success: ${reload.isSuccess} ($reload)")

                if (vm.hasFlutterTools()) {
                    val restarted = vm.hotRestart()
                    println("restarted, main isolate is now ${restarted?.id}")
                } else {
                    println("hot restart needs the Flutter tool; skipping")
                }
            }
        }
    }
}
