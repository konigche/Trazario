package trazario.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Distanciómetro láser por Bluetooth (BLE): Leica DISTO y Bosch GLM. Cada medida llega en metros a [alMedir].
 * Solo se conecta cuando el usuario lo pide; al pausar la app se desconecta y al volver se reconecta solo.
 *
 * Protocolos (comunidad, sin documento oficial; ver docs/SIGUIENTES_PASOS.md §6.5):
 * - Leica DISTO: servicio 3ab10100-…, la distancia llega por indicación en 3ab10101-… como float32 little-endian
 *   en metros. Algunos modelos la mandan en 3ab1010d-… (los primeros 4 bytes, igual).
 * - Bosch GLM (50 C, 50-27 CG, 100 C…): servicio 02a6c0d0-…, característica 02a6c0d1-…; se activa el envío
 *   automático escribiendo C0 55 02 01 00 1A y cada medida llega como C0 55 10 06 … con float32 LE en los bytes 7–10.
 */
@SuppressLint("MissingPermission")
class Distanciometro(private val ctx: Context) {
    companion object {
        private val LEICA = UUID.fromString("3ab10100-f831-4395-b29d-570977d5bf94")
        private val LEICA_DIST = UUID.fromString("3ab10101-f831-4395-b29d-570977d5bf94")
        private val LEICA_BASICA = UUID.fromString("3ab1010d-f831-4395-b29d-570977d5bf94")
        private val BOSCH = UUID.fromString("02a6c0d0-0451-4000-b000-fb3210111989")
        private val BOSCH_CAR = UUID.fromString("02a6c0d1-0451-4000-b000-fb3210111989")
        private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val BOSCH_AUTO = byteArrayOf(0xC0.toByte(), 0x55, 0x02, 0x01, 0x00, 0x1A)
        /** Nombres que anuncian: "DISTO D2 123…", "GLM50C 123…", "Bosch GLM…". */
        fun pareceLaser(nombre: String?) = nombre != null && Regex("(?i)disto|glm|plr ?\\d|bosch").containsMatchIn(nombre)
    }

    var alMedir: (Double) -> Unit = {}
    /** Cambio de estado legible ("Buscando…", "Conectado: DISTO D2", "Desconectado"). */
    var alEstado: (String) -> Unit = {}
    var estado = "Sin conectar"; private set(v) { field = v; principal.post { alEstado(v) } }
    var conectado = false; private set
    /** Dirección del último aparato (para reconectar al volver a la app sin buscar otra vez). */
    var direccion: String? = null; private set
    private var nombre = ""

    private val principal = Handler(Looper.getMainLooper())
    private val adaptador: BluetoothAdapter? get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private var gatt: BluetoothGatt? = null
    private var buscando = false
    private val pendientes = ArrayDeque<() -> Unit>()
    private var ocupado = false
    private var ultima = 0.0; private var ultimaT = 0L

    fun hayBluetooth() = adaptador != null
    fun encendido() = adaptador?.isEnabled == true

    /** Busca un distanciómetro cercano 20 s y se conecta al primero que encuentra. */
    fun buscar() {
        val a = adaptador ?: run { estado = "Este equipo no tiene Bluetooth"; return }
        if (!a.isEnabled) { estado = "Enciende el Bluetooth"; return }
        desconectar(false)
        val sc = a.bluetoothLeScanner ?: run { estado = "No se puede buscar"; return }
        buscando = true; estado = "Buscando… enciende el láser y su Bluetooth"
        try { sc.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), escaneo) }
        catch (e: Exception) { buscando = false; estado = "No se pudo buscar"; Registro.log("BLE startScan: $e"); return }
        principal.postDelayed(finBusqueda, 20_000)
    }
    private val finBusqueda = Runnable { if (buscando) { pararBusqueda()
        // con los permisos de antes (variante Viwoods), Android solo encuentra aparatos con la ubicación encendida
        estado = "No se encontró ningún distanciómetro" + (if (ctx.applicationInfo.targetSdkVersion < 31) " · revisa que la ubicación esté encendida" else "") } }
    private fun pararBusqueda() { if (!buscando) return; buscando = false; principal.removeCallbacks(finBusqueda)
        try { adaptador?.bluetoothLeScanner?.stopScan(escaneo) } catch (_: Exception) {} }

    private val escaneo = object : ScanCallback() {
        override fun onScanResult(tipo: Int, r: ScanResult) {
            val uuids = r.scanRecord?.serviceUuids?.map { it.uuid } ?: emptyList()
            val n = r.scanRecord?.deviceName ?: try { r.device.name } catch (_: Exception) { null }
            if (!buscando || !(LEICA in uuids || BOSCH in uuids || pareceLaser(n))) return
            pararBusqueda(); conectar(r.device, n ?: "distanciómetro")
        }
        override fun onScanFailed(codigo: Int) { buscando = false; estado = "No se pudo buscar ($codigo)" }
    }

    /** Vuelve a conectar al último aparato (al regresar a la app). */
    fun reconectar() {
        val d = direccion ?: return; val a = adaptador ?: return
        if (conectado || gatt != null || !a.isEnabled) return
        try { conectar(a.getRemoteDevice(d), nombre) } catch (e: Exception) { Registro.log("BLE reconectar: $e") }
    }

    private fun conectar(d: BluetoothDevice, n: String) {
        nombre = n; direccion = d.address; estado = "Conectando con $n…"
        gatt = if (Build.VERSION.SDK_INT >= 23) d.connectGatt(ctx, false, llamadas, BluetoothDevice.TRANSPORT_LE) else d.connectGatt(ctx, false, llamadas)
    }

    /** Desconecta; con [olvidar] ya no se reconecta solo. */
    fun desconectar(olvidar: Boolean = true) {
        pararBusqueda()
        try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) {}
        gatt = null; conectado = false; pendientes.clear(); ocupado = false
        if (olvidar) { direccion = null; estado = "Sin conectar" }
    }

    // Las operaciones GATT van de una en una (Android descarta las que llegan mientras otra sigue en curso).
    private fun encolar(op: () -> Unit) { pendientes.addLast(op); siguiente() }
    private fun siguiente() { if (ocupado) return; val op = pendientes.removeFirstOrNull() ?: return; ocupado = true; op() }
    private fun listo() { ocupado = false; siguiente() }

    private val llamadas = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, nuevo: Int) {
            if (nuevo == BluetoothProfile.STATE_CONNECTED) { estado = "Conectando con $nombre…"; g.discoverServices() }
            else if (nuevo == BluetoothProfile.STATE_DISCONNECTED) {
                conectado = false; try { g.close() } catch (_: Exception) {}; if (gatt === g) gatt = null
                pendientes.clear(); ocupado = false
                if (direccion != null) estado = "Desconectado · se reconecta al volver a la app"
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            val leica = g.getService(LEICA); val bosch = g.getService(BOSCH)
            when {
                leica != null -> for (u in listOf(LEICA_DIST, LEICA_BASICA)) leica.getCharacteristic(u)?.let { c -> encolar { suscribir(g, c) } }
                bosch != null -> bosch.getCharacteristic(BOSCH_CAR)?.let { c -> encolar { suscribir(g, c) }; encolar { escribir(g, c, BOSCH_AUTO) } }
                else -> { estado = "$nombre no es un distanciómetro conocido"; desconectar(); return }
            }
            encolar { conectado = true; estado = "Conectado: $nombre"; listo() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, st: Int) = listo()
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, st: Int) = listo()

        @Deprecated("API < 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { @Suppress("DEPRECATION") recibir(c.uuid, c.value ?: return) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) = recibir(c.uuid, v)
    }

    @Suppress("DEPRECATION")
    private fun suscribir(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
        g.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(CCCD) ?: run { listo(); return }
        val v = if (c.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= 33) { if (g.writeDescriptor(d, v) != 0) listo() }
        else { d.value = v; if (!g.writeDescriptor(d)) listo() }
    }

    @Suppress("DEPRECATION")
    private fun escribir(g: BluetoothGatt, c: BluetoothGattCharacteristic, b: ByteArray) {
        if (Build.VERSION.SDK_INT >= 33) { if (g.writeCharacteristic(c, b, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) != 0) listo() }
        else { c.value = b; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; if (!g.writeCharacteristic(c)) listo() }
    }

    private fun recibir(u: UUID, v: ByteArray) {
        val m = when (u) {
            LEICA_DIST, LEICA_BASICA -> if (v.size >= 4) ByteBuffer.wrap(v, 0, 4).order(ByteOrder.LITTLE_ENDIAN).float.toDouble() else null
            BOSCH_CAR -> if (v.size >= 11 && v[0] == 0xC0.toByte() && v[1] == 0x55.toByte() && v[2] == 0x10.toByte() && v[3] == 0x06.toByte())
                ByteBuffer.wrap(v, 7, 4).order(ByteOrder.LITTLE_ENDIAN).float.toDouble() else null
            else -> null
        } ?: return
        if (!m.isFinite() || m <= 0.0 || m > 300.0) return
        // un mismo disparo puede llegar por dos características: se toma una vez
        val t = System.currentTimeMillis()
        if (Math.abs(m - ultima) < 5e-4 && t - ultimaT < 800) return
        ultima = m; ultimaT = t
        Registro.log("Láser: $m m")
        principal.post { alMedir(m) }
    }
}
