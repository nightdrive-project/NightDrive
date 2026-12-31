package org.nightdrive.unitinfo

/** One line of the report. The screen, the saved file and the QR code are all made from the same list: there is nothing in one that is not in the others. */
data class Item(val label: String, val value: String, /** The heading it stands under on the screen. */ val group: String = "")

class Report(val version: String, val items: List<Item>) {
    fun text(): String = buildString {
        append("NightDrive Unit Info ").append(version).append('\n')
        for (i in items) append(i.label).append(": ").append(i.value).append('\n')
    }

    /**
     * The same text as an email link: a phone that scans it opens a new email with the text in it, to read and send (or not). An iPhone's camera does nothing useful with
     * plain text: it picked one version number out of the list and offered to call it.
     */
    fun emailLink(to: String): String = "mailto:$to?subject=" + escape("NightDrive unit info") + "&body=" + escape(text())

    private fun escape(s: String) = buildString {
        for (b in s.toByteArray()) { val c = b.toInt().and(0xff).toChar(); if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~/:,()") append(c) else append("%%%02X".format(b.toInt() and 0xff)) }
    }

    companion object {
        const val NOT_READABLE = "not readable"
        private const val MAX = 80

        /** A value as it goes into the report: one line, not endless, and never empty. */
        fun clean(raw: String?): String = raw?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")?.trim()?.take(MAX)?.ifEmpty { null } ?: NOT_READABLE

        fun item(label: String, raw: String?) = Item(label, clean(raw))
    }
}

/** What the app does not read, shown next to what it does. */
val NEVER_READ = listOf(
    "Location, trips or maps", "Contacts, calls or messages", "Phones you have paired, or their names", "Wi-Fi names and passwords", "Accounts and email addresses",
    "Serial numbers and hardware addresses", "The apps you installed", "Photos, music and other files", "Anything from your car (only what you type in)",
)

/** The questions only the owner can answer (the MCU version and the car are typed in). Optional. */
val UNIT_CHOICES = listOf("S3", "S4 Pro", "S4 Ultimate", "S4, not sure which", "S5 Pro", "S5 Ultimate", "S5, not sure which", "Other", "Not sure")
val SCREEN_CHOICES = listOf("8.8\" or 8.9\"", "9\"", "10.25\"", "12.3\"", "Other", "Not sure")
const val NOT_ANSWERED = "not answered"
