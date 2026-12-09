package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import io.github.mdddj.dartvmservice.types.EvalResult
import io.github.mdddj.dartvmservice.types.StreamId
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

object Smoke {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: "http://127.0.0.1:8181/"
            val vm = VmService.connect(url)
            try {
                println("protocol ${vm.getVersion()}")
                val isolate = vm.mainIsolate()
                println("main isolate ${isolate.id} (${isolate.name})")

                val root = vm.getIsolate(isolate.id).rootLib
                if (root != null) {
                    when (val result = vm.evaluate(isolate.id, root.id, "1 + 2")) {
                        is EvalResult.Instance -> println("1 + 2 = ${result.value.valueAsString}")
                        is EvalResult.Error -> println("eval error: ${result.value.message}")
                    }
                }

                val report = vm.reloadSources(isolate.id)
                println("reload ok: ${report.success}")

                val logs = vm.subscribe(StreamId.Logging)
                withTimeoutOrNull(2_000) {
                    logs.take(5).collect { println("event ${it.event.kind}") }
                }
            } finally {
                vm.close()
            }
        }
    }
}
