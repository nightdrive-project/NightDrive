package org.nightdrive.unitinfo

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.hc.maincontroller.IMyAidlCallBack
import com.hc.maincontroller.MainControllerInterface

/**
 * Asks the factory controller app which version the unit's second processor (the MCU) runs: the same question the factory Settings app asks each time the unit starts.
 * One question, then it disconnects. The controller sends every listener all of its messages; the two that answer the question are kept, the rest are dropped unread.
 */
class McuVersion(context: Context, private val done: (String?) -> Unit) {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val answer = McuAnswer()
    private var controller: MainControllerInterface? = null
    private var bound = false
    private var finished = false

    private val listener = object : IMyAidlCallBack.Stub() {
        override fun updateDate(data: ByteArray?) { if (data != null && McuAnswer.wanted(data)) main.post { answer.add(data); if (answer.complete) finish() } }
    }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (finished) return
            controller = MainControllerInterface.Stub.asInterface(service)
            runCatching { controller!!.registerListener(listener); controller!!.SendCanData(McuAnswer.question(Build.DISPLAY)) }.onFailure { finish() }
        }
        override fun onServiceDisconnected(name: ComponentName) = finish()
    }

    fun ask() {
        // no BIND_AUTO_CREATE: a controller that is not running is left alone
        bound = runCatching { context.bindService(Intent("com.hc.protocolservice.MaincontrollerService").setPackage("com.hc.maincontroller"), connection, 0) }.getOrDefault(false)
        main.postDelayed({ finish() }, if (bound) WAIT_MS else 0)
    }

    /** Also when the screen closes: whatever has not come by then is not waited for. */
    fun finish() {
        if (finished) return
        finished = true
        main.removeCallbacksAndMessages(null)
        controller?.let { runCatching { it.unRegisterListener(listener) } }
        runCatching { context.unbindService(connection) }
        done(answer.text())
    }

    private companion object { const val WAIT_MS = 4_000L }
}

/** The two answers: 0x81 holds the version, 0x83 the hardware number. Written the way the factory Settings app shows them, for example 46_02_2025.06.20.10.70. */
class McuAnswer {
    private var version: String? = null
    private var hardware: String? = null
    val complete get() = version != null && hardware != null

    fun add(m: ByteArray) {
        if (!wanted(m)) return
        fun at(i: Int) = m[i].toInt() and 0xff
        if (at(COMMAND) == VERSION) version = "%02d_20%02d.%02d.%d.%d.%d".format(java.util.Locale.ROOT, at(20), at(21), at(22), at(23), at(24), at(25))
        else hardware = ((at(5) shl 8) or at(6)).toString()
    }

    fun text(): String? = listOfNotNull(hardware, version).joinToString("_").ifEmpty { null }

    companion object {
        private const val COMMAND = 4
        private const val VERSION = 0x81
        private const val HARDWARE = 0x83

        fun wanted(m: ByteArray) = m.size > COMMAND && when (m[COMMAND].toInt() and 0xff) { VERSION -> m.size > 25; HARDWARE -> m.size > 6; else -> false }

        /** The only thing this app ever sends: "which version are you?". One customer's units add a 7, as their own Settings app does. */
        fun question(firmware: String?): ByteArray = if (firmware != null && firmware.length > 13 && firmware[9] == '1' && firmware[13] == '7') byteArrayOf(1, 0, 7) else byteArrayOf(1, 0)
    }
}
