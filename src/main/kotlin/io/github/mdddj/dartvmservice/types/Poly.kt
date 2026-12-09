package io.github.mdddj.dartvmservice.types

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * `@Instance | @TypeArguments | Sentinel`: the value slot of variables, fields,
 * list elements, map entries …
 */
@Serializable(with = ValueRefSerializer::class)
sealed interface ValueRef {
    data class Instance(val value: InstanceRef) : ValueRef
    data class TypeArguments(val value: TypeArgumentsRef) : ValueRef
    data class SentinelValue(val sentinel: Sentinel) : ValueRef

    /** Anything this library does not model (kept verbatim). */
    data class Other(val value: JsonElement) : ValueRef

    /** The instance if this is one. */
    val asInstance: InstanceRef? get() = (this as? Instance)?.value
}

/**
 * Outcome of `evaluate`, `evaluateInFrame` and `invoke` (`Sentinel` becomes
 * [io.github.mdddj.dartvmservice.VmServiceException.Sentinel]).
 */
@Serializable(with = EvalResultSerializer::class)
sealed interface EvalResult {
    /** The expression evaluated to this instance. */
    data class Instance(val value: InstanceRef) : EvalResult

    /** A runtime error happened while evaluating. */
    data class Error(val value: ErrorRef) : EvalResult

    /** The instance if successful, otherwise `null`. */
    val asInstance: InstanceRef? get() = (this as? Instance)?.value
}

/** Result of `getObject`. */
@Serializable(with = ObjSerializer::class)
sealed interface Obj {
    data class Breakpoint(val value: io.github.mdddj.dartvmservice.types.Breakpoint) : Obj
    data class Class(val value: io.github.mdddj.dartvmservice.types.Class) : Obj
    data class Code(val value: CodeRef) : Obj
    data class Context(val value: io.github.mdddj.dartvmservice.types.Context) : Obj
    data class Error(val value: ErrorObject) : Obj
    data class Field(val value: io.github.mdddj.dartvmservice.types.Field) : Obj
    data class Function(val value: io.github.mdddj.dartvmservice.types.Function) : Obj
    data class Instance(val value: io.github.mdddj.dartvmservice.types.Instance) : Obj
    data class Library(val value: io.github.mdddj.dartvmservice.types.Library) : Obj
    data class Script(val value: io.github.mdddj.dartvmservice.types.Script) : Obj
    data class TypeArguments(val value: io.github.mdddj.dartvmservice.types.TypeArguments) : Obj

    /** A type this library does not model (kept verbatim). */
    data class Other(val value: JsonElement) : Obj
}
