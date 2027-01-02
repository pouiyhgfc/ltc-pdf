package nl.ltc.pdf

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import nl.ltc.deel.ALLE_BESTANDEN
import nl.ltc.deel.UpdateRegel
import nl.ltc.deel.Balk
import nl.ltc.deel.Document
import nl.ltc.deel.Knop
import nl.ltc.deel.Kop
import nl.ltc.deel.Kopje
import nl.ltc.deel.Leeg
import nl.ltc.deel.LeesGeheugen
import nl.ltc.deel.LtcActivity
import nl.ltc.deel.LtcKleuren
import nl.ltc.deel.MapKeuze
import nl.ltc.deel.MappenScherm
import nl.ltc.deel.MenuBlad
import nl.ltc.deel.MenuRegel
import nl.ltc.deel.MetAlleBestanden
import nl.ltc.deel.Plaatje
import nl.ltc.deel.Rij
import nl.ltc.deel.ZoekKop
import nl.ltc.deel.deel
import nl.ltc.deel.grootteTekst
import nl.ltc.deel.leesDocumenten
import nl.ltc.deel.magMap
import nl.ltc.deel.mapNaam
import nl.ltc.deel.meld
import nl.ltc.deel.momentTekst
import nl.ltc.deel.past
import nl.ltc.deel.prullenbak
import nl.ltc.deel.toonLtc
import nl.ltc.deel.wijzigingen
import nl.ltc.deel.R as Deel

const val PDF = "application/pdf"

class MainActivity : LtcActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        toonLtc {
            MetAlleBestanden("LTC PDF", "Android only shows PDFs to apps with access to all files. Turn that on in the next screen and go back. Your PDFs never leave your phone.") { PdfLijst() }
        }
    }
}

class PdfModel(app: Application) : AndroidViewModel(app) {
    /** null zolang er nog niet gelezen is */
    val alles = MutableStateFlow<List<Document>?>(null)
    val keuze = MapKeuze(app, mapOf("" to true))
    val geheugen = LeesGeheugen.van(app)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val lezer = app.contentResolver
            alles.value = lezer.leesDocumenten(".pdf")
            lezer.wijzigingen(ALLE_BESTANDEN).collect { alles.value = lezer.leesDocumenten(".pdf") }
        }
    }
}

private fun Context.openPdf(wat: Document) = startActivity(Intent(this, LeesActivity::class.java).setData(wat.uri))

@Composable
private fun PdfLijst(model: PdfModel = viewModel()) {
    val context = LocalContext.current
    val alles by model.alles.collectAsStateWithLifecycle()
    val regels by model.keuze.regels.collectAsStateWithLifecycle()
    val plekken by model.geheugen.plekken.collectAsStateWithLifecycle()
    var zoekt by rememberSaveable { mutableStateOf<String?>(null) }
    var mappenOpen by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Document?>(null) }
    var weg by remember { mutableStateOf<Document?>(null) }
    LaunchedEffect(weg) { if (weg != null) { delay(8_000); weg = null } }
    BackHandler(zoekt != null) { zoekt = null }

    val zichtbaar = remember(alles, regels) { alles.orEmpty().filter { magMap(it.map, regels) } }
    val lijst = remember(zichtbaar, zoekt) { zichtbaar.filter { zoekt.isNullOrBlank() || past(zoekt.orEmpty(), it.naam, mapNaam(it.map)) } }
    // ook uit mappen die uit staan: je hebt hem zelf geopend
    val laatst = remember(alles, plekken) { alles.orEmpty().filter { it.sleutel in plekken }.distinctBy { it.sleutel }.sortedByDescending { plekken[it.sleutel]?.wanneer }.take(10) }

    Box(Modifier.fillMaxSize().background(LtcKleuren.vlak0)) {
        Column {
            if (zoekt != null) ZoekKop(zoekt.orEmpty(), "Search for a PDF", { zoekt = it }, { zoekt = null })
            else Kop("PDFs") {
                Knop(Deel.drawable.ic_zoeken, "Search", { zoekt = "" })
                Knop(Deel.drawable.ic_instellingen, "Settings", { mappenOpen = true })
            }
            UpdateRegel()
            when {
                alles == null -> Unit
                zichtbaar.isEmpty() && laatst.isEmpty() -> Leeg("No PDFs yet", "A PDF you download or get in WhatsApp shows up here.", if (alles.isNullOrEmpty()) null else "Choose folders") { mappenOpen = true }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
                    if (zoekt == null && laatst.isNotEmpty()) item(key = "laatst") {
                        Kopje("Recently opened")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                            items(laatst, key = { it.sleutel }) { pdf ->
                                Column(Modifier.width(112.dp).clip(RoundedCornerShape(10.dp)).clickable { context.openPdf(pdf) }) {
                                    Voorkant(pdf, 112.dp, 150.dp)
                                    Text(pdf.titel, style = MaterialTheme.typography.labelMedium, color = LtcKleuren.tekst, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 6.dp))
                                }
                            }
                        }
                        Kopje("All")
                    }
                    if (lijst.isEmpty()) item { Text("Nothing found", style = MaterialTheme.typography.bodyMedium, color = LtcKleuren.neutraal, modifier = Modifier.padding(18.dp)) }
                    items(lijst, key = { it.uri.toString() }) { pdf ->
                        Rij(
                            titel = pdf.titel,
                            onder = "${mapNaam(pdf.map)} · ${grootteTekst(context, pdf.grootte)} · ${momentTekst(pdf.gewijzigd)}",
                            titelRegels = 2,
                            onClick = { context.openPdf(pdf) },
                            onMeer = { menu = pdf },
                            links = { Voorkant(pdf, 42.dp, 56.dp) },
                        )
                    }
                }
            }
        }
        weg?.let { pdf ->
            Balk("Moved to trash", "Undo", Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                if (!context.contentResolver.prullenbak(pdf.uri, weg = false)) context.meld("Couldn't undo. Look in the trash of your file manager.")
                weg = null
            }
        }
        if (mappenOpen) {
            BackHandler { mappenOpen = false }
            val aantallen = remember(alles) { alles.orEmpty().groupingBy { it.map }.eachCount() }
            MappenScherm(model.keuze, aantallen, "PDF" to "PDFs", "Turn a folder off if you don't want its PDFs in the list.", metVerwijderRecht = false) { mappenOpen = false }
        }
    }
    menu?.let { pdf ->
        MenuBlad(pdf.titel, { menu = null }, buildList {
            add(MenuRegel("Sign", Deel.drawable.ic_handtekening) { context.onderteken(pdf.uri) })
            add(MenuRegel("Share", Deel.drawable.ic_delen) { context.deel(pdf.uri, PDF) })
            if (pdf.sleutel in plekken) add(MenuRegel("Remove from Recently opened", Deel.drawable.ic_sluiten) { model.geheugen.vergeet(pdf.sleutel) })
            add(MenuRegel("Move to trash", Deel.drawable.ic_verwijderen) { if (context.contentResolver.prullenbak(pdf.uri, weg = true)) weg = pdf else context.meld("This file can't be deleted") })
        })
    }
}

@Composable
private fun Voorkant(pdf: Document, breed: Dp, hoog: Dp) {
    val punten = if (breed > 60.dp) 330 else 130
    Plaatje("${pdf.sleutel}-$punten", Modifier.width(breed).height(hoog).clip(RoundedCornerShape(if (breed > 60.dp) 10.dp else 6.dp)), anders = { Icon(painterResource(Deel.drawable.ic_document), null, tint = LtcKleuren.neutraal, modifier = Modifier.size(24.dp)) }) { it.voorkant(pdf, punten) }
}

private fun Context.voorkant(pdf: Document, breed: Int): Bitmap? = contentResolver.openFileDescriptor(pdf.uri, "r")?.use { bestand ->
    PdfRenderer(bestand).use { lezer ->
        lezer.openPage(0).use { blad ->
            Bitmap.createBitmap(breed, (breed * blad.height / blad.width).coerceIn(1, breed * 3), Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                blad.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }
}
