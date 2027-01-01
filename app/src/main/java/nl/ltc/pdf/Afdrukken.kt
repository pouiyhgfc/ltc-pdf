package nl.ltc.pdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileOutputStream
import nl.ltc.deel.meld

/** Geeft de pdf zoals hij is aan het afdrukscherm van Android. */
fun Context.drukAf(pdf: Uri, naam: String) {
    val zelf = this
    (getSystemService(Context.PRINT_SERVICE) as PrintManager).print(naam, object : PrintDocumentAdapter() {
        override fun onLayout(oud: PrintAttributes?, nieuw: PrintAttributes?, stop: CancellationSignal?, klaar: LayoutResultCallback, extra: Bundle?) =
            klaar.onLayoutFinished(PrintDocumentInfo.Builder(naam).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)

        override fun onWrite(bladen: Array<out PageRange>?, doel: ParcelFileDescriptor, stop: CancellationSignal?, klaar: WriteResultCallback) {
            val gelukt = runCatching { zelf.contentResolver.openInputStream(pdf)!!.use { van -> FileOutputStream(doel.fileDescriptor).use { van.copyTo(it) } } }
            if (gelukt.isSuccess) klaar.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) else klaar.onWriteFailed("This PDF can't be read")
        }
    }, null)
}

/** Opent de pdf in LTC Handtekening. */
fun Context.onderteken(pdf: Uri) {
    val vraag = Intent(Intent.ACTION_SEND).setType(PDF).setPackage("nl.ltc.handtekening").putExtra(Intent.EXTRA_STREAM, pdf).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    vraag.clipData = android.content.ClipData.newRawUri(null, pdf)
    runCatching { startActivity(vraag) }.onFailure { meld(if (it is SecurityException) "The app this PDF came from doesn't allow sharing it" else "Install LTC Signature first") }
}
