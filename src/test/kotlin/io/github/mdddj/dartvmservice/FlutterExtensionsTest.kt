package io.github.mdddj.dartvmservice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class FlutterExtensionsTest {

    @Test
    fun readsTogglesFromTheFrameworkAnswer() {
        val answer = buildJsonObject { put("enabled", "true") }
        val decoded = decodeExtensionResult(answer) as JsonObject
        assertTrue(asFlag(decoded["enabled"]))
    }

    @Test
    fun unwrapsSingleFieldDataAnswers() {
        val dump = buildJsonObject { put("data", "_ReusableRenderView#9b829\n │ debug mode enabled") }
        assertEquals(
            JsonPrimitive("_ReusableRenderView#9b829\n │ debug mode enabled"),
            decodeExtensionResult(dump),
        )
    }

    @Test
    fun keepsMultiFieldAnswersIntact() {
        val value = buildJsonObject {
            put("enabled", "true")
            put("data", "keep")
        }
        assertEquals(value, decodeExtensionResult(value))
    }

    @Test
    fun numbersArriveAsStrings() {
        assertEquals(2.0, asF64(buildJsonObject { put("timeDilation", "2.0") }, "timeDilation"))
        assertFailsWith<VmServiceException.Protocol> {
            asF64(buildJsonObject { }, "timeDilation")
        }
    }

    @Test
    fun errorObjectsBecomeVmErrors() {
        val error = buildJsonObject {
            put("type", "Error")
            put("kind", "UnhandledException")
            put("message", "boom")
        }
        assertFailsWith<VmServiceException.Vm> { decodeExtensionResult(error) }
    }
}
