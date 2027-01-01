package nl.ltc.pdf

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.SparseArray
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.Highlight
import androidx.pdf.PdfDocument
import androidx.pdf.PdfPasswordException
import androidx.pdf.PdfRect
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.centerPoint
import androidx.pdf.compose.PdfViewer
import androidx.pdf.compose.PdfViewerState
import androidx.pdf.compose.rememberPdfViewerState
import androidx.pdf.content.PageMatchBounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.ltc.deel.Blad
import nl.ltc.deel.Document
import nl.ltc.deel.HoofdKnop
import nl.ltc.deel.Knop
import nl.ltc.deel.Kop
import nl.ltc.deel.Leeg
import nl.ltc.deel.LeesGeheugen
import nl.ltc.deel.LtcActivity
import nl.ltc.deel.LtcKleuren
import nl.ltc.deel.MenuBlad
import nl.ltc.deel.MenuRegel
import nl.ltc.deel.TekstVeld
import nl.ltc.deel.ZoekKop
import nl.ltc.deel.deel
import nl.ltc.deel.document
import nl.ltc.deel.leesDocument
import nl.ltc.deel.openElders
import nl.ltc.deel.toonLtc
import nl.ltc.deel.R as Deel

/** Wat er met de pdf aan de hand is. */
private sealed interface Staat {
    data object Laadt : Staat
    class Open(val pdf: PdfDocument) : Staat
    class Wachtwoord(val fout: Boolean) : Staat
    data object Kapot : Staat
}

/** Laat één pdf zien: uit LTC PDF zelf, of uit een andere app via Openen met of Delen. */
class LeesActivity : LtcActivity() {
    private var staat by mutableStateOf<Staat>(Staat.Laadt)
    private var wat by mutableStateOf<Document?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.document() ?: return finish()
        open(uri, null)
        toonLtc {
            Column(Modifier.fillMaxSize().background(LtcKleuren.vlak0)) {
                val nu = staat
                val document = wat
                if (nu is Staat.Open && document != null) Lezer(nu.pdf, document, ::finish)
                else {
                    Kop(document?.titel.orEmpty(), ::finish)
                    when (nu) {
                        Staat.Kapot -> Leeg("This PDF won't open", "It may be damaged, not fully downloaded, or no longer there.", "Try another app") { openElders(uri, PDF) }
                        is Staat.Wachtwoord -> Wachtwoord(nu.fout) { open(uri, it) }
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LtcKleuren.accent) }
                    }
                }
            }
        }
    }

    private fun open(uri: Uri, wachtwoord: String?) {
        staat = Staat.Laadt
        lifecycleScope.launch {
            if (wat == null) wat = withContext(Dispatchers.IO) { leesDocument(uri) }
            staat = try {
                Staat.Open(SandboxedPdfLoader(applicationContext, Dispatchers.IO).openDocument(uri, wachtwoord))
            } catch (e: CancellationException) {
                throw e
            } catch (_: PdfPasswordException) {
                Staat.Wachtwoord(fout = wachtwoord != null)
            } catch (_: Exception) {
                Staat.Kapot // de bibliotheek kent veel soorten fouten; voor de lezer is het er één
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        (staat as? Staat.Open)?.pdf?.close()
    }
}

@Composable
private fun Wachtwoord(fout: Boolean, onOpen: (String) -> Unit) {
    var woord by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), modifier = Modifier.fillMaxSize().padding(30.dp)) {
        Text(if (fout) "That password is wrong" else "This PDF has a password", style = MaterialTheme.typography.titleLarge, color = LtcKleuren.tekst)
        TekstVeld(woord, { woord = it }, "Password", meteen = true, onKlaar = { onOpen(woord) })
        HoofdKnop("Open", { onOpen(woord) }, aan = woord.isNotEmpty())
    }
}

/** Alle treffers op volgorde, met per treffer de vakken op de bladzijde (een woord kan over twee regels lopen). */
private fun treffers(gevonden: SparseArray<List<PageMatchBounds>>): List<List<PdfRect>> = buildList {
    for (i in 0 until gevonden.size()) for (treffer in gevonden.valueAt(i)) {
        add(treffer.bounds.map { PdfRect(gevonden.keyAt(i), it.left, it.top, it.right, it.bottom) })
    }
}.filter { it.isNotEmpty() }

/** Wit wordt donkergrijs en zwart wordt lichtgrijs: rustiger in het donker dan hard wit op zwart. */
private val NACHT = android.graphics.RenderEffect.createColorFilterEffect(
    android.graphics.ColorMatrixColorFilter(
        floatArrayOf(
            -0.82f, 0f, 0f, 0f, 228f,
            0f, -0.82f, 0f, 0f, 228f,
            0f, 0f, -0.82f, 0f, 228f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
).asComposeRenderEffect()

@OptIn(ExperimentalPdfApi::class)
@Composable
private fun Lezer(pdf: PdfDocument, document: Document, onTerug: () -> Unit) {
    val context = LocalContext.current
    val geheugen = remember { LeesGeheugen.van(context) }
    val kijker = rememberPdfViewerState()
    val werk = rememberCoroutineScope()
    val instelling = remember { context.getSharedPreferences("lezer", Context.MODE_PRIVATE) }
    var nacht by remember { mutableStateOf(instelling.getBoolean("nacht", false)) }
    var vraag by remember { mutableStateOf<String?>(null) }
    var gevonden by remember { mutableStateOf<List<List<PdfRect>>?>(null) }
    var welke by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var naarBlad by remember { mutableStateOf(false) }
    var geladen by remember { mutableStateOf(false) }
    var maat by remember { mutableStateOf(IntSize.Zero) }

    /** De bladzijde midden in beeld; valt het midden net tussen twee bladzijden, dan de bovenste. */
    fun midden(): Int {
        kijker.firstVisiblePageOffset // ook opnieuw kijken als je binnen een bladzijde schuift
        return kijker.visibleOffsetToPdfPoint(Offset(maat.width / 2f, maat.height / 2f))?.pageNum ?: kijker.firstVisiblePage
    }
    LaunchedEffect(geladen) {
        if (!geladen) return@LaunchedEffect
        val blad = geheugen[document.sleutel]?.plek?.toIntOrNull() ?: 0
        if (blad in 1 until pdf.pageCount) kijker.scrollToPage(blad)
        snapshotFlow { midden() }.collectLatest {
            delay(400)
            geheugen.onthoud(document.sleutel, it.toString(), if (pdf.pageCount > 1) it / (pdf.pageCount - 1f) else 0f)
        }
    }
    Zoeken(pdf, vraag, kijker, gevonden, welke, nacht) { uitslag, eerste -> gevonden = uitslag; welke = eerste }

    fun stap(n: Int) { gevonden?.takeIf { it.isNotEmpty() }?.let { welke = (welke + n).mod(it.size) } }
    BackHandler(vraag != null) { vraag = null }

    if (vraag != null) ZoekKop(vraag.orEmpty(), "Search this PDF", { vraag = it }, { vraag = null }) {
        val n = gevonden?.size
        if (n != null) Text(if (n == 0) "0" else "${welke + 1}/$n", style = MaterialTheme.typography.labelMedium, color = LtcKleuren.neutraal, modifier = Modifier.widthIn(min = 30.dp).padding(start = 8.dp))
        Knop(Deel.drawable.ic_omhoog, "Previous result", { stap(-1) }, aan = (n ?: 0) > 0)
        Knop(Deel.drawable.ic_omlaag, "Next result", { stap(1) }, aan = (n ?: 0) > 0)
    } else Kop(document.titel, onTerug) {
        Knop(Deel.drawable.ic_zoeken, "Search in the PDF", { vraag = "" })
        Knop(if (nacht) Deel.drawable.ic_zon else Deel.drawable.ic_maan, if (nacht) "Light pages" else "Dark pages", { nacht = !nacht; instelling.edit { putBoolean("nacht", nacht) } })
        Knop(Deel.drawable.ic_meer, "More", { menu = true })
    }
    Box(Modifier.fillMaxSize().clipToBounds()) {
        PdfViewer(
            pdf, kijker,
            Modifier.fillMaxSize().navigationBarsPadding().onSizeChanged { maat = it }.graphicsLayer { renderEffect = if (nacht) NACHT else null },
            onFirstContentLoad = { geladen = true },
        )
        val blad by remember { derivedStateOf { midden() } }
        if (geladen) Text(
            "${blad + 1} of ${pdf.pageCount}",
            style = MaterialTheme.typography.labelMedium,
            color = LtcKleuren.tekst,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp).background(LtcKleuren.vlak0.copy(alpha = 0.7f), androidx.compose.foundation.shape.CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
    if (menu) MenuBlad("", { menu = false }, listOf(
        MenuRegel("Go to page", Deel.drawable.ic_lijst) { naarBlad = true },
        MenuRegel("Sign", Deel.drawable.ic_handtekening) { context.onderteken(document.uri) },
        MenuRegel("Share", Deel.drawable.ic_delen) { context.deel(document.uri, PDF) },
        MenuRegel("Print", Deel.drawable.ic_document) { context.drukAf(document.uri, document.naam) },
        MenuRegel("Open in another app", Deel.drawable.ic_extern) { context.openElders(document.uri, PDF) },
    ))
    if (naarBlad) {
        var getal by remember { mutableStateOf("") }
        val blad = getal.toIntOrNull()?.takeIf { it in 1..pdf.pageCount }
        val ga = { if (blad != null) { naarBlad = false; werk.launch { kijker.scrollToPage(blad - 1) } } }
        Blad("Go to page", { naarBlad = false }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 22.dp)) {
                TekstVeld(getal, { getal = it.filter(Char::isDigit) }, "1 to ${pdf.pageCount}", getal = true, meteen = true, onKlaar = { ga() })
                HoofdKnop("Go", { ga() }, Modifier.fillMaxWidth(), aan = blad != null)
            }
        }
    }
}

/** Zoekt pas als je even stopt met typen, en springt naar de eerste treffer vanaf waar je bent. */
@OptIn(ExperimentalPdfApi::class)
@Composable
private fun Zoeken(pdf: PdfDocument, vraag: String?, kijker: PdfViewerState, gevonden: List<List<PdfRect>>?, welke: Int, nacht: Boolean, onUitslag: (List<List<PdfRect>>?, Int) -> Unit) {
    LaunchedEffect(vraag) {
        if (vraag.isNullOrBlank()) return@LaunchedEffect onUitslag(null, 0)
        delay(350)
        val uitslag = runCatching { treffers(pdf.searchDocument(vraag.trim(), 0 until pdf.pageCount)) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        onUitslag(uitslag, uitslag.indexOfFirst { it.first().pageNum >= kijker.firstVisiblePage }.coerceAtLeast(0))
    }
    LaunchedEffect(gevonden, welke, nacht) {
        // op donkere bladzijden worden ook deze kleuren omgedraaid; dit zijn de kleuren die dan weer oranje en geel worden
        val deze = if (nacht) 0xCC0064A8.toInt() else 0xAAE8925A.toInt()
        val andere = if (nacht) 0x770012B6 else 0x66FFD54F
        kijker.setHighlights(gevonden.orEmpty().flatMapIndexed { i, vakken -> vakken.map { Highlight(it, if (i == welke) deze else andere) } })
        gevonden?.getOrNull(welke)?.let { kijker.scrollToPosition(it.first().centerPoint) }
    }
}
