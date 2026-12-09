package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** `@Instance`. */
@Serializable
data class InstanceRef(
    val id: String,
    val fixedId: Boolean? = null,
    val kind: InstanceKind,
    val identityHashCode: Long? = null,
    /** Absent on a few synthetic instances (e.g. `Null` in some VM versions). */
    val `class`: ClassRef? = null,
    val valueAsString: String? = null,
    val valueAsStringIsTruncated: Boolean? = null,
    /** Length of a String, List, Map, Set, Record or typed-data instance. */
    val length: Long? = null,
    val name: String? = null,
    val typeClass: ClassRef? = null,
    val parameterizedClass: ClassRef? = null,
    val returnType: InstanceRef? = null,
    val parameters: List<Parameter>? = null,
    val typeParameters: List<InstanceRef>? = null,
    val pattern: InstanceRef? = null,
    val closureFunction: FuncRef? = null,
    val closureContext: ContextRef? = null,
    val closureReceiver: InstanceRef? = null,
    val portId: Long? = null,
    val allocationLocation: InstanceRef? = null,
    val debugName: String? = null,
    val label: String? = null,
) {
    /** Human readable value for primitives (`valueAsString`), if the VM supplied it. */
    val display: String? get() = valueAsString
}

/** Function-type parameter. */
@Serializable
data class Parameter(
    val parameterType: InstanceRef,
    val fixed: Boolean = false,
    val name: String? = null,
    val required: Boolean? = null,
)

/** Field of an instance (or record position). */
@Serializable
data class BoundField(
    val decl: FieldRef? = null,
    /** Field name, or position (integer) for record fields. */
    val name: JsonElement,
    val value: ValueRef,
)

@Serializable
data class MapAssociation(
    val key: ValueRef,
    val value: ValueRef,
)

/**
 * `Instance` (`getObject` on an instance): an [InstanceRef] plus the instance's
 * own payload. Decoded/encoded by [InstanceSerializer] because the protocol
 * flattens the reference fields into the instance object.
 */
@Serializable(with = InstanceSerializer::class)
data class Instance(
    val ref: InstanceRef,
    val offset: Long? = null,
    val count: Long? = null,
    val fields: List<BoundField>? = null,
    val elements: List<ValueRef>? = null,
    val associations: List<MapAssociation>? = null,
    /** Base64 encoded bytes of a typed data instance. */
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
) {
    /** Decodes [bytes] (typed data) from base64. */
    fun decodedBytes(): ByteArray? = decodeBase64(bytes)
}
