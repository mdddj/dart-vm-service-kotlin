package io.github.mdddj.dartvmservice

import java.net.URI
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Host-side helpers that map a VM service address back to the device running the app.
 *
 * These are **not** part of the VM Service wire protocol: they shell out to host
 * tooling — `ps` (macOS/Linux), PowerShell (Windows), `xcrun devicectl` (macOS) and
 * the cross-platform libimobiledevice tools (`idevice_id`, `ideviceinfo`). When a
 * tool is missing the corresponding step is skipped instead of throwing.
 *
 * Why it matters: the VM service never reveals the device model. `getVM` only
 * reports `operatingSystem`/`targetCPU` and the app's `Platform` reveals whether it
 * runs in a simulator, but the marketing name ("iPhone 12 Pro Max") only exists on
 * the host.
 *
 * Platform support:
 * * **macOS** — `ps` + `devicectl` (simulators and physical devices) + libimobiledevice.
 * * **Linux** — `ps` + libimobiledevice (`apt install libimobiledevice-utils`).
 * * **Windows** — PowerShell process list + libimobiledevice (`idevice_id.exe`,
 *   `ideviceinfo.exe`; Flutter bundles `iproxy.exe`).
 * * The marketing name for physical devices comes from [MARKETING_NAMES] when
 *   `devicectl` is unavailable.
 */

/** A live `iproxy` tunnel: `localPort` on the host forwards to `devicePort` on the device. */
data class PortForward(
    val localPort: Int,
    val devicePort: Int,
    /** UDID the tunnel targets, when `--udid` was passed. */
    val udid: String?,
    /** The full `iproxy` command line, for display. */
    val command: String,
)

/** A device found on the host (physical via libimobiledevice, or simulated via `devicectl`). */
data class ConnectedDevice(
    val udid: String,
    /** User-assigned device name, e.g. "梁典典的iPhone". */
    val name: String? = null,
    /** Marketing name, e.g. "iPhone 12 Pro Max". */
    val marketingName: String? = null,
    /** Hardware identifier, e.g. `iPhone13,4`. */
    val productType: String? = null,
    /** `iOS`, `macOS`, ... */
    val platform: String? = null,
    val osVersion: String? = null,
    /** `wired`, `sameMachine`, ... */
    val transport: String? = null,
    /** `booted`, `shutdown`, ... */
    val bootState: String? = null,
    /** `connected`, `disconnected`. */
    val connectionState: String? = null,
    val serialNumber: String? = null,
    /** Always `arm64e`-style CPU name on physical devices; `null` when absent. */
    val cpuName: String? = null,
    /** `true` for a simulated device (from `devicectl`; libimobiledevice lists physical only). */
    val isSimulated: Boolean = false,
)

/** Result of resolving a VM service port to a host device. */
data class HostDevice(
    val udid: String?,
    /** The `iproxy` tunnel, when the port is USB-forwarded. `null` for a simulator/local VM. */
    val forward: PortForward?,
    /** The matching device entry, when one was found. */
    val device: ConnectedDevice?,
) {
    val name: String? get() = device?.name
    val marketingName: String? get() = device?.marketingName
    val productType: String? get() = device?.productType
    val osVersion: String? get() = device?.osVersion

    /** True when the address is a USB-forwarded port on a physical device. */
    val isPhysicalDevice: Boolean get() = forward != null && device?.isSimulated == false

    /** One-line summary, e.g. `iPhone 12 Pro Max (iPhone13,4) "梁典典的iPhone" iOS 27.2.1 [wired]`. */
    fun describe(): String = buildString {
        append(device?.marketingName ?: device?.productType ?: "unknown device")
        device?.productType?.let { if (device?.marketingName != null) append(" ($it)") }
        device?.name?.let { append(" \"$it\"") }
        device?.osVersion?.let { append(" iOS $it") }
        device?.transport?.let { append(" [$it]") }
        forward?.let { append(" via iproxy ${it.localPort}->${it.devicePort}") }
    }
}

/**
 * All `iproxy` tunnels currently open on this host.
 * Empty when `iproxy` is not running or the process list cannot be read.
 */
suspend fun portForwards(): List<PortForward> = withContext(Dispatchers.IO) {
    processCommandLines().mapNotNull { parseIproxyLine(it) }
}

/**
 * All devices known to the host.
 *
 * Physical devices come from libimobiledevice on every platform; on macOS
 * `devicectl` adds simulators and richer fields (transport, serial, CPU).
 */
suspend fun connectedDevices(): List<ConnectedDevice> = withContext(Dispatchers.IO) {
    val usb = libimobiledeviceDevices()
    if (!isMacOs()) return@withContext usb
    val mac = devicectlDevices()
    if (mac.isEmpty()) return@withContext usb
    val byUdid = LinkedHashMap<String, ConnectedDevice>()
    mac.forEach { byUdid[it.udid.lowercase()] = it }
    usb.forEach { byUdid.putIfAbsent(it.udid.lowercase(), it) }
    byUdid.values.toList()
}

/** Resolves a local TCP port (as seen in a `ws://127.0.0.1:<port>/…` address) to its device. */
suspend fun hostDeviceForServicePort(port: Int): HostDevice? {
    val forward = portForwards().firstOrNull { it.localPort == port }
    val devices = connectedDevices()
    val udid = forward?.udid
    val device = when {
        udid != null -> devices.firstOrNull { it.udid.equals(udid, ignoreCase = true) }
        forward != null -> null
        else -> devices.firstOrNull { it.connectionState == "connected" }
    }
    if (forward == null && device == null) return null
    return HostDevice(udid ?: device?.udid, forward, device)
}

/**
 * Resolves the device behind this connection. Works for USB/IP forwarders
 * (`iproxy`) and, on macOS, for a simulator (`sameMachine`, no forwarder).
 * `null` when nothing can be determined (no tools installed).
 */
suspend fun VmService.hostDevice(): HostDevice? {
    val port = runCatching { URI(url).port }.getOrNull()?.takeIf { it > 0 } ?: return null
    return hostDeviceForServicePort(port)
}

// ---- sources --------------------------------------------------------------

private suspend fun devicectlDevices(): List<ConnectedDevice> {
    if (!isMacOs()) return emptyList()
    val out = Files.createTempFile("devicectl", ".json")
    try {
        runProcess(listOf("xcrun", "devicectl", "list", "devices", "--json-output", out.toString()), 20_000)
            ?: return emptyList()
        val json = runCatching { Files.readString(out) }.getOrNull() ?: return emptyList()
        return parseDevicectlJson(json)
    } finally {
        runCatching { Files.deleteIfExists(out) }
    }
}

private suspend fun libimobiledeviceDevices(): List<ConnectedDevice> {
    val udids = (runProcess(listOf("idevice_id", "-l"), 10_000) ?: return emptyList())
        .lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    return udids.mapNotNull { udid ->
        val info = runProcess(listOf("ideviceinfo", "-u", udid), 10_000) ?: return@mapNotNull null
        parseIdeviceInfo(udid, info)
    }
}

/** All process command lines, using `ps` on macOS/Linux and PowerShell on Windows. */
private suspend fun processCommandLines(): List<String> = when {
    isWindows() -> runProcess(
        listOf(
            "powershell", "-NoProfile", "-NonInteractive", "-Command",
            "Get-CimInstance Win32_Process | ForEach-Object { \$_.CommandLine } | Where-Object { \$_ } ",
        ),
        15_000,
    )?.lineSequence()?.filter { it.isNotBlank() }?.toList() ?: emptyList()

    else -> runProcess(listOf("ps", "-axo", "args="), 5_000)
        ?.lineSequence()?.filter { it.isNotBlank() }?.toList() ?: emptyList()
}

// ---- parsing (pure, unit-tested) ------------------------------------------

private val IPROXY_PAIR = Regex("^(\\d+):(\\d+)$")
private val UDID = Regex("^[0-9A-Fa-f]{8,}(-[0-9A-Fa-f]+)*$")
private val DEVICE_INFO_LINE = Regex("^([A-Za-z0-9]+):\\s*(.*)$")

/** Parses one process command line; returns `null` unless it is an `iproxy` forwarder. */
internal fun parseIproxyLine(line: String): PortForward? {
    val tokens = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.none { it.contains("iproxy") }) return null
    val binary = tokens.firstOrNull { it.contains("iproxy") } ?: return null

    var local = 0
    var remote = 0
    var udid: String? = null
    var i = tokens.indexOf(binary) + 1
    while (i < tokens.size) {
        val token = tokens[i].trim('"')
        when {
            token == "--udid" -> udid = tokens.getOrNull(i + 1)?.trim('"')?.also { i++ }
            IPROXY_PAIR.matches(token) -> {
                val (a, b) = IPROXY_PAIR.matchEntire(token)!!.destructured
                local = a.toIntOrNull() ?: 0
                remote = b.toIntOrNull() ?: 0
            }
            local == 0 && token.toIntOrNull() != null -> local = token.toInt()
            remote == 0 && token.toIntOrNull() != null -> remote = token.toInt()
            udid == null && UDID.matches(token) -> udid = token
        }
        i++
    }
    if (local == 0) return null
    return PortForward(local, remote, udid, line.trim())
}

/** Parses `xcrun devicectl list devices --json-output …` (both property shapes). */
internal fun parseDevicectlJson(json: String): List<ConnectedDevice> {
    val root = runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject ?: return emptyList()
    val devices = (root["result"] as? JsonObject)?.get("devices") as? JsonArray ?: return emptyList()
    return devices.mapNotNull { it as? JsonObject }.mapNotNull { d ->
        val props = d["properties"] as? JsonObject
        val hardware = props?.get("hardware") as? JsonObject ?: d["hardwareProperties"] as? JsonObject
        val legacyDevice = d["deviceProperties"] as? JsonObject
        val connection = props?.get("connection") as? JsonObject ?: d["connectionProperties"] as? JsonObject
        val software = props?.get("software") as? JsonObject
        val state = props?.get("state") as? JsonObject

        val udid = hardware?.str("udid") ?: d.str("identifier") ?: return@mapNotNull null
        ConnectedDevice(
            udid = udid,
            name = state?.str("name") ?: legacyDevice?.str("name") ?: d.str("name"),
            marketingName = hardware?.str("marketingName"),
            productType = hardware?.str("productType"),
            platform = hardware?.str("platform"),
            osVersion = software?.get("osVersionNumber")?.str() ?: legacyDevice?.str("osVersionNumber"),
            transport = connection?.str("transportType"),
            bootState = state?.str("bootState") ?: legacyDevice?.str("bootState"),
            connectionState = connection?.str("state"),
            serialNumber = hardware?.str("serialNumber"),
            cpuName = (hardware?.get("cpuType") as? JsonObject)?.str("name"),
            isSimulated = hardware?.str("reality")?.equals("simulated", ignoreCase = true) == true,
        )
    }
}

/** Parses the `Key: Value` output of `ideviceinfo -u <udid>`. */
internal fun parseIdeviceInfo(udid: String, output: String): ConnectedDevice? {
    val fields = output.lineSequence().mapNotNull { line ->
        DEVICE_INFO_LINE.matchEntire(line)?.let { it.groupValues[1] to it.groupValues[2] }
    }.toMap()
    if (fields.isEmpty()) return null
    val productType = fields["ProductType"]
    return ConnectedDevice(
        udid = fields["UniqueDeviceID"] ?: udid,
        name = fields["DeviceName"],
        marketingName = productType?.let { marketingNameFor(it) },
        productType = productType,
        platform = "iOS",
        osVersion = fields["ProductVersion"],
        transport = "usb",
        bootState = "booted",
        connectionState = "connected",
        serialNumber = fields["SerialNumber"],
        isSimulated = false,
    )
}

/**
 * `ProductType` (`iPhone13,4`) to marketing name ("iPhone 12 Pro Max").
 * Covers the common iPhone/iPad models; unknown identifiers return `null` and the
 * caller falls back to showing the raw `ProductType`.
 */
internal fun marketingNameFor(productType: String): String? = MARKETING_NAMES[productType.trim()]

internal val MARKETING_NAMES: Map<String, String> = mapOf(
    // iPhone
    "iPhone10,1" to "iPhone 8", "iPhone10,4" to "iPhone 8",
    "iPhone10,2" to "iPhone 8 Plus", "iPhone10,5" to "iPhone 8 Plus",
    "iPhone10,3" to "iPhone X", "iPhone10,6" to "iPhone X",
    "iPhone11,8" to "iPhone XR", "iPhone11,2" to "iPhone XS",
    "iPhone11,4" to "iPhone XS Max", "iPhone11,6" to "iPhone XS Max",
    "iPhone12,1" to "iPhone 11", "iPhone12,3" to "iPhone 11 Pro", "iPhone12,5" to "iPhone 11 Pro Max",
    "iPhone12,8" to "iPhone SE (2nd generation)",
    "iPhone13,1" to "iPhone 12 mini", "iPhone13,2" to "iPhone 12",
    "iPhone13,3" to "iPhone 12 Pro", "iPhone13,4" to "iPhone 12 Pro Max",
    "iPhone14,4" to "iPhone 13 mini", "iPhone14,5" to "iPhone 13",
    "iPhone14,2" to "iPhone 13 Pro", "iPhone14,3" to "iPhone 13 Pro Max",
    "iPhone14,6" to "iPhone SE (3rd generation)",
    "iPhone14,7" to "iPhone 14", "iPhone14,8" to "iPhone 14 Plus",
    "iPhone15,2" to "iPhone 14 Pro", "iPhone15,3" to "iPhone 14 Pro Max",
    "iPhone15,4" to "iPhone 15", "iPhone15,5" to "iPhone 15 Plus",
    "iPhone16,1" to "iPhone 15 Pro", "iPhone16,2" to "iPhone 15 Pro Max",
    "iPhone17,1" to "iPhone 16 Pro", "iPhone17,2" to "iPhone 16 Pro Max",
    "iPhone17,3" to "iPhone 16", "iPhone17,4" to "iPhone 16 Plus",
    "iPhone17,5" to "iPhone 16e",
    "iPhone18,3" to "iPhone 17", "iPhone18,4" to "iPhone Air",
    "iPhone18,1" to "iPhone 17 Pro", "iPhone18,2" to "iPhone 17 Pro Max",
    // iPad
    "iPad11,1" to "iPad mini (5th generation)", "iPad11,2" to "iPad mini (5th generation)",
    "iPad11,3" to "iPad Air (3rd generation)", "iPad11,4" to "iPad Air (3rd generation)",
    "iPad12,1" to "iPad (9th generation)", "iPad12,2" to "iPad (9th generation)",
    "iPad13,1" to "iPad Air (4th generation)", "iPad13,2" to "iPad Air (4th generation)",
    "iPad13,4" to "iPad Pro 11-inch (3rd generation)", "iPad13,5" to "iPad Pro 11-inch (3rd generation)",
    "iPad13,6" to "iPad Pro 11-inch (3rd generation)", "iPad13,7" to "iPad Pro 11-inch (3rd generation)",
    "iPad13,8" to "iPad Pro 12.9-inch (5th generation)", "iPad13,9" to "iPad Pro 12.9-inch (5th generation)",
    "iPad13,10" to "iPad Pro 12.9-inch (5th generation)", "iPad13,11" to "iPad Pro 12.9-inch (5th generation)",
    "iPad13,16" to "iPad Air (5th generation)", "iPad13,17" to "iPad Air (5th generation)",
    "iPad14,1" to "iPad mini (6th generation)", "iPad14,2" to "iPad mini (6th generation)",
    "iPad14,3" to "iPad Pro 11-inch (4th generation)", "iPad14,4" to "iPad Pro 11-inch (4th generation)",
    "iPad14,5" to "iPad Pro 12.9-inch (6th generation)", "iPad14,6" to "iPad Pro 12.9-inch (6th generation)",
    "iPad14,8" to "iPad Air 11-inch (M2)", "iPad14,9" to "iPad Air 11-inch (M2)",
    "iPad14,10" to "iPad Air 13-inch (M2)", "iPad14,11" to "iPad Air 13-inch (M2)",
    "iPad16,1" to "iPad mini (A17 Pro)", "iPad16,2" to "iPad mini (A17 Pro)",
    "iPad16,3" to "iPad Pro 11-inch (M4)", "iPad16,4" to "iPad Pro 11-inch (M4)",
    "iPad16,5" to "iPad Pro 13-inch (M4)", "iPad16,6" to "iPad Pro 13-inch (M4)",
    "iPad15,3" to "iPad (A16)", "iPad15,4" to "iPad (A16)",
)

// ---- process helpers ------------------------------------------------------

internal fun isMacOs(): Boolean = System.getProperty("os.name")?.let {
    it.contains("mac", ignoreCase = true) || it.contains("darwin", ignoreCase = true)
} == true

internal fun isWindows(): Boolean =
    System.getProperty("os.name")?.contains("win", ignoreCase = true) == true

/** Runs a command and returns its stdout, or `null` on any failure. */
private fun runProcess(command: List<String>, timeoutMs: Long): String? = try {
    val process = ProcessBuilder(command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
        process.destroyForcibly()
        null
    } else {
        output
    }
} catch (_: Throwable) {
    null
}

/** `JsonPrimitive.content` of an object field, or `null`. */
private fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

/** `contentOrNull`, or `stringValue` for the structured `osVersionNumber` object. */
private fun JsonElement.str(): String? = when (this) {
    is JsonPrimitive -> contentOrNull
    is JsonObject -> str("stringValue")
    else -> null
}
