package app.snore

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import app.snore.core.BraceletProtocol
import app.snore.core.VibrationPattern
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

enum class BraceletStatus(val text: String) {
    NOT_PAIRED("Браслет не добавлен"),
    NO_PERMISSION("Нет разрешения на Bluetooth"),
    BT_OFF("Bluetooth выключен"),
    SEARCHING("Ищу браслет рядом"),
    CONNECTING("Подключаюсь"),
    CONNECTED("Подключён"),
    AUTH_FAILED("Браслет отклонил ключ. Добавьте его заново"),
    INCOMPATIBLE("Это не браслет Snore (нет нужных характеристик)"),
}

/** Разрешения, нужные для поиска и подключения по BLE. */
object BlePerms {
    fun required(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun granted(context: Context) = required().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Единственное BLE-соединение с браслетом. Держится, пока есть хотя бы один "держатель"
 * ([acquire]/[release]): сервис прослушивания или открытый экран "Браслет". Всё выполняется на главном потоке.
 */
@SuppressLint("MissingPermission")
object BraceletLink {
    private const val TAG = "BraceletLink"
    private const val SCAN_MS = 20_000L
    private const val RETRY_MS = 8_000L

    val status = MutableStateFlow(BraceletStatus.NOT_PAIRED)
    val battery = MutableStateFlow<Int?>(null)

    private val main = Handler(Looper.getMainLooper())
    private val timers = Handler(Looper.getMainLooper()) // только отложенные таймеры, их можно сбрасывать целиком
    private var app: Context? = null
    private var refs = 0
    private var gatt: BluetoothGatt? = null
    private var command: BluetoothGattCharacteristic? = null
    private var scanning = false
    private var scanner: android.bluetooth.le.BluetoothLeScanner? = null
    private var generation = 0 // растёт при каждом restart/stop, чтобы старые колбэки молчали

    fun acquire(context: Context) {
        main.post {
            app = context.applicationContext
            refs++
            if (refs == 1) start()
        }
    }

    fun release() {
        main.post {
            if (refs > 0) refs--
            if (refs == 0) stop()
        }
    }

    /** После смены браслета: переподключиться к новому. */
    fun restart() {
        main.post {
            if (refs > 0) {
                stop()
                start()
            }
        }
    }

    /** true, если команда ушла на браслет. Иначе вызывающий может вибрировать телефоном. */
    fun send(level: Int, pattern: VibrationPattern = SettingsStore.pattern.value): Boolean {
        val g = gatt ?: return false
        val c = command ?: return false
        if (status.value != BraceletStatus.CONNECTED) return false
        @Suppress("DEPRECATION")
        c.value = BraceletProtocol.command(level, pattern)
        @Suppress("DEPRECATION")
        return g.writeCharacteristic(c)
    }

    // ------------------------------------------------------------------ внутреннее

    private fun start() {
        val ctx = app ?: return
        val pairing = BraceletStore.paired.value
        if (pairing == null) { status.value = BraceletStatus.NOT_PAIRED; return }
        if (!BlePerms.granted(ctx)) { status.value = BraceletStatus.NO_PERMISSION; return }
        val adapter: BluetoothAdapter? = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            status.value = BraceletStatus.BT_OFF
            scheduleRetry()
            return
        }
        val gen = ++generation
        status.value = BraceletStatus.SEARCHING
        battery.value = null
        val sc = adapter.bluetoothLeScanner ?: run { scheduleRetry(); return }
        scanner = sc
        val filter = ScanFilter.Builder().setDeviceName(pairing.advertisedName).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        try {
            sc.startScan(listOf(filter), settings, scanCallback)
            scanning = true
        } catch (e: Exception) {
            Log.w(TAG, "startScan failed", e)
            scheduleRetry()
            return
        }
        // Если за SCAN_MODE время браслет не нашёлся, отдыхаем и пробуем снова.
        timers.postDelayed({
            if (gen == generation && scanning) {
                stopScan()
                scheduleRetry()
            }
        }, SCAN_MS)
    }

    private fun stop() {
        generation++
        timers.removeCallbacksAndMessages(null)
        stopScan()
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
        command = null
        battery.value = null
        status.value = if (BraceletStore.paired.value == null) BraceletStatus.NOT_PAIRED else BraceletStatus.SEARCHING
    }

    private fun stopScan() {
        if (scanning) {
            runCatching { scanner?.stopScan(scanCallback) }
            scanning = false
        }
    }

    private fun scheduleRetry(delayMs: Long = RETRY_MS) {
        val gen = generation
        timers.postDelayed({
            if (gen == generation && refs > 0) {
                stop()
                start()
            }
        }, delayMs)
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            main.post {
                if (!scanning) return@post
                stopScan()
                connect(result.device)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "scan failed: $errorCode")
            main.post { scanning = false; scheduleRetry() }
        }
    }

    private fun connect(device: BluetoothDevice) {
        val ctx = app ?: return
        status.value = BraceletStatus.CONNECTING
        val gen = generation
        gatt = device.connectGatt(ctx, false, GattCallback(gen), BluetoothDevice.TRANSPORT_LE)
    }

    private class GattCallback(private val gen: Int) : BluetoothGattCallback() {
        private fun alive() = gen == generation

        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
            main.post {
                if (!alive()) { runCatching { g.close() }; return@post }
                if (newState == BluetoothProfile.STATE_CONNECTED && st == BluetoothGatt.GATT_SUCCESS) {
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED || st != BluetoothGatt.GATT_SUCCESS) {
                    val keepStatus = status.value == BraceletStatus.AUTH_FAILED || status.value == BraceletStatus.INCOMPATIBLE
                    runCatching { g.close() }
                    if (gatt === g) gatt = null
                    command = null
                    battery.value = null
                    if (!keepStatus) {
                        status.value = BraceletStatus.SEARCHING
                        scheduleRetry(3_000)
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            main.post {
                if (!alive()) return@post
                val svc = g.getService(UUID.fromString(BraceletProtocol.SERVICE))
                val cmd = svc?.getCharacteristic(UUID.fromString(BraceletProtocol.COMMAND))
                val chal = svc?.getCharacteristic(UUID.fromString(BraceletProtocol.CHALLENGE))
                val authChar = svc?.getCharacteristic(UUID.fromString(BraceletProtocol.AUTH))
                if (st != BluetoothGatt.GATT_SUCCESS || cmd == null || chal == null || authChar == null) {
                    status.value = BraceletStatus.INCOMPATIBLE
                    g.disconnect()
                    return@post
                }
                command = cmd
                g.readCharacteristic(chal)
            }
        }

        @Suppress("DEPRECATION")
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, st: Int) {
            val value = c.value
            main.post {
                if (!alive()) return@post
                when (c.uuid.toString().lowercase()) {
                    BraceletProtocol.CHALLENGE -> {
                        val pairing = BraceletStore.paired.value
                        if (st != BluetoothGatt.GATT_SUCCESS || value == null || pairing == null) {
                            g.disconnect(); return@post
                        }
                        val auth = g.getService(UUID.fromString(BraceletProtocol.SERVICE))
                            ?.getCharacteristic(UUID.fromString(BraceletProtocol.AUTH)) ?: run { g.disconnect(); return@post }
                        auth.value = BraceletProtocol.authResponse(pairing.keyHex, value)
                        g.writeCharacteristic(auth)
                    }
                    BraceletProtocol.BATTERY_LEVEL -> {
                        if (st == BluetoothGatt.GATT_SUCCESS && value != null && value.isNotEmpty()) {
                            battery.value = (value[0].toInt() and 0xFF).coerceIn(0, 100)
                        }
                        status.value = BraceletStatus.CONNECTED
                    }
                }
            }
        }

        @Suppress("DEPRECATION")
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, st: Int) {
            main.post {
                if (!alive()) return@post
                if (c.uuid.toString().lowercase() != BraceletProtocol.AUTH) return@post
                if (st != BluetoothGatt.GATT_SUCCESS) {
                    status.value = BraceletStatus.AUTH_FAILED
                    g.disconnect()
                    return@post
                }
                val batt = g.getService(UUID.fromString(BraceletProtocol.BATTERY_SERVICE))
                    ?.getCharacteristic(UUID.fromString(BraceletProtocol.BATTERY_LEVEL))
                if (batt != null) g.readCharacteristic(batt) else status.value = BraceletStatus.CONNECTED
            }
        }
    }
}

/**
 * [Bracelet] через BLE-соединение [BraceletLink]. Пока браслет не подключён (или не добавлен),
 * вибрирует сам телефон, если это включено в настройках.
 */
class LinkBracelet(context: Context) : Bracelet {
    private val phone = PhoneBracelet(context)

    init { BraceletLink.acquire(context) }

    override fun vibrate(level: Int) {
        if (!BraceletLink.send(level)) phone.vibrate(level)
    }

    override fun close() = BraceletLink.release()
}
