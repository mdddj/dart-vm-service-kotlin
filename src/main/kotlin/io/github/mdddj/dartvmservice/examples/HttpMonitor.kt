package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking

object HttpMonitor {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: "http://127.0.0.1:8181/"
            VmService.connect(url).use { vm ->
                val isolate = vm.mainIsolate()
                println("watching HTTP requests of ${isolate.id} (Ctrl-C to stop)")
                vm.watchHttpRequests(isolate.id).collect { req ->
                    if (req.isFinished) {
                        println("${req.method} ${req.uri} -> ${req.statusCode} in ${req.durationMicros}us")
                    } else {
                        println("${req.method} ${req.uri} (in flight)")
                    }
                }
            }
        }
    }
}
