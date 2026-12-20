package app.snore

import android.content.Context
import app.snore.core.BraceletProtocol
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Открывает сканер QR (Google Code Scanner). Верный код сохраняется как единственный браслет,
 * [onPaired] вызывается после сохранения, [onMessage] получает текст для показа пользователю.
 */
fun scanBraceletQr(context: Context, onPaired: () -> Unit, onMessage: (String) -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    GmsBarcodeScanning.getClient(context, options).startScan()
        .addOnSuccessListener { barcode ->
            val pairing = BraceletProtocol.parseQr(barcode.rawValue ?: "")
            if (pairing == null) {
                onMessage("Это не QR-код браслета Snore")
            } else {
                BraceletStore.save(pairing)
                BraceletLink.restart()
                onMessage("Браслет ${pairing.advertisedName} добавлен")
                onPaired()
            }
        }
        .addOnFailureListener {
            onMessage("Не удалось открыть сканер QR: ${it.message ?: "нужны сервисы Google Play"}")
        }
}
