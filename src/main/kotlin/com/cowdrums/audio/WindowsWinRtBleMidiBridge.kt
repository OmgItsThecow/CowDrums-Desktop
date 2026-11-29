package com.cowdrums.audio

import com.cowdrums.model.MidiDeviceEntry
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native Windows 10/11 WinRT Bluetooth LE MIDI bridge (zero third-party drivers required!).
 * Uses Windows' built-in WinRT APIs (Windows.Devices.Midi.MidiInPort + BluetoothLEAdvertisementWatcher
 * + BluetoothLEDevice GATT 03B80E5A-EDE8-4B33-A751-6CE34EC4C700) so controllers like M-VAVE SMC-PAD
 * can be scanned and connected directly inside CowDrums Desktop without loopMIDI or MIDIberry.
 */
class WindowsWinRtBleMidiBridge(
    private val onNoteOn: (channel: Int, note: Int, velocity: Float) -> Unit,
    private val onControlChange: (channel: Int, cc: Int, value: Float) -> Unit = { _, _, _ -> },
    private val onPitchBend: (channel: Int, value: Float) -> Unit = { _, _ -> },
    private val onDevicesUpdated: (List<MidiDeviceEntry>) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    @Volatile
    private var process: Process? = null
    @Volatile
    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    private val latestDevices = ArrayList<MidiDeviceEntry>()

    fun isWindows(): Boolean = System.getProperty("os.name").lowercase().contains("win")

    @Synchronized
    fun startIfWindows() {
        if (!isWindows() || running.get()) return
        runCatching {
            val dir = File(System.getProperty("java.io.tmpdir"), "CowDrums-BleMidi").apply { mkdirs() }
            val script = File(dir, "winrt_ble_midi_bridge.ps1")
            script.writeText(POWERSHELL_WINRT_BRIDGE, Charsets.UTF_8)

            val pb = ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy", "Bypass",
                "-File", script.absolutePath
            )
            pb.redirectErrorStream(false)
            val proc = pb.start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream, Charsets.UTF_8))
            running.set(true)

            readerThread = Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { br ->
                        val pending = ArrayList<MidiDeviceEntry>()
                        while (running.get()) {
                            val line = br.readLine() ?: break
                            when {
                                line.startsWith("NOTE|") -> {
                                    val parts = line.split('|')
                                    if (parts.size >= 4) {
                                        val ch = parts[1].toIntOrNull() ?: 9
                                        val note = parts[2].toIntOrNull() ?: continue
                                        val vel = parts[3].toIntOrNull() ?: 100
                                        if (vel > 0) {
                                            onNoteOn(ch, note, (vel / 127f).coerceIn(0.05f, 1.0f))
                                        }
                                    }
                                }
                                line.startsWith("CC|") -> {
                                    val parts = line.split('|')
                                    if (parts.size >= 4) {
                                        val ch = parts[1].toIntOrNull() ?: 0
                                        val cc = parts[2].toIntOrNull() ?: continue
                                        val v = parts[3].toIntOrNull() ?: continue
                                        onControlChange(ch, cc, (v / 127f).coerceIn(0f, 1f))
                                    }
                                }
                                line.startsWith("PB|") -> {
                                    val parts = line.split('|')
                                    if (parts.size >= 3) {
                                        val ch = parts[1].toIntOrNull() ?: 0
                                        val bend = parts[2].toIntOrNull() ?: continue
                                        onPitchBend(ch, (bend / 16383f).coerceIn(0f, 1f))
                                    }
                                }
                                line == "DEV_BEGIN" -> pending.clear()
                                line.startsWith("DEV|") -> {
                                    val parts = line.split('|', limit = 6)
                                    if (parts.size >= 6) {
                                        pending.add(
                                            MidiDeviceEntry(
                                                id = parts[1],
                                                name = parts[2],
                                                isBluetooth = parts[3] == "1",
                                                connected = parts[4] == "1",
                                                detail = parts[5]
                                            )
                                        )
                                    }
                                }
                                line == "DEV_END" -> {
                                    synchronized(latestDevices) {
                                        latestDevices.clear()
                                        latestDevices.addAll(pending)
                                    }
                                    onDevicesUpdated(pending.toList())
                                }
                                line.startsWith("STATUS|") -> {
                                    onStatus(line.removePrefix("STATUS|"))
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    running.set(false)
                }
            }, "CowDrums-WinRT-BLE-MIDI").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun snapshot(): List<MidiDeviceEntry> = synchronized(latestDevices) { latestDevices.toList() }

    fun sendScan(autoConnectPaired: Boolean = false) {
        if (!isWindows()) return
        if (!running.get()) startIfWindows()
        sendCommand(if (autoConnectPaired) "SCAN_AUTO" else "SCAN")
    }

    fun connect(deviceId: String) {
        sendCommand("CONNECT|$deviceId")
    }

    fun disconnect(deviceId: String) {
        sendCommand("DISCONNECT|$deviceId")
    }

    @Synchronized
    fun close() {
        running.set(false)
        runCatching { sendCommand("QUIT") }
        runCatching { writer?.close() }
        runCatching { process?.destroyForcibly() }
        writer = null
        process = null
    }

    @Synchronized
    private fun sendCommand(cmd: String) {
        runCatching {
            writer?.apply {
                write(cmd)
                newLine()
                flush()
            }
        }
    }

    companion object {
        private val POWERSHELL_WINRT_BRIDGE = """
            ${'$'}ErrorActionPreference = 'SilentlyContinue'
            ${'$'}winMeta = Join-Path ${'$'}env:WINDIR 'System32\WinMetadata'
            ${'$'}fwDir = [System.Runtime.InteropServices.RuntimeEnvironment]::GetRuntimeDirectory()
            ${'$'}refs = @(
                (Join-Path ${'$'}fwDir 'System.Runtime.WindowsRuntime.dll'),
                (Join-Path ${'$'}winMeta 'Windows.Devices.winmd'),
                (Join-Path ${'$'}winMeta 'Windows.Foundation.winmd'),
                (Join-Path ${'$'}winMeta 'Windows.Storage.winmd')
            ) | Where-Object { Test-Path ${'$'}_ }

            if (${'$'}refs.Count -lt 4) {
                [Console]::Out.WriteLine('STATUS|Windows WinRT BLE-MIDI metadata unavailable on this OS build.')
                [Console]::Out.Flush()
                exit 0
            }

            ${'$'}csCode = @'
            using System;
            using System.Collections.Generic;
            using System.Linq;
            using System.Threading.Tasks;
            using Windows.Devices.Bluetooth;
            using Windows.Devices.Bluetooth.Advertisement;
            using Windows.Devices.Bluetooth.GenericAttributeProfile;
            using Windows.Devices.Enumeration;
            using Windows.Devices.Midi;
            using Windows.Storage.Streams;

            public class CowDrumsWinRtBleMidi {
                private static readonly Guid BleMidiServiceUuid = new Guid("03B80E5A-EDE8-4B33-A751-6CE34EC4C700");
                private static readonly Guid BleMidiCharUuid = new Guid("7772E5DB-3868-4112-A1A9-F2669D106BF3");
                private static readonly string[] MidiKeywords = new[] {
                    "smc", "m-vave", "mvave", "sinco", "cuvave", "chocolate", "midi",
                    "widi", "akai", "mpk", "mpd", "korg", "roland", "yamaha",
                    "arturia", "novation", "alesis", "nux", "cme", "pad", "drum", "key"
                };

                private readonly object _lock = new object();
                private readonly Dictionary<string, MidiInPort> _openWinRtPorts = new Dictionary<string, MidiInPort>();
                private readonly Dictionary<string, BluetoothLEDevice> _openBleDevices = new Dictionary<string, BluetoothLEDevice>();
                private readonly Dictionary<string, GattCharacteristic> _openBleChars = new Dictionary<string, GattCharacteristic>();
                private readonly Dictionary<string, DeviceEntry> _entries = new Dictionary<string, DeviceEntry>();
                private BluetoothLEAdvertisementWatcher _watcher;

                private class DeviceEntry {
                    public string Id;
                    public string Name;
                    public bool IsBt;
                    public bool IsWinRtMidi;
                    public ulong BleAddress;
                    public string Detail;
                }

                private static void Emit(string line) {
                    lock (typeof(CowDrumsWinRtBleMidi)) {
                        Console.Out.WriteLine(line);
                        Console.Out.Flush();
                    }
                }

                private static bool LooksLikeMidi(string name) {
                    if (string.IsNullOrWhiteSpace(name)) return false;
                    string l = name.ToLowerInvariant();
                    foreach (var kw in MidiKeywords) {
                        if (l.Contains(kw)) return true;
                    }
                    return false;
                }

                public void PublishDevices() {
                    lock (_lock) {
                        Emit("DEV_BEGIN");
                        foreach (var kv in _entries.Values) {
                            bool connected = _openWinRtPorts.ContainsKey(kv.Id) || _openBleDevices.ContainsKey(kv.Id);
                            string safeName = (kv.Name ?? "Bluetooth MIDI").Replace("|", " ");
                            string safeDetail = (kv.Detail ?? "").Replace("|", " ");
                            Emit("DEV|" + kv.Id + "|" + safeName + "|" + (kv.IsBt ? "1" : "0") + "|" + (connected ? "1" : "0") + "|" + safeDetail);
                        }
                        Emit("DEV_END");
                    }
                }

                public void Scan(bool autoConnectPaired) {
                    Task.Run(async () => {
                        try {
                            // 1. Discover all Windows 10/11 WinRT MIDI In Ports (automatically includes paired BLE MIDI!)
                            var selector = MidiInPort.GetDeviceSelector();
                            var midiDevs = await DeviceInformation.FindAllAsync(selector);
                            List<string> toAutoConnect = new List<string>();
                            lock (_lock) {
                                foreach (var d in midiDevs) {
                                    if (string.IsNullOrWhiteSpace(d.Name)) continue;
                                    string id = "winrt_midi:" + d.Id;
                                    bool isBt = d.Id.IndexOf("BTHLE", StringComparison.OrdinalIgnoreCase) >= 0
                                        || d.Name.IndexOf("Bluetooth", StringComparison.OrdinalIgnoreCase) >= 0
                                        || d.Name.IndexOf("BLE", StringComparison.OrdinalIgnoreCase) >= 0
                                        || LooksLikeMidi(d.Name);
                                    _entries[id] = new DeviceEntry {
                                        Id = id,
                                        Name = d.Name,
                                        IsBt = isBt,
                                        IsWinRtMidi = true,
                                        Detail = isBt ? "Windows WinRT BLE-MIDI" : "Windows WinRT MIDI"
                                    };
                                    if (autoConnectPaired && isBt && !_openWinRtPorts.ContainsKey(id)) {
                                        toAutoConnect.Add(id);
                                    }
                                }
                            }

                            // 2. Discover paired Bluetooth LE devices matching MIDI controllers
                            var bleSelector = BluetoothLEDevice.GetDeviceSelectorFromPairingState(true);
                            var pairedBle = await DeviceInformation.FindAllAsync(bleSelector);
                            lock (_lock) {
                                foreach (var d in pairedBle) {
                                    if (!LooksLikeMidi(d.Name)) continue;
                                    string id = "winrt_ble_id:" + d.Id;
                                    if (!_entries.Values.Any(e => e.IsWinRtMidi && string.Equals(e.Name, d.Name, StringComparison.OrdinalIgnoreCase))) {
                                        _entries[id] = new DeviceEntry {
                                            Id = id,
                                            Name = d.Name,
                                            IsBt = true,
                                            IsWinRtMidi = false,
                                            Detail = "Paired Bluetooth LE (Direct GATT)"
                                        };
                                    }
                                }
                            }

                            PublishDevices();

                            foreach (var id in toAutoConnect) {
                                await ConnectAsync(id);
                            }

                            // 3. Start 8-second live BLE Advertisement scan for unpaired/nearby controllers (e.g. M-VAVE SMC-PAD)
                            StartBleWatcher();
                        } catch (Exception ex) {
                            Emit("STATUS|WinRT BLE-MIDI scan warning: " + ex.Message);
                        }
                    });
                }

                private void StartBleWatcher() {
                    try {
                        if (_watcher != null) {
                            try { _watcher.Stop(); } catch {}
                        }
                        _watcher = new BluetoothLEAdvertisementWatcher();
                        _watcher.ScanningMode = BluetoothLEScanningMode.Active;
                        _watcher.Received += (w, args) => {
                            try {
                                string name = args.Advertisement.LocalName;
                                bool hasMidiUuid = args.Advertisement.ServiceUuids.Contains(BleMidiServiceUuid);
                                if (!hasMidiUuid && !LooksLikeMidi(name)) return;
                                if (string.IsNullOrWhiteSpace(name)) name = "BLE MIDI (" + args.BluetoothAddress.ToString("X") + ")";
                                string id = "winrt_ble_addr:" + args.BluetoothAddress;
                                bool changed = false;
                                lock (_lock) {
                                    if (!_entries.ContainsKey(id)) {
                                        _entries[id] = new DeviceEntry {
                                            Id = id,
                                            Name = name,
                                            IsBt = true,
                                            IsWinRtMidi = false,
                                            BleAddress = args.BluetoothAddress,
                                            Detail = hasMidiUuid ? "Nearby BLE MIDI · Tap to connect" : "Nearby MIDI Controller · Tap to connect"
                                        };
                                        changed = true;
                                    }
                                }
                                if (changed) PublishDevices();
                            } catch {}
                        };
                        _watcher.Start();
                        Task.Delay(9000).ContinueWith(_ => {
                            try { _watcher.Stop(); } catch {}
                        });
                    } catch {}
                }

                public void Connect(string id) {
                    Task.Run(async () => await ConnectAsync(id));
                }

                private async Task ConnectAsync(string id) {
                    try {
                        if (id.StartsWith("winrt_midi:")) {
                            string rawId = id.Substring("winrt_midi:".Length);
                            var port = await MidiInPort.FromIdAsync(rawId);
                            if (port == null) {
                                Emit("STATUS|Could not open Windows MIDI port.");
                                return;
                            }
                            port.MessageReceived += (s, e) => {
                                var noteOn = e.Message as MidiNoteOnMessage;
                                if (noteOn != null && noteOn.Velocity > 0) {
                                    Emit("NOTE|" + noteOn.Channel + "|" + noteOn.Note + "|" + noteOn.Velocity);
                                    return;
                                }
                                var cc = e.Message as MidiControlChangeMessage;
                                if (cc != null) {
                                    Emit("CC|" + cc.Channel + "|" + cc.Controller + "|" + cc.ControlValue);
                                    return;
                                }
                                var pb = e.Message as MidiPitchBendChangeMessage;
                                if (pb != null) {
                                    Emit("PB|" + pb.Channel + "|" + pb.Bend);
                                }
                            };
                            lock (_lock) { _openWinRtPorts[id] = port; }
                            Emit("STATUS|Connected Windows Bluetooth MIDI!");
                            PublishDevices();
                            return;
                        }

                        BluetoothLEDevice bleDev = null;
                        if (id.StartsWith("winrt_ble_addr:")) {
                            ulong addr = ulong.Parse(id.Substring("winrt_ble_addr:".Length));
                            bleDev = await BluetoothLEDevice.FromBluetoothAddressAsync(addr);
                        } else if (id.StartsWith("winrt_ble_id:")) {
                            string rawId = id.Substring("winrt_ble_id:".Length);
                            bleDev = await BluetoothLEDevice.FromIdAsync(rawId);
                        }

                        if (bleDev == null) {
                            Emit("STATUS|Could not connect to Bluetooth LE MIDI device.");
                            return;
                        }

                        var servicesRes = await bleDev.GetGattServicesForUuidAsync(BleMidiServiceUuid, BluetoothCacheMode.Uncached);
                        if (servicesRes.Status != GattCommunicationStatus.Success || servicesRes.Services.Count == 0) {
                            bleDev.Dispose();
                            Emit("STATUS|BLE-MIDI service not found on device. Ensure controller is in BT MIDI mode.");
                            return;
                        }

                        var charsRes = await servicesRes.Services[0].GetCharacteristicsForUuidAsync(BleMidiCharUuid, BluetoothCacheMode.Uncached);
                        if (charsRes.Status != GattCommunicationStatus.Success || charsRes.Characteristics.Count == 0) {
                            bleDev.Dispose();
                            Emit("STATUS|BLE-MIDI characteristic not found on device.");
                            return;
                        }

                        var midiChar = charsRes.Characteristics[0];
                        int runningStatus = 0;
                        bool inSysEx = false;
                        midiChar.ValueChanged += (c, args) => {
                            try {
                                var reader = DataReader.FromBuffer(args.CharacteristicValue);
                                byte[] data = new byte[reader.UnconsumedBufferLength];
                                reader.ReadBytes(data);
                                ParseBleMidiPacket(data, ref runningStatus, ref inSysEx);
                            } catch {}
                        };

                        var cccdStatus = await midiChar.WriteClientCharacteristicConfigurationDescriptorAsync(
                            GattClientCharacteristicConfigurationDescriptorValue.Notify);

                        if (cccdStatus != GattCommunicationStatus.Success) {
                            bleDev.Dispose();
                            Emit("STATUS|Failed to enable BLE-MIDI notifications. Try pairing in Windows Bluetooth settings first.");
                            return;
                        }

                        lock (_lock) {
                            _openBleDevices[id] = bleDev;
                            _openBleChars[id] = midiChar;
                        }
                        Emit("STATUS|Connected Direct BLE-MIDI: " + bleDev.Name + " — tap pads or twist knobs!");
                        PublishDevices();
                    } catch (Exception ex) {
                        Emit("STATUS|Bluetooth MIDI connect error: " + ex.Message);
                    }
                }

                private static void ParseBleMidiPacket(byte[] packet, ref int runningStatus, ref bool inSysEx) {
                    if (packet == null || packet.Length < 2 || (packet[0] & 0x80) == 0) return;
                    int i = 1;
                    int n = packet.Length;
                    while (i < n) {
                        int b = packet[i] & 0xFF;
                        if (inSysEx) {
                            if (b == 0xF7) inSysEx = false;
                            i++;
                            continue;
                        }
                        if ((b & 0x80) != 0) {
                            i++;
                            if (i >= n) break;
                            int next = packet[i] & 0xFF;
                            if ((next & 0x80) != 0) {
                                int status = next;
                                i++;
                                if (status >= 0xF8) continue;
                                if (status == 0xF0) { inSysEx = true; runningStatus = 0; continue; }
                                if (status == 0xF7) { inSysEx = false; continue; }
                                if (status >= 0xF1 && status <= 0xF6) {
                                    runningStatus = 0;
                                    if (status == 0xF1 || status == 0xF3) i += 1;
                                    else if (status == 0xF2) i += 2;
                                    continue;
                                }
                                runningStatus = status;
                            }
                        }
                        int st = runningStatus & 0xF0;
                        int ch = runningStatus & 0x0F;
                        if (st == 0x90) {
                            if (i + 1 >= n) break;
                            int note = packet[i] & 0x7F;
                            int vel = packet[i + 1] & 0x7F;
                            i += 2;
                            if (vel > 0) Emit("NOTE|" + ch + "|" + note + "|" + vel);
                        } else if (st == 0xB0) {
                            if (i + 1 >= n) break;
                            int cc = packet[i] & 0x7F;
                            int val = packet[i + 1] & 0x7F;
                            i += 2;
                            Emit("CC|" + ch + "|" + cc + "|" + val);
                        } else if (st == 0xE0) {
                            if (i + 1 >= n) break;
                            int lsb = packet[i] & 0x7F;
                            int msb = packet[i + 1] & 0x7F;
                            i += 2;
                            int bend14 = (msb << 7) | lsb;
                            Emit("PB|" + ch + "|" + bend14);
                        } else if (st == 0x80 || st == 0xA0) {
                            if (i + 1 >= n) break;
                            i += 2;
                        } else if (st == 0xC0 || st == 0xD0) {
                            i += 1;
                        } else {
                            i++;
                        }
                    }
                }

                public void Disconnect(string id) {
                    lock (_lock) {
                        if (_openWinRtPorts.ContainsKey(id)) {
                            try { _openWinRtPorts[id].Dispose(); } catch {}
                            _openWinRtPorts.Remove(id);
                        }
                        if (_openBleDevices.ContainsKey(id)) {
                            try { _openBleDevices[id].Dispose(); } catch {}
                            _openBleDevices.Remove(id);
                            _openBleChars.Remove(id);
                        }
                    }
                    PublishDevices();
                }

                public void CloseAll() {
                    lock (_lock) {
                        if (_watcher != null) { try { _watcher.Stop(); } catch {} }
                        foreach (var p in _openWinRtPorts.Values) { try { p.Dispose(); } catch {} }
                        foreach (var d in _openBleDevices.Values) { try { d.Dispose(); } catch {} }
                        _openWinRtPorts.Clear();
                        _openBleDevices.Clear();
                        _openBleChars.Clear();
                    }
                }
            }
            '@

            try {
                Add-Type -TypeDefinition ${'$'}csCode -ReferencedAssemblies ${'$'}refs -Language CSharp
            } catch {
                [Console]::Out.WriteLine("STATUS|WinRT BLE-MIDI bridge init skipped: ${'$'}(${'$'}_.Exception.Message)")
                [Console]::Out.Flush()
                exit 0
            }

            ${'$'}bridge = New-Object CowDrumsWinRtBleMidi
            ${'$'}bridge.Scan(${'$'}true)

            while (${'$'}true) {
                ${'$'}line = [Console]::In.ReadLine()
                if (${'$'}null -eq ${'$'}line -or ${'$'}line -eq 'QUIT') { break }
                if (${'$'}line -eq 'SCAN') { ${'$'}bridge.Scan(${'$'}false) }
                elseif (${'$'}line -eq 'SCAN_AUTO') { ${'$'}bridge.Scan(${'$'}true) }
                elseif (${'$'}line.StartsWith('CONNECT|')) { ${'$'}bridge.Connect(${'$'}line.Substring(8)) }
                elseif (${'$'}line.StartsWith('DISCONNECT|')) { ${'$'}bridge.Disconnect(${'$'}line.Substring(11)) }
            }
            ${'$'}bridge.CloseAll()
        """.trimIndent()
    }
}
