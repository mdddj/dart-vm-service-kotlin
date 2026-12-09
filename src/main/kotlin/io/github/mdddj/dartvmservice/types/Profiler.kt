package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ClassHeapStats(
    @SerialName("class") val klass: ClassRef,
    val accumulatedSize: Long,
    val bytesCurrent: Long,
    val instancesAccumulated: Long,
    val instancesCurrent: Long,
)

@Serializable
data class AllocationProfile(
    val members: List<ClassHeapStats>,
    val memoryUsage: MemoryUsage,
    val dateLastAccumulatorReset: Long? = null,
    val dateLastServiceGc: Long? = null,
)

@Serializable
data class ClassList(val classes: List<ClassRef>)

@Serializable
data class CpuSample(
    val tid: Long,
    val timestamp: Long,
    val vmTag: String? = null,
    val userTag: String? = null,
    val truncated: Boolean? = null,
    /** Indices into the enclosing `functions` table, leaf first. */
    val stack: List<Long>,
    val identityHashCode: Long? = null,
    val classId: Long? = null,
)

@Serializable
data class ProfileFunction(
    val kind: String,
    val inclusiveTicks: Long,
    val exclusiveTicks: Long,
    val resolvedUrl: String,
    /** `@Function | NativeFunction`. */
    val function: JsonElement,
)

@Serializable
data class CpuSamples(
    val samplePeriod: Long,
    val maxStackDepth: Long,
    val sampleCount: Long,
    val timeOriginMicros: Long,
    val timeExtentMicros: Long,
    val pid: Long,
    val functions: List<ProfileFunction>,
    val samples: List<CpuSample>,
)

/** Payload of the `CpuSamples` event (functions are plain objects here). */
@Serializable
data class CpuSamplesEvent(
    val samplePeriod: Long,
    val maxStackDepth: Long,
    val sampleCount: Long,
    val timeOriginMicros: Long,
    val timeExtentMicros: Long,
    val pid: Long,
    val functions: List<JsonElement>,
    val samples: List<CpuSample>,
)

/** `getPerfettoCpuSamples`; [samples] is base64 encoded Perfetto data. */
@Serializable
data class PerfettoCpuSamples(
    val samplePeriod: Long,
    val maxStackDepth: Long,
    val sampleCount: Long,
    val timeOriginMicros: Long,
    val timeExtentMicros: Long,
    val pid: Long,
    val samples: String,
)

@Serializable
data class InboundReference(
    val source: ObjectRef,
    val parentListIndex: Long? = null,
    /** `@Field | string | int`. */
    val parentField: JsonElement? = null,
)

@Serializable
data class InboundReferences(val references: List<InboundReference>)

@Serializable
data class RetainingObject(
    val value: ValueRef,
    val parentListIndex: Long? = null,
    val parentMapKey: ValueRef? = null,
    /** `string | int`. */
    val parentField: JsonElement? = null,
)

@Serializable
data class RetainingPath(
    val length: Long,
    val gcRootType: String,
    val elements: List<RetainingObject>,
)

@Serializable
data class InstanceSet(
    val totalCount: Long,
    val instances: List<ValueRef>,
)
