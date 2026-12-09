package io.github.mdddj.dartvmservice.examples

import io.github.mdddj.dartvmservice.*
import kotlinx.coroutines.runBlocking

object Inspect {
    @JvmStatic
    fun main(args: Array<String>) {
        runBlocking {
            val url = args.firstOrNull() ?: System.getenv("VM_SERVICE_URL") ?: "http://127.0.0.1:8181/"
            VmService.connect(url).use { vm ->
                val vmInfo = vm.getVm()
                println("VM ${vmInfo.name} ${vmInfo.version} on ${vmInfo.operatingSystem}")

                val isolate = vm.mainIsolate()
                val classes = vm.getClassList(isolate.id)
                println("${classes.classes.size} classes; first ten:")
                classes.classes.take(10).forEach { println("  ${it.name} (${it.id})") }

                val root = vm.getIsolate(isolate.id).rootLib
                if (root != null) {
                    val library = vm.getLibrary(isolate.id, root.id)
                    println("root library ${library.uri}: ${library.classes.size} classes, ${library.functions.size} functions")
                }
            }
        }
    }
}
