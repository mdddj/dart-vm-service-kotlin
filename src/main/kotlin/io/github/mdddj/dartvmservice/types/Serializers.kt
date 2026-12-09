package io.github.mdddj.dartvmservice.types

import io.github.mdddj.dartvmservice.VmJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Decodes `T | null | <Null instance>` onto `T?`, following the reference crate's
 * `de_opt_ref`: an `@Instance` of kind `Null` is treated as absent.
 */
internal class NullableRefSerializer<T : Any>(
    private val delegate: KSerializer<T>,
) : KSerializer<T?> {
    override val descriptor: SerialDescriptor = delegate.descriptor.nullable

    override fun serialize(encoder: Encoder, value: T?) {
        if (value == null) encoder.encodeNull()
        else encoder.encodeSerializableValue(delegate, value)
    }

    override fun deserialize(decoder: Decoder): T? {
        val input = decoder as? JsonDecoder
            ?: throw SerializationException("NullableRefSerializer needs a Json decoder")
        val element = input.decodeJsonElement()
        if (element.isNullReference()) return null
        return input.json.decodeFromJsonElement(delegate, element)
    }
}

internal object LibraryRefOrNullSerializer : KSerializer<LibraryRef?> by
    NullableRefSerializer(LibraryRef.serializer())

// ---- Polymorphic (untagged) answers ----------------------------------------

/**
 * Decodes `@Instance | @TypeArguments | Sentinel`, dispatching on the `type`
 * property, and re-emits the payload without a wrapper.
 */
internal object ValueRefSerializer : KSerializer<ValueRef> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ValueRef")

    override fun serialize(encoder: Encoder, value: ValueRef) {
        when (value) {
            is ValueRef.Instance -> encoder.encodeSerializableValue(InstanceRef.serializer(), value.value)
            is ValueRef.TypeArguments -> encoder.encodeSerializableValue(TypeArgumentsRef.serializer(), value.value)
            is ValueRef.SentinelValue -> encoder.encodeSerializableValue(Sentinel.serializer(), value.sentinel)
            is ValueRef.Other -> encoder.encodeSerializableValue(JsonElement.serializer(), value.value)
        }
    }

    override fun deserialize(decoder: Decoder): ValueRef {
        val input = requireJson(decoder, "ValueRef")
        val element = input.decodeJsonElement()
        return when (element.typeName()) {
            "Instance", "Null" -> ValueRef.Instance(input.json.decodeFromJsonElement(InstanceRef.serializer(), element))
            "TypeArguments" -> ValueRef.TypeArguments(input.json.decodeFromJsonElement(TypeArgumentsRef.serializer(), element))
            "Sentinel" -> ValueRef.SentinelValue(input.json.decodeFromJsonElement(Sentinel.serializer(), element))
            else -> ValueRef.Other(element)
        }
    }
}

/** Decodes `@Instance | @Error` for `evaluate` / `invoke` outcomes. */
internal object EvalResultSerializer : KSerializer<EvalResult> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("EvalResult")

    override fun serialize(encoder: Encoder, value: EvalResult) {
        when (value) {
            is EvalResult.Instance -> encoder.encodeSerializableValue(InstanceRef.serializer(), value.value)
            is EvalResult.Error -> encoder.encodeSerializableValue(ErrorRef.serializer(), value.value)
        }
    }

    override fun deserialize(decoder: Decoder): EvalResult {
        val input = requireJson(decoder, "EvalResult")
        val element = input.decodeJsonElement()
        return when (element.typeName()) {
            "Instance", "Null" -> EvalResult.Instance(input.json.decodeFromJsonElement(InstanceRef.serializer(), element))
            "Error" -> EvalResult.Error(input.json.decodeFromJsonElement(ErrorRef.serializer(), element))
            else -> throw SerializationException("unexpected eval result type `${element.typeName()}`")
        }
    }
}

/** Decodes the `getObject` union `@Breakpoint | @Class | … | Sentinel`. */
internal object ObjSerializer : KSerializer<Obj> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Obj")

    override fun serialize(encoder: Encoder, value: Obj) {
        when (value) {
            is Obj.Breakpoint -> encoder.encodeSerializableValue(Breakpoint.serializer(), value.value)
            is Obj.Class -> encoder.encodeSerializableValue(Class.serializer(), value.value)
            is Obj.Code -> encoder.encodeSerializableValue(CodeRef.serializer(), value.value)
            is Obj.Context -> encoder.encodeSerializableValue(Context.serializer(), value.value)
            is Obj.Error -> encoder.encodeSerializableValue(ErrorObject.serializer(), value.value)
            is Obj.Field -> encoder.encodeSerializableValue(Field.serializer(), value.value)
            is Obj.Function -> encoder.encodeSerializableValue(Function.serializer(), value.value)
            is Obj.Instance -> encoder.encodeSerializableValue(Instance.serializer(), value.value)
            is Obj.Library -> encoder.encodeSerializableValue(Library.serializer(), value.value)
            is Obj.Script -> encoder.encodeSerializableValue(Script.serializer(), value.value)
            is Obj.TypeArguments -> encoder.encodeSerializableValue(TypeArguments.serializer(), value.value)
            is Obj.Other -> encoder.encodeSerializableValue(JsonElement.serializer(), value.value)
        }
    }

    override fun deserialize(decoder: Decoder): Obj {
        val input = requireJson(decoder, "Obj")
        val element = input.decodeJsonElement()
        val json = input.json
        return when (element.typeName()) {
            "Breakpoint" -> Obj.Breakpoint(json.decodeFromJsonElement(Breakpoint.serializer(), element))
            "Class" -> Obj.Class(json.decodeFromJsonElement(Class.serializer(), element))
            "Code" -> Obj.Code(json.decodeFromJsonElement(CodeRef.serializer(), element))
            "Context" -> Obj.Context(json.decodeFromJsonElement(Context.serializer(), element))
            "Error" -> Obj.Error(json.decodeFromJsonElement(ErrorObject.serializer(), element))
            "Field" -> Obj.Field(json.decodeFromJsonElement(Field.serializer(), element))
            "Function" -> Obj.Function(json.decodeFromJsonElement(Function.serializer(), element))
            "Instance", "Null" -> Obj.Instance(json.decodeFromJsonElement(Instance.serializer(), element))
            "Library" -> Obj.Library(json.decodeFromJsonElement(Library.serializer(), element))
            "Script" -> Obj.Script(json.decodeFromJsonElement(Script.serializer(), element))
            "TypeArguments" -> Obj.TypeArguments(json.decodeFromJsonElement(TypeArguments.serializer(), element))
            else -> Obj.Other(element)
        }
    }
}

/** Decodes either flavour of breakpoint location. */
internal object BreakpointLocationSerializer : KSerializer<BreakpointLocation> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BreakpointLocation")

    override fun serialize(encoder: Encoder, value: BreakpointLocation) {
        when (value) {
            is BreakpointLocation.Resolved -> encoder.encodeSerializableValue(SourceLocation.serializer(), value.location)
            is BreakpointLocation.Unresolved ->
                encoder.encodeSerializableValue(UnresolvedSourceLocation.serializer(), value.location)
        }
    }

    override fun deserialize(decoder: Decoder): BreakpointLocation {
        val input = requireJson(decoder, "BreakpointLocation")
        val element = input.decodeJsonElement()
        return if (element.typeName() == "UnresolvedSourceLocation") {
            BreakpointLocation.Unresolved(input.json.decodeFromJsonElement(UnresolvedSourceLocation.serializer(), element))
        } else {
            BreakpointLocation.Resolved(input.json.decodeFromJsonElement(SourceLocation.serializer(), element))
        }
    }
}

// ---- Flattened ("inherits") objects -----------------------------------------

@kotlinx.serialization.Serializable
internal data class InstanceExtras(
    val offset: Long? = null,
    val count: Long? = null,
    val fields: List<BoundField>? = null,
    val elements: List<ValueRef>? = null,
    val associations: List<MapAssociation>? = null,
    val bytes: String? = null,
    val mirrorReferent: ObjectRef? = null,
    val isCaseSensitive: Boolean? = null,
    val isMultiLine: Boolean? = null,
    val propertyKey: ObjectRef? = null,
    val propertyValue: ObjectRef? = null,
    val target: ObjectRef? = null,
    val typeArguments: TypeArgumentsRef? = null,
    val parameterIndex: Long? = null,
    val targetType: InstanceRef? = null,
    val bound: InstanceRef? = null,
    val callback: InstanceRef? = null,
    val callbackAddress: InstanceRef? = null,
    val allEntries: InstanceRef? = null,
    val value: InstanceRef? = null,
    val token: InstanceRef? = null,
    val detach: InstanceRef? = null,
)

internal object InstanceSerializer : KSerializer<Instance> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Instance")

    override fun serialize(encoder: Encoder, value: Instance) {
        val json = (encoder as? JsonEncoder)?.json ?: VmJson
        val ref = json.encodeToJsonElement(InstanceRef.serializer(), value.ref).jsonObject
        val extras = json.encodeToJsonElement(
            InstanceExtras.serializer(),
            InstanceExtras(
                offset = value.offset, count = value.count, fields = value.fields, elements = value.elements,
                associations = value.associations, bytes = value.bytes, mirrorReferent = value.mirrorReferent,
                isCaseSensitive = value.isCaseSensitive, isMultiLine = value.isMultiLine,
                propertyKey = value.propertyKey, propertyValue = value.propertyValue, target = value.target,
                typeArguments = value.typeArguments, parameterIndex = value.parameterIndex,
                targetType = value.targetType, bound = value.bound, callback = value.callback,
                callbackAddress = value.callbackAddress, allEntries = value.allEntries, value = value.value,
                token = value.token, detach = value.detach,
            ),
        ).jsonObject
        encoder.encodeSerializableValue(JsonObject.serializer(), JsonObject(ref + extras))
    }

    override fun deserialize(decoder: Decoder): Instance {
        val input = requireJson(decoder, "Instance")
        val element = input.decodeJsonElement()
        val json = input.json
        val ref = json.decodeFromJsonElement(InstanceRef.serializer(), element)
        val e = json.decodeFromJsonElement(InstanceExtras.serializer(), element)
        return Instance(
            ref = ref, offset = e.offset, count = e.count, fields = e.fields, elements = e.elements,
            associations = e.associations, bytes = e.bytes, mirrorReferent = e.mirrorReferent,
            isCaseSensitive = e.isCaseSensitive, isMultiLine = e.isMultiLine, propertyKey = e.propertyKey,
            propertyValue = e.propertyValue, target = e.target, typeArguments = e.typeArguments,
            parameterIndex = e.parameterIndex, targetType = e.targetType, bound = e.bound,
            callback = e.callback, callbackAddress = e.callbackAddress, allEntries = e.allEntries,
            value = e.value, token = e.token, detach = e.detach,
        )
    }
}

@kotlinx.serialization.Serializable
internal data class FunctionExtras(
    val signature: InstanceRef? = null,
    val code: CodeRef? = null,
)

internal object FunctionSerializer : KSerializer<Function> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Function")

    override fun serialize(encoder: Encoder, value: Function) {
        val json = (encoder as? JsonEncoder)?.json ?: VmJson
        val ref = json.encodeToJsonElement(FuncRef.serializer(), value.ref).jsonObject
        val extras = json.encodeToJsonElement(
            FunctionExtras.serializer(), FunctionExtras(value.signature, value.code),
        ).jsonObject
        encoder.encodeSerializableValue(JsonObject.serializer(), JsonObject(ref + extras))
    }

    override fun deserialize(decoder: Decoder): Function {
        val input = requireJson(decoder, "Function")
        val element = input.decodeJsonElement()
        val json = input.json
        val ref = json.decodeFromJsonElement(FuncRef.serializer(), element)
        val e = json.decodeFromJsonElement(FunctionExtras.serializer(), element)
        return Function(ref, e.signature, e.code)
    }
}

@kotlinx.serialization.Serializable
internal data class FieldExtras(
    val staticValue: ValueRef? = null,
)

internal object FieldSerializer : KSerializer<Field> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Field")

    override fun serialize(encoder: Encoder, value: Field) {
        val json = (encoder as? JsonEncoder)?.json ?: VmJson
        val ref = json.encodeToJsonElement(FieldRef.serializer(), value.ref).jsonObject
        val extras = json.encodeToJsonElement(FieldExtras.serializer(), FieldExtras(value.staticValue)).jsonObject
        encoder.encodeSerializableValue(JsonObject.serializer(), JsonObject(ref + extras))
    }

    override fun deserialize(decoder: Decoder): Field {
        val input = requireJson(decoder, "Field")
        val element = input.decodeJsonElement()
        val json = input.json
        val ref = json.decodeFromJsonElement(FieldRef.serializer(), element)
        val e = json.decodeFromJsonElement(FieldExtras.serializer(), element)
        return Field(ref, e.staticValue)
    }
}

@kotlinx.serialization.Serializable
internal data class HttpBodyExtras(
    val requestBody: List<Int> = emptyList(),
    val responseBody: List<Int> = emptyList(),
)

internal object HttpProfileRequestSerializer : KSerializer<HttpProfileRequest> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("HttpProfileRequest")

    override fun serialize(encoder: Encoder, value: HttpProfileRequest) {
        val json = (encoder as? JsonEncoder)?.json ?: VmJson
        val summary = json.encodeToJsonElement(HttpProfileRequestSummary.serializer(), value.summary).jsonObject
        val extras = json.encodeToJsonElement(
            HttpBodyExtras.serializer(), HttpBodyExtras(value.requestBody, value.responseBody),
        ).jsonObject
        encoder.encodeSerializableValue(JsonObject.serializer(), JsonObject(summary + extras))
    }

    override fun deserialize(decoder: Decoder): HttpProfileRequest {
        val input = requireJson(decoder, "HttpProfileRequest")
        val element = input.decodeJsonElement()
        val json = input.json
        val summary = json.decodeFromJsonElement(HttpProfileRequestSummary.serializer(), element)
        val e = json.decodeFromJsonElement(HttpBodyExtras.serializer(), element)
        return HttpProfileRequest(summary, e.requestBody, e.responseBody)
    }
}

internal object ReloadReportSerializer : KSerializer<ReloadReport> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ReloadReport")

    override fun serialize(encoder: Encoder, value: ReloadReport) {
        val obj = buildJsonObject {
            put("success", JsonPrimitive(value.success))
            value.details.forEach { (k, v) -> put(k, v) }
        }
        encoder.encodeSerializableValue(JsonObject.serializer(), obj)
    }

    override fun deserialize(decoder: Decoder): ReloadReport {
        val input = requireJson(decoder, "ReloadReport")
        val element = input.decodeJsonElement()
        val obj = element.jsonObject
        val success = (obj["success"] as? JsonPrimitive)?.booleanOrNull ?: false
        val details = JsonObject(obj.filterKeys { it != "success" })
        return ReloadReport(success, details)
    }
}

private fun requireJson(decoder: Decoder, what: String): JsonDecoder =
    decoder as? JsonDecoder
        ?: throw SerializationException("$what needs a Json decoder, got ${decoder::class.simpleName}")
