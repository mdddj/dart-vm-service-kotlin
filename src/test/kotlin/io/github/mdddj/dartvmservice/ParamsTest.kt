package io.github.mdddj.dartvmservice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ParamsTest {

    @Test
    fun omitsAbsentOptionals() {
        val params = Params().with("isolateId", "isolates/1").opt("limit", null as Long?)
        assertEquals(
            JsonObject(mapOf("isolateId" to JsonPrimitive("isolates/1"))),
            params.toJson(),
        )
    }

    @Test
    fun includesLists() {
        val params = Params().with("reports", listOf("Coverage", "BranchCoverage"))
        assertEquals(
            JsonObject(
                mapOf(
                    "reports" to JsonArray(listOf(JsonPrimitive("Coverage"), JsonPrimitive("BranchCoverage"))),
                ),
            ),
            params.toJson(),
        )
    }
}
