package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.ErrorObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Flutter framework service extensions (`ext.flutter.*`).
 *
 * Three details differ from spec RPCs:
 *
 * * the response is **not** an `@`-typed object: the VM hoists the map the callback
 *   returned to the top level, so `debugPaint` answers `{"enabled":"false"}` and
 *   `debugDumpApp` answers `{"data":"<tree text>"}` (this file unwraps `data`);
 * * arguments and values are strings (`enabled=true`, `timeDilation=2.0`), never
 *   JSON numbers or booleans;
 * * a failing framework callback answers with a service-extension error rather than
 *   a spec error code, and the message is the callback's exception.
 */

/** Wire prefix of every Flutter framework service extension. */
const val FLUTTER_EXT_PREFIX: String = "ext.flutter."

/**
 * Boolean `ext.flutter.*` switches.
 *
 * [flutterToggle] reads one back, [setFlutterToggle] changes it. Several only
 * exist outside release builds.
 */
enum class FlutterToggle(val wire: String) {
    /** Draws the size and alignment of every render box (`debugPaintSizeEnabled`). */
    DebugPaint("debugPaint"),

    /** Draws baselines behind text (`debugPaintBaselinesEnabled`). */
    DebugPaintBaselinesEnabled("debugPaintBaselinesEnabled"),

    /** Repaints randomly coloured layers forever (`debugRepaintRainbowEnabled`). */
    RepaintRainbow("repaintRainbow"),

    /** Tints images that are drawn larger than their source (`debugInvertOversizedImages`). */
    InvertOversizedImages("invertOversizedImages"),

    /** Disables every clip layer, making overflow visible. */
    DebugDisableClipLayers("debugDisableClipLayers"),

    /** Disables physical shape layers. */
    DebugDisablePhysicalShapeLayers("debugDisablePhysicalShapeLayers"),

    /** Disables opacity layers. */
    DebugDisableOpacityLayers("debugDisableOpacityLayers"),

    /** Shows the performance overlay on top of the app (`showPerformanceOverlay`). */
    ShowPerformanceOverlay("showPerformanceOverlay"),

    /** Reports every widget build to the timeline (`debugProfileBuildsEnabled`). */
    ProfileWidgetBuilds("profileWidgetBuilds"),

    /** Same, limited to widgets whose build method the user wrote. */
    ProfileUserWidgetBuilds("profileUserWidgetBuilds"),

    /** Reports render object paints to the timeline (`debugProfilePaintsEnabled`). */
    ProfileRenderObjectPaints("profileRenderObjectPaints"),

    /** Reports render object layout to the timeline (`debugProfileLayoutsEnabled`). */
    ProfileRenderObjectLayouts("profileRenderObjectLayouts"),

    /** Reports platform channel traffic to the timeline (`debugProfilePlatformChannels`). */
    ProfilePlatformChannels("profilePlatformChannels"),

    /** Shows the debug banner in debug builds (`debugAllowBanner`). */
    DebugAllowBanner("debugAllowBanner"),
}

/** `ext.flutter.*` extensions that print a tree and return it as text. */
enum class FlutterDump(val wire: String) {
    /** Element tree with widget and element details (`debugDumpApp`). */
    App("debugDumpApp"),

    /** Focus tree (`debugDumpFocusTree`). */
    FocusTree("debugDumpFocusTree"),

    /** Render object tree (`debugDumpRenderTree`). */
    RenderTree("debugDumpRenderTree"),

    /** Layer tree (`debugDumpLayerTree`). */
    LayerTree("debugDumpLayerTree"),

    /** Semantics tree in traversal order. */
    SemanticsTree("debugDumpSemanticsTreeInTraversalOrder"),

    /** Semantics tree in inverse hit-test order. */
    SemanticsTreeInverseHitTestOrder("debugDumpSemanticsTreeInInverseHitTestOrder"),
}

/**
 * Whether the isolate hosts a Flutter app, i.e. registered any `ext.flutter.*`
 * extension (`getIsolate`, no RPC of its own).
 */
suspend fun VmService.isFlutter(isolateId: String): Boolean =
    getIsolate(isolateId).extensionRpcs.any { it.startsWith(FLUTTER_EXT_PREFIX) }

/** Every `ext.flutter.*` name the isolate registered, for extensions not wrapped here. */
suspend fun VmService.flutterExtensions(isolateId: String): List<String> =
    getIsolate(isolateId).extensionRpcs.filter { it.startsWith(FLUTTER_EXT_PREFIX) }

/**
 * Current state of a toggle (`ext.flutter.debugPaint` without `enabled`).
 */
suspend fun VmService.flutterToggle(isolateId: String, toggle: FlutterToggle): Boolean =
    asFlag(flutterExt(isolateId, toggle.wire).field("enabled"))

/**
 * Turns a toggle on or off (`ext.flutter.debugPaint` with `enabled`) and returns the
 * value the framework reports afterwards.
 */
suspend fun VmService.setFlutterToggle(
    isolateId: String,
    toggle: FlutterToggle,
    enabled: Boolean,
): Boolean = asFlag(flutterExt(isolateId, toggle.wire, mapOf("enabled" to enabled.toString())).field("enabled"))

/**
 * Prints a tree and returns the text the framework produced
 * (`ext.flutter.debugDumpApp` and friends).
 *
 * The text blocks the app while it is collected: a debug-mode widget tree of a
 * mid-sized app is 1-2 MB, a render tree of a deep one can exceed 5 MB.
 */
suspend fun VmService.dumpFlutter(isolateId: String, dump: FlutterDump): String {
    val data = flutterExt(isolateId, dump.wire)
    return when {
        data is JsonPrimitive && data.isString -> data.content
        data is JsonObject -> {
            val text = data["data"] as? JsonPrimitive
            if (text != null && text.isString) text.content
            else throw VmServiceException.Protocol(
                "$FLUTTER_EXT_PREFIX${dump.wire} answered ${data.keys}, expected a `data` string",
            )
        }
        else -> throw VmServiceException.Protocol(
            "$FLUTTER_EXT_PREFIX${dump.wire} answered ${data::class.simpleName} instead of the dump text",
        )
    }
}

/** Current animation speed factor of the isolate (`ext.flutter.timeDilation`). */
suspend fun VmService.timeDilation(isolateId: String): Double =
    asF64(flutterExt(isolateId, "timeDilation"), "timeDilation")

/**
 * Slows down or speeds up animations of the isolate (`ext.flutter.timeDilation` with
 * the factor) and returns the applied value.
 */
suspend fun VmService.setTimeDilation(isolateId: String, factor: Double): Double =
    asF64(flutterExt(isolateId, "timeDilation", mapOf("timeDilation" to factor.toString())), "timeDilation")

/**
 * Drops the framework's cache entry for an asset or font by URI
 * (`ext.flutter.evict`) - the only way to reload an asset without a restart.
 */
suspend fun VmService.evict(isolateId: String, uri: String) {
    flutterExt(isolateId, "evict", mapOf("value" to uri))
}

/**
 * Calls an `ext.flutter.*` extension this file does not wrap and returns the decoded
 * payload.
 */
suspend fun VmService.callFlutterExtension(
    isolateId: String,
    name: String,
    args: Map<String, String> = emptyMap(),
): JsonElement = flutterExt(isolateId, name.removePrefix(FLUTTER_EXT_PREFIX), args)

// ---- plumbing --------------------------------------------------------

private suspend fun VmService.flutterExt(
    isolateId: String,
    name: String,
    args: Map<String, String> = emptyMap(),
): JsonElement = decodeExtensionResult(callExtension(isolateId, "$FLUTTER_EXT_PREFIX$name", args))

/**
 * Unwraps a service-extension response: `Error` objects become
 * [VmServiceException.Vm], and a single-field `{"data": ...}` answer is reduced to
 * its value.
 */
internal fun decodeExtensionResult(value: JsonElement): JsonElement {
    val obj = value as? JsonObject
    val type = (obj?.get("type") as? JsonPrimitive)?.contentOrNull
    if (type == "Error") {
        throw VmServiceException.Vm(VmJson.decodeFromJsonElement(ErrorObject.serializer(), value))
    }
    return if (obj != null && obj.size == 1 && obj.containsKey("data")) obj.getValue("data") else value
}

private fun JsonElement.field(name: String): JsonElement? = (this as? JsonObject)?.get(name)

/** Extension answers carry booleans as the strings `"true"`/`"false"`. */
internal fun asFlag(value: JsonElement?): Boolean = when (value) {
    is JsonPrimitive -> value.contentOrNull == "true" || (value.booleanOrNull ?: false)
    else -> false
}

/** Numeric extensions answer with a double serialised as a string. */
internal fun asF64(data: JsonElement, key: String): Double {
    val primitive = (data as? JsonObject)?.get(key) as? JsonPrimitive
        ?: throw VmServiceException.Protocol("answer has no `$key` field")
    return primitive.doubleOrNull
        ?: primitive.contentOrNull?.toDoubleOrNull()
        ?: throw VmServiceException.Protocol("`$key` is not a float: `${primitive.contentOrNull}`")
}
