package com.cowdrums.audio

import com.cowdrums.model.MidiDeviceEntry
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.midi.ShortMessage

/**
 * Unified Desktop USB & Bluetooth LE (BLE) MIDI input manager for Windows & Linux:
 * - JVM javax.sound.midi: auto-connects USB MIDI controllers & Linux BlueZ/PipeWire/ALSA BLE-MIDI ports.
 * - Windows 10/11 native WinRT BLE-MIDI bridge: discovers & connects Bluetooth LE MIDI controllers
 *   (like M-VAVE SMC-PAD) directly via Windows WinRT MidiInPort & BLE-MIDI GATT without loopMIDI/MIDIberry!
 * - Linux BlueZ bluetoothctl helper: discovers & connects nearby BLE MIDI controllers directly.
 */
class DesktopMidiManager(
    private val onNoteOn: (channel: Int, note: Int, velocity: Float) -> Unit,
    private val onControlChange: (channel: Int, cc: Int, value: Float) -> Unit = { _, _, _ -> },
    private val onPitchBend: (channel: Int, value: Float) -> Unit = { _, _ -> },
    private val onTransport: (com.cowdrums.model.MidiTransportAction) -> Unit = {},
    private val onDevicesChanged: (List<MidiDeviceEntry>) -> Unit,
    private val onStatus: (String) -> Unit = {}
) {
    private val openDevices = LinkedHashMap<String, MidiDevice>()
    private val deviceInfos = LinkedHashMap<String, MidiDevice.Info>()
    private val linuxBleDevices = LinkedHashMap<String, MidiDeviceEntry>()

    private val winRtBridge = WindowsWinRtBleMidiBridge(
        onNoteOn = onNoteOn,
        onControlChange = onControlChange,
        onPitchBend = onPitchBend,
        onDevicesUpdated = { publishCombinedDevices() },
        onStatus = onStatus
    )

    private val isLinux: Boolean = System.getProperty("os.name").lowercase().contains("linux")

    @Synchronized
    fun refreshAndAutoConnect(autoConnectNew: Boolean = true): List<MidiDeviceEntry> {
        // Start Windows native WinRT BLE-MIDI bridge on first run
        if (winRtBridge.isWindows()) {
            winRtBridge.startIfWindows()
            winRtBridge.sendScan(autoConnectPaired = autoConnectNew)
        }

        val infos = runCatching { MidiSystem.getMidiDeviceInfo() }.getOrDefault(emptyArray())
        val validIds = HashSet<String>()
        deviceInfos.clear()

        for (info in infos) {
            val name = info.name ?: continue
            val desc = info.description ?: ""
            if (name.contains("Real Time Sequencer", ignoreCase = true) ||
                name.contains("Gervill", ignoreCase = true) ||
                desc.contains("Software sequencer", ignoreCase = true) ||
                desc.contains("Software synthesizer", ignoreCase = true)
            ) {
                continue
            }

            val dev = runCatching { MidiSystem.getMidiDevice(info) }.getOrNull() ?: continue
            if (dev.maxTransmitters == 0) continue

            val id = "jvm::${info.name}::${info.vendor}::${info.description}"
            validIds.add(id)
            deviceInfos[id] = info

            if (autoConnectNew && !openDevices.containsKey(id)) {
                connectJvmInternal(id, info)
            }
        }

        val stale = openDevices.keys.filter { it !in validIds }
        for (id in stale) {
            disconnectJvmInternal(id)
        }

        if (isLinux) {
            refreshLinuxBluetoothMidiDevices(runActiveScan = false)
        }

        return publishCombinedDevices()
    }

    fun scanBluetoothMidi(): List<MidiDeviceEntry> {
        if (winRtBridge.isWindows()) {
            winRtBridge.startIfWindows()
            winRtBridge.sendScan(autoConnectPaired = false)
            onStatus("Scanning Windows Bluetooth LE MIDI controllers (M-VAVE SMC-PAD, etc.)...")
        } else if (isLinux) {
            onStatus("Scanning Linux Bluetooth LE MIDI controllers via BlueZ...")
            refreshLinuxBluetoothMidiDevices(runActiveScan = true)
        }
        return refreshAndAutoConnect(autoConnectNew = true)
    }

    @Synchronized
    fun toggleDevice(deviceId: String): Boolean {
        if (deviceId.startsWith("winrt_")) {
            val currentlyConnected = winRtBridge.snapshot().any { it.id == deviceId && it.connected }
            if (currentlyConnected) {
                winRtBridge.disconnect(deviceId)
                return false
            } else {
                winRtBridge.connect(deviceId)
                return true
            }
        }

        if (deviceId.startsWith("linux_bt::")) {
            val mac = deviceId.removePrefix("linux_bt::")
            connectLinuxBluetoothDevice(mac)
            return true
        }

        val result = if (openDevices.containsKey(deviceId)) {
            disconnectJvmInternal(deviceId)
            false
        } else {
            val info = deviceInfos[deviceId]
            if (info != null) connectJvmInternal(deviceId, info) else false
        }
        publishCombinedDevices()
        return result
    }

    @Synchronized
    fun close() {
        winRtBridge.close()
        for (id in openDevices.keys.toList()) {
            disconnectJvmInternal(id)
        }
    }

    fun openSystemBluetoothSettings(): String {
        val os = System.getProperty("os.name").lowercase()
        return runCatching {
            when {
                os.contains("win") -> {
                    ProcessBuilder("cmd", "/c", "start", "ms-settings:bluetooth").start()
                    "Opened Windows Bluetooth settings — pair your M-VAVE SMC-PAD, then click Scan Bluetooth MIDI."
                }
                os.contains("mac") -> {
                    ProcessBuilder("open", "/System/Applications/Utilities/Audio MIDI Setup.app").start()
                    "Opened macOS Audio MIDI Setup — connect Bluetooth MIDI, then click Scan."
                }
                else -> {
                    val candidates = listOf(
                        listOf("gnome-control-center", "bluetooth"),
                        listOf("blueman-manager"),
                        listOf("kcmshell6", "kcm_bluetooth"),
                        listOf("kcmshell5", "kcm_bluetooth")
                    )
                    var launched = false
                    for (cmd in candidates) {
                        val ok = runCatching { ProcessBuilder(cmd).start(); true }.getOrDefault(false)
                        if (ok) { launched = true; break }
                    }
                    if (launched) {
                        "Opened Bluetooth manager — pair your BLE MIDI controller, then click Scan Bluetooth MIDI."
                    } else {
                        "Pair your Bluetooth MIDI controller in system Bluetooth settings (BlueZ MIDI), then click Scan."
                    }
                }
            }
        }.getOrElse {
            "Open your OS Bluetooth settings to pair your BLE MIDI controller, then click Scan."
        }
    }

    private fun refreshLinuxBluetoothMidiDevices(runActiveScan: Boolean) {
        val keywords = listOf("smc", "m-vave", "mvave", "sinco", "cuvave", "midi", "widi", "akai", "korg", "roland", "yamaha", "pad", "key")
        runCatching {
            if (runActiveScan) {
                ProcessBuilder("bluetoothctl", "--timeout", "5", "scan", "on").start().waitFor()
            }
            val proc = ProcessBuilder("bluetoothctl", "devices").start()
            val lines = proc.inputStream.bufferedReader().readLines()
            proc.waitFor()
            linuxBleDevices.clear()
            for (line in lines) {
                // Format: Device AA:BB:CC:DD:EE:FF M-VAVE SMC-PAD
                val m = Regex("^Device\\s+([0-9A-Fa-f:]{17})\\s+(.+)$").find(line.trim()) ?: continue
                val mac = m.groupValues[1]
                val name = m.groupValues[2].trim()
                if (keywords.any { name.lowercase().contains(it) }) {
                    // Don't duplicate if already connected via ALSA/JVM MIDI
                    val alreadyInJvm = deviceInfos.values.any { it.name.contains(name, ignoreCase = true) }
                    if (!alreadyInJvm) {
                        linuxBleDevices["linux_bt::$mac"] = MidiDeviceEntry(
                            id = "linux_bt::$mac",
                            name = name,
                            isBluetooth = true,
                            connected = false,
                            detail = "BlueZ BLE ($mac) · Click to connect"
                        )
                    }
                }
            }
        }
    }

    private fun connectLinuxBluetoothDevice(mac: String) {
        runCatching {
            onStatus("Connecting Linux BlueZ MIDI ($mac)...")
            ProcessBuilder("bluetoothctl", "trust", mac).start().waitFor()
            ProcessBuilder("bluetoothctl", "pair", mac).start().waitFor()
            ProcessBuilder("bluetoothctl", "connect", mac).start().waitFor()
            Thread.sleep(700L)
            refreshAndAutoConnect(autoConnectNew = true)
        }.onFailure {
            onStatus("BlueZ connect failed: ${it.message}")
        }
    }

    private fun connectJvmInternal(id: String, info: MidiDevice.Info): Boolean {
        return runCatching {
            val device = MidiSystem.getMidiDevice(info)
            if (!device.isOpen) device.open()
            val transmitter = device.transmitter
            transmitter.receiver = object : Receiver {
                override fun send(message: MidiMessage?, timeStamp: Long) {
                    when (message) {
                        is ShortMessage -> {
                            val status = message.status
                            if (status >= 0xF8) {
                                com.cowdrums.model.MidiTransportDecoder.decodeRealtime(status)?.let(onTransport)
                                return
                            }
                            when (message.command) {
                                ShortMessage.NOTE_ON -> {
                                    val vel = message.data2
                                    if (vel > 0) {
                                        onNoteOn(message.channel, message.data1, (vel / 127f).coerceIn(0.05f, 1.0f))
                                    }
                                }
                                ShortMessage.CONTROL_CHANGE -> {
                                    onControlChange(message.channel, message.data1, (message.data2 / 127f).coerceIn(0f, 1f))
                                }
                                ShortMessage.PITCH_BEND -> {
                                    val bend14 = ((message.data2 and 0x7F) shl 7) or (message.data1 and 0x7F)
                                    onPitchBend(message.channel, (bend14 / 16383f).coerceIn(0f, 1f))
                                }
                            }
                        }
                        is javax.sound.midi.SysexMessage -> {
                            val bytes = message.message.map { it.toInt() and 0xFF }
                            com.cowdrums.model.MidiTransportDecoder.decodeMmcSysEx(bytes)?.let(onTransport)
                        }
                    }
                }
                override fun close() {}
            }
            openDevices[id] = device
            true
        }.getOrDefault(false)
    }

    private fun disconnectJvmInternal(id: String) {
        val dev = openDevices.remove(id) ?: return
        runCatching { dev.close() }
    }

    private fun publishCombinedDevices(): List<MidiDeviceEntry> {
        val combined = ArrayList<MidiDeviceEntry>()
        val winRt = winRtBridge.snapshot()
        combined.addAll(winRt)

        val winRtNames = winRt.map { it.name.lowercase() }.toSet()
        for ((id, info) in deviceInfos) {
            val name = info.name.ifBlank { "MIDI Controller" }
            // Avoid showing duplicate entry if WinRT already exposes the exact same MIDI port
            if (name.lowercase() in winRtNames) continue
            val text = "${info.name} ${info.vendor} ${info.description}"
            val isBt = text.contains("bluetooth", ignoreCase = true) ||
                text.contains("ble", ignoreCase = true) ||
                text.contains("widi", ignoreCase = true) ||
                text.contains("smc", ignoreCase = true) ||
                text.contains("m-vave", ignoreCase = true)
            combined.add(
                MidiDeviceEntry(
                    id = id,
                    name = name,
                    isBluetooth = isBt,
                    connected = openDevices.containsKey(id),
                    detail = listOfNotNull(
                        info.vendor?.takeIf { it.isNotBlank() && it != "Unknown vendor" },
                        info.description?.takeIf { it.isNotBlank() && it != "No details available" }
                    ).joinToString(" · ").ifBlank { if (isBt) "Bluetooth MIDI" else "USB MIDI" }
                )
            )
        }

        combined.addAll(linuxBleDevices.values)
        onDevicesChanged(combined)
        return combined
    }
}
