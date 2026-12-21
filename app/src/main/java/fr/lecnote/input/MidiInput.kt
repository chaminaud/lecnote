package fr.lecnote.input

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Écoute tous les claviers MIDI branchés (USB, Bluetooth déjà appairé) et publie les « note on ».
 * Les branchements / débranchements sont suivis en direct.
 */
class MidiInput(private val context: Context, private val out: MutableSharedFlow<NoteInput>) {
    private val manager: MidiManager? =
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI))
            context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
        else null

    val available get() = manager != null

    private val _devices = MutableStateFlow<List<String>>(emptyList())
    /** Noms des appareils MIDI connectés. */
    val devices: StateFlow<List<String>> = _devices

    private val handler = Handler(Looper.getMainLooper())
    private val opened = HashMap<Int, Pair<MidiDevice, List<MidiOutputPort>>>()

    private val receiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            var i = offset
            val end = offset + count
            while (i < end) {
                val status = msg[i].toInt() and 0xFF
                val type = status and 0xF0
                if (type == 0x90 && i + 2 < end) {
                    val note = msg[i + 1].toInt() and 0x7F
                    val vel = msg[i + 2].toInt() and 0x7F
                    if (vel > 0) out.tryEmit(NoteInput(note, if (timestamp > 0) timestamp else System.nanoTime(), NoteInput.Source.MIDI))
                    i += 3
                } else if (status >= 0xF8) {
                    i += 1 // messages temps réel (horloge…)
                } else if (type == 0xC0 || type == 0xD0) {
                    i += 2
                } else if (status >= 0x80) {
                    i += 3
                } else {
                    i += 1
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private val callback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) = open(device)
        override fun onDeviceRemoved(device: MidiDeviceInfo) = close(device.id)
    }

    @Suppress("DEPRECATION")
    fun start() {
        val m = manager ?: return
        m.registerDeviceCallback(callback, handler)
        val infos = if (Build.VERSION.SDK_INT >= 33)
            m.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
        else m.devices.toList()
        infos.forEach { open(it) }
    }

    fun stop() {
        manager?.unregisterDeviceCallback(callback)
        opened.keys.toList().forEach { close(it) }
    }

    private fun open(info: MidiDeviceInfo) {
        val m = manager ?: return
        if (info.outputPortCount == 0 || opened.containsKey(info.id)) return
        m.openDevice(info, { device ->
            if (device == null) return@openDevice
            val ports = (0 until info.outputPortCount).mapNotNull { device.openOutputPort(it) }
            ports.forEach { it.connect(receiver) }
            opened[info.id] = device to ports
            refreshNames()
        }, handler)
    }

    private fun close(id: Int) {
        val (device, ports) = opened.remove(id) ?: return
        ports.forEach { runCatching { it.disconnect(receiver); it.close() } }
        runCatching { device.close() }
        refreshNames()
    }

    private fun refreshNames() {
        _devices.value = opened.values.map { nameOf(it.first.info) }
    }

    private fun nameOf(info: MidiDeviceInfo): String {
        val p = info.properties
        return p.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: listOfNotNull(p.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER), p.getString(MidiDeviceInfo.PROPERTY_PRODUCT)).joinToString(" ")
                .ifBlank { "Clavier MIDI" }
    }
}
