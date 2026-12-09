package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** `@Object`: the lowest common denominator of every reference. */
@Serializable
data class ObjectRef(
    val id: String,
    val fixedId: Boolean? = null,
)

// ---- Library ---------------------------------------------------------------

@Serializable
data class LibraryRef(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    val uri: String,
)

@Serializable
data class LibraryDependency(
    @SerialName("isImport") val isImport: Boolean,
    @SerialName("isDeferred") val isDeferred: Boolean,
    val prefix: String = "",
    val target: LibraryRef,
    val shows: List<String> = emptyList(),
    val hides: List<String> = emptyList(),
)

@Serializable
data class Library(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    val uri: String,
    val debuggable: Boolean = false,
    val dependencies: List<LibraryDependency> = emptyList(),
    val scripts: List<ScriptRef> = emptyList(),
    val variables: List<FieldRef> = emptyList(),
    val functions: List<FuncRef> = emptyList(),
    val classes: List<ClassRef> = emptyList(),
)

// ---- Script ----------------------------------------------------------------

@Serializable
data class ScriptRef(
    val id: String,
    val fixedId: Boolean? = null,
    val uri: String,
)

@Serializable
data class Script(
    val id: String,
    val fixedId: Boolean? = null,
    val uri: String,
    @Serializable(with = LibraryRefOrNullSerializer::class)
    val library: LibraryRef? = null,
    val lineOffset: Long? = null,
    val columnOffset: Long? = null,
    val source: String? = null,
    /** `[line, tokenPos, column, tokenPos, column, …]` rows. */
    val tokenPosTable: List<List<Long>>? = null,
)

@Serializable
data class ScriptList(val scripts: List<ScriptRef>)

// ---- Class -----------------------------------------------------------------

@Serializable
data class ClassRef(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
)

@Serializable
data class Class(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    val location: SourceLocation? = null,
    @Serializable(with = LibraryRefOrNullSerializer::class)
    val library: LibraryRef? = null,
    val typeParameters: List<InstanceRef> = emptyList(),
    val error: ErrorRef? = null,
    @SerialName("abstract") val isAbstract: Boolean = false,
    @SerialName("const") val isConst: Boolean = false,
    val isSealed: Boolean = false,
    val isMixinClass: Boolean = false,
    val isBaseClass: Boolean = false,
    val isInterfaceClass: Boolean = false,
    val isFinal: Boolean = false,
    val traceAllocations: Boolean = false,
    @SerialName("super") val superClass: ClassRef? = null,
    val superType: InstanceRef? = null,
    val interfaces: List<InstanceRef> = emptyList(),
    val mixin: InstanceRef? = null,
    val fields: List<FieldRef> = emptyList(),
    val functions: List<FuncRef> = emptyList(),
    val subclasses: List<ClassRef> = emptyList(),
    val ffiLayout: FfiStructLayout? = null,
)

@Serializable
data class FfiStructField(
    val name: String,
    val nativeType: String,
    val offset: Long,
    val size: Long,
    val length: Long? = null,
    val arrayElementType: String? = null,
    val kind: String? = null,
    val fields: List<FfiStructField>? = null,
)

@Serializable
data class FfiStructLayout(
    val size: Long,
    val kind: String,
    val fields: List<FfiStructField>,
)

// ---- Function --------------------------------------------------------------

/** `@Function` (named `FuncRef` to avoid confusion with Kotlin's `Function` family). */
@Serializable
data class FuncRef(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    /** `@Library | @Class | @Function`; kept as raw JSON, inspect its `type`. */
    val owner: JsonElement? = null,
    @SerialName("static") val isStatic: Boolean = false,
    @SerialName("const") val isConst: Boolean = false,
    val implicit: Boolean = false,
    @SerialName("abstract") val isAbstract: Boolean = false,
    val isGetter: Boolean = false,
    val isSetter: Boolean = false,
    val location: SourceLocation? = null,
)

/** `Function` (`getObject` on a function): a [FuncRef] plus signature and code. */
@Serializable(with = FunctionSerializer::class)
data class Function(
    val ref: FuncRef,
    val signature: InstanceRef? = null,
    val code: CodeRef? = null,
)

// ---- Field -----------------------------------------------------------------

@Serializable
data class FieldRef(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    val owner: ObjectRef? = null,
    val declaredType: InstanceRef? = null,
    @SerialName("const") val isConst: Boolean = false,
    @SerialName("final") val isFinal: Boolean = false,
    @SerialName("static") val isStatic: Boolean = false,
    val location: SourceLocation? = null,
)

/** `Field`: a [FieldRef] plus its static value. */
@Serializable(with = FieldSerializer::class)
data class Field(
    val ref: FieldRef,
    val staticValue: ValueRef? = null,
)

// ---- Code / Context --------------------------------------------------------

@Serializable
data class CodeRef(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    val kind: CodeKind? = null,
    /** `@Function | NativeFunction`. */
    val function: JsonElement? = null,
)

typealias Code = CodeRef

@Serializable
data class ContextRef(
    val id: String,
    val fixedId: Boolean? = null,
    val length: Long = 0,
)

@Serializable
data class ContextElement(val value: ValueRef)

@Serializable
data class Context(
    val id: String,
    val fixedId: Boolean? = null,
    val length: Long = 0,
    val parent: ContextRef? = null,
    val variables: List<ContextElement> = emptyList(),
)

// ---- Error -----------------------------------------------------------------

/** `@Error`. */
@Serializable
data class ErrorRef(
    val id: String = "",
    val fixedId: Boolean? = null,
    val kind: ErrorKind,
    val message: String = "",
)

/** `Error` (a VM-side error object, not this library's [io.github.mdddj.dartvmservice.VmServiceException]). */
@Serializable
data class ErrorObject(
    /** Empty for errors returned inline (e.g. by `setFlag`). */
    val id: String = "",
    val fixedId: Boolean? = null,
    /** Absent for errors returned inline (e.g. by `setFlag`). */
    val kind: ErrorKind? = null,
    val message: String = "",
    val exception: InstanceRef? = null,
    val stacktrace: InstanceRef? = null,
)

// ---- TypeArguments ---------------------------------------------------------

@Serializable
data class TypeArgumentsRef(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
)

@Serializable
data class TypeArguments(
    val id: String,
    val fixedId: Boolean? = null,
    val name: String = "",
    val types: List<InstanceRef> = emptyList(),
)
