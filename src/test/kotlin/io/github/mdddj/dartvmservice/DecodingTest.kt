package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.Class
import io.github.mdddj.dartvmservice.types.EvalResult
import io.github.mdddj.dartvmservice.types.Event
import io.github.mdddj.dartvmservice.types.EventKind
import io.github.mdddj.dartvmservice.types.Instance
import io.github.mdddj.dartvmservice.types.InstanceKind
import io.github.mdddj.dartvmservice.types.Obj
import io.github.mdddj.dartvmservice.types.ReloadReport
import io.github.mdddj.dartvmservice.types.SentinelKind
import io.github.mdddj.dartvmservice.types.Sentinel
import io.github.mdddj.dartvmservice.types.TimelineStream
import io.github.mdddj.dartvmservice.types.ValueRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class DecodingTest {

    // ---- reference-ish objects and the Null-instance quirk ----

    @Test
    fun missingLibraryIsNoneForBothWireForms() {
        val withNullInstance = """
            {
              "id": "classes/5",
              "name": "Class",
              "library": {
                "_vmType": "null",
                "type": "@Instance",
                "kind": "Null",
                "fixedId": true,
                "id": "objects/null",
                "valueAsString": "null"
              }
            }
        """.trimIndent()
        assertNull(VmJson.decodeFromString(Class.serializer(), withNullInstance).library)

        val withNull = """{ "id": "classes/5", "name": "Class", "library": null }"""
        assertNull(VmJson.decodeFromString(Class.serializer(), withNull).library)
    }

    @Test
    fun aRealLibraryRefStillDecodes() {
        val json = """
            {
              "id": "classes/173",
              "name": "Null",
              "library": {
                "type": "@Library",
                "id": "libraries/@0150898",
                "name": "dart.core",
                "uri": "dart:core",
                "fixedId": true
              }
            }
        """.trimIndent()
        val library = VmJson.decodeFromString(Class.serializer(), json).library
        assertEquals("dart:core", library?.uri)
        assertEquals("dart.core", library?.name)
    }

    // ---- open enums ----

    @Test
    fun unknownEventKindsDoNotBreakDecoding() {
        val event = VmJson.decodeFromString(Event.serializer(), """{"kind":"SomeFutureEvent"}""")
        assertEquals(EventKind.Unknown, event.kind)
    }

    @Test
    fun knownEventKindsKeepTheirWireName() {
        val event = VmJson.decodeFromString(Event.serializer(), """{"kind":"PauseBreakpoint"}""")
        assertEquals(EventKind.PauseBreakpoint, event.kind)
        assertTrue(event.kind.isPause)
    }

    @Test
    fun sentinelKindDecodes() {
        val sentinel: Sentinel =
            VmJson.decodeFromString(Sentinel.serializer(), """{"kind":"Expired","valueAsString":""}""")
        assertEquals(SentinelKind.Expired, sentinel.kind)
    }

    // ---- polymorphic answers ----

    @Test
    fun valueRefDispatchesOnTheTypeTag() {
        val instance = VmJson.decodeFromString(
            ValueRef.serializer(),
            """{"type":"@Instance","id":"objects/3","kind":"Int","valueAsString":"7"}""",
        )
        val asInstance = assertIs<ValueRef.Instance>(instance)
        assertEquals(InstanceKind.Int, asInstance.value.kind)
        assertEquals("7", asInstance.value.valueAsString)

        val sentinel = VmJson.decodeFromString(
            ValueRef.serializer(),
            """{"type":"Sentinel","kind":"Collected","valueAsString":"<collected>"}""",
        )
        assertEquals(SentinelKind.Collected, assertIs<ValueRef.SentinelValue>(sentinel).sentinel.kind)
    }

    @Test
    fun objDispatchesOnTheTypeTag() {
        val obj = VmJson.decodeFromString(
            Obj.serializer(),
            """{"type":"@Class","id":"classes/1","name":"Foo"}""",
        )
        assertEquals("Foo", assertIs<Obj.Class>(obj).value.name)

        val unknown = VmJson.decodeFromString(Obj.serializer(), """{"type":"@Widget","id":"x"}""")
        assertIs<Obj.Other>(unknown)
    }

    @Test
    fun evalResultDispatchesOnTheTypeTag() {
        val ok = VmJson.decodeFromString(
            EvalResult.serializer(),
            """{"type":"@Instance","id":"objects/1","kind":"Int","valueAsString":"3"}""",
        )
        assertEquals("3", assertIs<EvalResult.Instance>(ok).value.valueAsString)

        val error = VmJson.decodeFromString(
            EvalResult.serializer(),
            """{"type":"Error","kind":"UnhandledException","message":"boom"}""",
        )
        assertEquals("boom", assertIs<EvalResult.Error>(error).value.message)
    }

    // ---- flattened objects ----

    @Test
    fun instanceFlattensItsInstanceRefFields() {
        val json = """
            {
              "type": "@Instance",
              "id": "objects/1",
              "kind": "PlainInstance",
              "class": { "type": "@Class", "id": "classes/1", "name": "Foo" },
              "offset": 0,
              "count": 1,
              "fields": [
                {
                  "name": "x",
                  "value": { "type": "@Instance", "id": "objects/2", "kind": "Int", "valueAsString": "42" }
                }
              ]
            }
        """.trimIndent()
        val instance = VmJson.decodeFromString(Instance.serializer(), json)
        assertEquals("objects/1", instance.ref.id)
        assertEquals(InstanceKind.PlainInstance, instance.ref.kind)
        assertEquals("Foo", instance.ref.`class`?.name)
        assertEquals(0L, instance.offset)
        assertEquals(1L, instance.count)
        val field = instance.fields?.single()
        assertEquals(JsonPrimitive("x"), field?.name)
        assertEquals("42", assertIs<ValueRef.Instance>(field?.value).value.valueAsString)
    }

    // ---- reload report ----

    @Test
    fun reloadReportKeepsExtraDetails() {
        val report = VmJson.decodeFromString(
            ReloadReport.serializer(),
            """{"success":true,"notices":[],"dead":[]}""",
        )
        assertTrue(report.success)
        assertTrue(report.details.containsKey("notices"))
        assertTrue(!report.details.containsKey("success"))
    }

    @Test
    fun reloadReportRoundTrips() {
        val report = ReloadReport(
            success = true,
            details = JsonObject(mapOf("notices" to JsonPrimitive("hi"))),
        )
        val encoded = VmJson.encodeToString(ReloadReport.serializer(), report)
        assertEquals(report, VmJson.decodeFromString(ReloadReport.serializer(), encoded))
    }

    // ---- timeline ----

    @Test
    fun timelineFlagsExposeTypedStreams() {
        val flags = VmJson.decodeFromString(
            io.github.mdddj.dartvmservice.types.TimelineFlags.serializer(),
            """{"recorderName":"Dart","availableStreams":["Dart","GC","Future"],"recordedStreams":["Dart"]}""",
        )
        assertEquals(
            listOf(TimelineStream.Dart, TimelineStream.Gc, TimelineStream.Other("Future")),
            flags.available(),
        )
        assertEquals(listOf(TimelineStream.Dart), flags.recorded())
    }
}
