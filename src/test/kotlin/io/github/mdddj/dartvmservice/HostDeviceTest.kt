package io.github.mdddj.dartvmservice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HostDeviceTest {

    @Test
    fun parsesAnIproxyForwarderFromPs() {
        val line = "/Users/ldd/flutter/bin/cache/artifacts/libusbmuxd/iproxy 59736:55112 --udid 00008101-00064D900E22001E"
        val f = parseIproxyLine(line)!!
        assertEquals(59736, f.localPort)
        assertEquals(55112, f.devicePort)
        assertEquals("00008101-00064D900E22001E", f.udid)
    }

    @Test
    fun parsesIproxyWithBareUdid() {
        // Some libimobiledevice builds pass the UDID as a plain argument.
        val f = parseIproxyLine("iproxy 8100:8100 f0e1d2c3b4a5968778695a4b3c2d1e0f12345678")!!
        assertEquals(8100, f.localPort)
        assertEquals(8100, f.devicePort)
        assertEquals("f0e1d2c3b4a5968778695a4b3c2d1e0f12345678", f.udid)
    }

    @Test
    fun ignoresNonIproxyProcesses() {
        assertNull(parseIproxyLine("grep iproxy"))
        assertNull(parseIproxyLine("/usr/bin/ssh 22:22 host"))
        assertNull(parseIproxyLine("-bash"))
    }

    @Test
    fun parsesAWindowsProcessCommandLine() {
        // PowerShell prints the command line with a quoted executable path.
        val f = parseIproxyLine(
            "\"C:\\flutter\\bin\\cache\\artifacts\\libusbmuxd\\iproxy.exe\" 59736:55112 --udid 00008101-00064D900E22001E",
        )!!
        assertEquals(59736, f.localPort)
        assertEquals(55112, f.devicePort)
        assertEquals("00008101-00064D900E22001E", f.udid)
    }

    @Test
    fun parsesIdeviceInfoAndFillsTheMarketingName() {
        val device = parseIdeviceInfo("00008101-00064D900E22001E", IDEVICEINFO)!!
        assertEquals("00008101-00064D900E22001E", device.udid)
        assertEquals("iPhone13,4", device.productType)
        assertEquals("iPhone 12 Pro Max", device.marketingName)
        assertEquals("梁典典的iPhone", device.name)
        assertEquals("27.2.1", device.osVersion)
        assertFalse(device.isSimulated)
        assertEquals("G0NDXUBR0D5D", device.serialNumber)
    }

    @Test
    fun mapsKnownProductTypesAndRejectsUnknownOnes() {
        assertEquals("iPhone 12 Pro Max", marketingNameFor("iPhone13,4"))
        assertEquals("iPhone 15 Pro", marketingNameFor("iPhone16,1"))
        assertNull(marketingNameFor("iPhone99,9"))
        assertNull(marketingNameFor(""))
    }

    @Test
    fun readsBothPropertyShapesFromDevicectl() {
        val devices = parseDevicectlJson(DEVICECTL)
        assertEquals(2, devices.size)

        val phone = devices.first { it.productType == "iPhone13,4" }
        assertEquals("00008101-00064D900E22001E", phone.udid)
        assertEquals("iPhone 12 Pro Max", phone.marketingName)
        assertEquals("梁典典的iPhone", phone.name)
        assertEquals("27.2.1", phone.osVersion)
        assertEquals("wired", phone.transport)
        assertEquals("connected", phone.connectionState)
        assertFalse(phone.isSimulated)

        val sim = devices.first { it.productType == "iPhone18,3" }
        assertEquals("iPhone 17", sim.marketingName)
        assertEquals("27.2", sim.osVersion)
        assertTrue(sim.isSimulated)
    }

    @Test
    fun describeIsReadable() {
        val phone = parseDevicectlJson(DEVICECTL).first { it.productType == "iPhone13,4" }
        val host = HostDevice(phone.udid, PortForward(59736, 55112, phone.udid, "iproxy"), phone)
        assertEquals(
            "iPhone 12 Pro Max (iPhone13,4) \"梁典典的iPhone\" iOS 27.2.1 [wired] via iproxy 59736->55112",
            host.describe(),
        )
        assertTrue(host.isPhysicalDevice)
    }

    private companion object {
        // Trimmed from a real `ideviceinfo -u <udid>` run.
        val IDEVICEINFO = """
        ActivationState: Activated
        DeviceName: 梁典典的iPhone
        HardwareModel: D54pAP
        ModelNumber: MGC03
        ProductType: iPhone13,4
        ProductVersion: 27.2.1
        SerialNumber: G0NDXUBR0D5D
        UniqueDeviceID: 00008101-00064D900E22001E
        """.trimIndent()

        // Trimmed from a real `xcrun devicectl list devices --json-output` run.
        val DEVICECTL = """
        {"result":{"devices":[
          {"identifier":"6D98C831-EABF-5E7A-9DEC-0BA07FA6EFA3",
           "connectionProperties":{"transportType":"wired","tunnelState":"connected"},
           "deviceProperties":{"name":"梁典典的iPhone","osVersionNumber":"27.2.1","bootState":"booted"},
           "hardwareProperties":{"marketingName":"iPhone 12 Pro Max","productType":"iPhone13,4","platform":"iOS","reality":"physical","udid":"00008101-00064D900E22001E","serialNumber":"G0NDXUBR0D5D"},
           "properties":{
             "connection":{"transportType":"wired","state":"connected"},
             "hardware":{"marketingName":"iPhone 12 Pro Max","productType":"iPhone13,4","platform":"iOS","reality":"physical","udid":"00008101-00064D900E22001E","serialNumber":"G0NDXUBR0D5D","cpuType":{"name":"arm64e","type":16777228}},
             "software":{"osVersionNumber":{"components":[27,2,1,0,0],"stringValue":"27.2.1"}},
             "state":{"bootState":"booted","name":"梁典典的iPhone"}}}
          ,
          {"identifier":"12C697C9-3432-4E49-97F0-91222D551AB1",
           "deviceProperties":{"name":"iPhone 17","osVersionNumber":"27.2","bootState":"shutdown"},
           "hardwareProperties":{"marketingName":"iPhone 17","productType":"iPhone18,3","platform":"iOS","reality":"simulated","udid":"12C697C9-3432-4E49-97F0-91222D551AB1"},
           "properties":{
             "connection":{"transportType":"sameMachine","state":"disconnected"},
             "hardware":{"marketingName":"iPhone 17","productType":"iPhone18,3","platform":"iOS","reality":"simulated","udid":"12C697C9-3432-4E49-97F0-91222D551AB1"},
             "software":{"osVersionNumber":{"stringValue":"27.2"}},
             "state":{"bootState":"shutdown","name":"iPhone 17"}}}
        ]}}
        """.trimIndent()
    }
}
