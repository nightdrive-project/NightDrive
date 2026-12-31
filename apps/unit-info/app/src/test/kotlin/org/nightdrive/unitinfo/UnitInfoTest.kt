package org.nightdrive.unitinfo

import com.google.zxing.qrcode.decoder.Decoder
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class UnitInfoTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val source = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }

    @Test fun theFileHoldsExactlyTheListOnTheScreen() {
        val r = Report("1.0", listOf(Item("Android", "10"), Item("Memory", "8000 MB")))
        assertEquals("NightDrive Unit Info 1.0\nAndroid: 10\nMemory: 8000 MB\n", r.text())
    }

    @Test fun valuesAreOneLineShortAndNeverEmpty() {
        assertEquals("a b", Report.clean("a\nb")); assertEquals(80, Report.clean("x".repeat(500)).length)
        for (e in listOf(null, "", "  ", "\n")) assertEquals("not readable", Report.clean(e))
    }

    @Test fun noPermissionAndOnlyTheListedFactoryApps() {
        assertFalse(manifest.contains("<uses-permission"))
        assertEquals(Collector.FACTORY_APPS.toSet(), Regex("<package android:name=\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toSet())
    }

    @Test fun nothingPrivateIsAskedForInTheCode() {
        for (bad in listOf("getSerial", "Build.SERIAL", "ANDROID_ID", "getAccounts", "LocationManager", "WifiManager", "BluetoothAdapter", "ContactsContract", "getInstalledPackages", "getInstalledApplications", "java.net", "TelephonyManager", "FINGERPRINT", "Build.USER", "Build.HOST"))
            assertFalse(bad, source.contains(bad))
    }

    @Test fun theCodeReadsBackAsTheSameTextAndFitsTheSmallestScreen() {
        // longer than the S4's own report (about 1700 characters as an email link), near the 2071 that still give 3 pixels a module on 480
        val report = Report("1.0", List(41) { Item("Some label $it", "usual value 12345$it") })
        assertTrue(report.emailLink("someone.with.a.name@example.com").length.toString(), report.emailLink("someone.with.a.name@example.com").length in 1950..2071)
        for (text in listOf(report.text(), report.emailLink("someone.with.a.name@example.com"))) roundTrip(text)
    }

    @Test fun theEmailHoldsTheSameTextAndNothingElse() {
        val r = Report("1.0", listOf(Item("Size", "8.8\" & 50% + é"), Item("Board", "a / b")))
        val link = r.emailLink("a@example.com")
        assertTrue(link, link.startsWith("mailto:a@example.com?subject=NightDrive%20unit%20info&body="))
        assertEquals(r.text(), java.net.URLDecoder.decode(link.substringAfter("&body="), "UTF-8")); assertEquals(1, link.count { it == '&' })
    }

    private fun message(command: Int, vararg data: Int) = byteArrayOf(0xAA.toByte(), 0x55, 0, 0, command.toByte()) + data.map { it.toByte() }

    @Test fun theMcuAnswerIsWrittenAsTheFactorySettingsShowIt() {
        val a = McuAnswer()
        a.add(message(0x81, *IntArray(15), 2, 25, 6, 20, 10, 70)); assertEquals("02_2025.06.20.10.70", a.text()); assertFalse(a.complete)
        a.add(message(0x83, 0, 46)); assertEquals("46_02_2025.06.20.10.70", a.text())        // as on an S5's own Version Information page
        assertTrue(a.complete)
    }

    @Test fun everyOtherMessageAndShortOnesAreDropped() {
        for (c in 0..255) if (c != 0x81 && c != 0x83) assertFalse(McuAnswer.wanted(message(c, *IntArray(40))))
        val a = McuAnswer()
        for (m in listOf(ByteArray(0), message(0x81, 1, 2), message(0x83, 1), message(0xD0, *IntArray(40) { 9 }))) a.add(m)
        assertNull(a.text())
    }

    @Test fun theVersionQuestionIsAllThatIsEverSent() {
        assertArrayEquals(byteArrayOf(1, 0), McuAnswer.question("SC665_02.12.05.02.01")); assertArrayEquals(byteArrayOf(1, 0), McuAnswer.question(null))
        assertArrayEquals(byteArrayOf(1, 0, 7), McuAnswer.question("SC665_02.12.07.02.01"))
        assertEquals(1, Regex("SendCanData\\(").findAll(source).count()); assertTrue(source.contains("SendCanData(McuAnswer.question(Build.DISPLAY))")); assertFalse(source.contains("doInBackGround"))
    }

    private fun roundTrip(text: String) {
        val m = Qr.matrix(text)
        assertTrue("${m.width} modules on 480 pixels", 480 / m.width >= 3)
        val q = 4; val n = m.width - 2 * q
        val bits = Array(n) { y -> BooleanArray(n) { x -> m.get(x + q, y + q) } }
        assertEquals(text, Decoder().decode(bits).text)
    }
}
