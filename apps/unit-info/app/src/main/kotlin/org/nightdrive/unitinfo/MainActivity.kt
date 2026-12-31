package org.nightdrive.unitinfo

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Environment
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** One screen: on the left what to do, on the right everything that is collected. Nothing leaves the unit unless you carry it out yourself. */
class MainActivity : Activity() {
    private var unit = NOT_ANSWERED
    private var screen = NOT_ANSWERED
    private var mcu = NOT_ANSWERED
    private var car = NOT_ANSWERED
    private lateinit var root: FrameLayout
    private lateinit var list: LinearLayout
    private lateinit var unitButton: Button
    private lateinit var screenButton: Button
    private lateinit var mcuButton: Button
    private lateinit var carButton: Button
    private var qr: View? = null
    private lateinit var report: Report

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        state?.let { unit = it.getString("unit", unit); screen = it.getString("screen", screen); mcu = it.getString("mcu", mcu); car = it.getString("car", car) }
        root = FrameLayout(this).apply { setBackgroundColor(BACKGROUND); fitsSystemWindows = true }
        list = column()
        unitButton = button("") { choose("Which unit do you have?", UNIT_CHOICES) { unit = it } }
        screenButton = button("") { choose("What size is the screen?", SCREEN_CHOICES) { screen = it } }
        mcuButton = button("") { ask("MCU version", "You find it in the unit's own Settings, under Version Information. Copy the MCU line. If typing is a nuisance, skip this and send a photo of that page instead.", mcu) { mcu = it } }
        carButton = button("") { ask("Your car", "Model and year, for example: A4 2012. Please no number plate.", car) { car = it } }
        val questions = column().apply {
            addView(text("Four questions (optional)", 18f, bold = true)); addView(unitButton); addView(screenButton); addView(mcuButton); addView(carButton)
            addView(text("Then scan the code with your phone, or save the file, and send it yourself to whoever gave you this app. The app has no internet access and cannot send anything.", 14f))
        }
        // always in view, also on a screen only 480 pixels high; the questions above them scroll
        val share = LinearLayout(this).apply {
            setPadding(dp(20), dp(4), dp(20), dp(8))
            addView(button("Show QR code") { showQr(email = true) }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)); addView(button("Save to USB") { save() }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll(questions), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)); addView(share, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(LinearLayout(this).apply {
            addView(side, LinearLayout.LayoutParams(0, MATCH_PARENT, 2f)); addView(scroll(list), LinearLayout.LayoutParams(0, MATCH_PARENT, 3f))
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)
        root.post { refresh() }          // the system bars are known once the window is up
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("unit", unit); out.putString("screen", screen); out.putString("mcu", mcu); out.putString("car", car) }

    private fun refresh() {
        report = Collector(this).collect(unit, screen, mcu, car)
        unitButton.text = "Unit: $unit"; screenButton.text = "Screen size: $screen"; mcuButton.text = "MCU version: $mcu"; carButton.text = "Car: $car"
        list.removeAllViews()
        list.addView(text("Everything this app collects", 22f, bold = true))
        for ((name, items) in report.items.groupBy { it.group }) {
            list.addView(text(name, 18f, bold = true).apply { setTextColor(ACCENT); setPadding(0, dp(18), 0, dp(6)) })
            for (i in items) { list.addView(row(i)); list.addView(View(this).apply { setBackgroundColor(LINE) }, LinearLayout.LayoutParams(MATCH_PARENT, 1)) }
        }
        list.addView(text("What it never reads", 22f, bold = true))
        for (n in NEVER_READ) list.addView(text("•  $n", 16f))
    }

    private fun choose(title: String, options: List<String>, set: (String) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setItems(options.toTypedArray()) { _, i -> set(options[i]); refresh() }.show()
    }

    /** For what no app can read: typed in by hand, or left out. */
    private fun ask(title: String, help: String, now: String, set: (String) -> Unit) {
        val field = EditText(this).apply { setSingleLine(); filters = arrayOf(InputFilter.LengthFilter(40)); setText(now.takeIf { it != NOT_ANSWERED }) }
        AlertDialog.Builder(this).setTitle(title).setMessage(help).setView(field)
            .setPositiveButton("OK") { _, _ -> set(field.text.toString().trim().ifEmpty { NOT_ANSWERED }); refresh() }.setNegativeButton("Cancel", null).show()
    }

    private fun showQr(email: Boolean) {
        if (!::report.isInitialized || qr != null) return
        val image = Qr.bitmap(if (email) report.emailLink(BuildConfig.RESULTS_EMAIL) else report.text(), minOf(root.width, root.height)) ?: return message("This screen is too small for the code. Please save to a USB stick instead.")
        val v = LinearLayout(this).apply {
            gravity = Gravity.CENTER; setBackgroundColor(Color.WHITE); isClickable = true
            addView(ImageView(this@MainActivity).apply { setImageBitmap(image) }, LinearLayout.LayoutParams(image.width, image.height))
            addView(column().apply {
                addView(text(if (email) "Point your phone's camera at the code.\nIt opens a new email with the same text as the list. Nothing is sent until you press send."
                    else "The same text as the list, to copy into a message.\nSome iPhones cannot read this one with the camera.", 18f).apply { setTextColor(Color.BLACK) })
                addView(button(if (email) "Show as plain text instead" else "Show as an email instead") { closeQr(); showQr(!email) }); addView(button("Close") { closeQr() })
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        qr = v; root.addView(v, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    private fun closeQr() { qr?.let(root::removeView); qr = null }

    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (qr != null) closeQr() else @Suppress("DEPRECATION") super.onBackPressed() }

    /** The app's own folder on a USB stick needs no permission; if Android offers no such folder, the system's own "save as" screen is used. */
    private fun save() {
        if (!::report.isInitialized) return
        for (dir in getExternalFilesDirs(null).filterNotNull().filter { runCatching { Environment.isExternalStorageRemovable(it) }.getOrDefault(false) }) {
            val file = File(dir, FILE)
            if (runCatching { file.writeText(report.text()) }.isSuccess) return message("Saved on the USB stick, in this folder:\n\n${file.path.substringAfter("/storage/").substringAfter('/')}\n\nTake the stick out BEFORE you uninstall this app: Android deletes this folder with the app. Open the file on a computer to read it before you send it.")
        }
        val ask = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, FILE)
        runCatching { @Suppress("DEPRECATION") startActivityForResult(ask, SAVE) }.onFailure { message("No USB stick found. Put one in and try again, or use the QR code.") }
    }

    @Deprecated("Deprecated in Java") override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (request != SAVE || result != RESULT_OK || !::report.isInitialized) return
        val ok = runCatching { contentResolver.openOutputStream(uri)!!.use { it.write(report.text().toByteArray()) } }.isSuccess
        message(if (ok) "Saved." else "It could not be saved there. Try another place, or use the QR code.")
    }

    private fun message(m: String) { AlertDialog.Builder(this).setMessage(m).setPositiveButton("OK", null).show() }

    // ---- plain views: no libraries
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(12)) }
    private fun scroll(v: View) = ScrollView(this).apply { addView(v) }
    private fun text(t: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.WHITE); setPadding(0, dp(if (bold) 10 else 4), 0, dp(4)); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    /** The label small and grey in its own column, the value large and white beside it. */
    private fun row(i: Item) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5))
        addView(text(i.label, 14f).apply { setTextColor(LABEL); setPadding(0, 0, dp(16), 0) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 2f))
        addView(text(i.value, 17f).apply { typeface = Typeface.DEFAULT_BOLD; if (i.value == NOT_ANSWERED || i.value == Report.NOT_READABLE) { typeface = Typeface.DEFAULT; setTextColor(LABEL) } }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 3f))
    }
    private fun button(t: String, action: () -> Unit) = Button(this).apply { text = t; textSize = 18f; isAllCaps = false; minHeight = dp(60); setOnClickListener { action() } }

    private companion object { const val FILE = "NightDrive-unit-info.txt"; const val SAVE = 1; const val BACKGROUND = 0xFF101418.toInt(); const val LABEL = 0xFFA3AEBA.toInt(); const val ACCENT = 0xFF7FC4FF.toInt(); const val LINE = 0xFF2A323B.toInt() }
}
