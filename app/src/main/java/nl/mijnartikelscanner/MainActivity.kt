package nl.mijnartikelscanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

data class Article(val ean: String, val articleNo: String, val location: String, val description: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ScannerApp() } }
    }
}

@Composable
fun ScannerApp() {
    val context = LocalContext.current
    var articles by remember { mutableStateOf(loadArticles(context)) }
    var selected by remember { mutableStateOf<Article?>(null) }
    var scannedEan by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf(if (articles.isEmpty()) "Laad eerst je Excel-bestand met artikelen." else "Klaar om te scannen.") }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val imported = XlsxImporter.read(input)
                    saveArticles(context, imported)
                    articles = imported
                    selected = null
                    message = "${imported.size} artikelen geïmporteerd."
                } ?: run { message = "Bestand kon niet worden geopend." }
            } catch (e: Exception) {
                message = "Importeren mislukt: ${e.message ?: "controleer het Excel-bestand"}"
            }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanning = true else message = "Cameratoegang is nodig om barcodes te scannen."
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Mijn Artikel Scanner", style = MaterialTheme.typography.headlineMedium)
        Text("EAN scannen en je eigen artikelgegevens terugvinden.")
        Button(
            onClick = { importLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Excel-bestand inladen (.xlsx)") }
        Text("${articles.size} artikelen opgeslagen op deze telefoon")
        Button(
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scanning = true
                else cameraPermission.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("EAN-code scannen") }

        if (scanning) {
            Text("Richt de camera op één barcode")
            BarcodeCamera(
                onBarcode = { code ->
                    scannedEan = code
                    selected = articles.firstOrNull { it.ean.trim() == code.trim() }
                    message = if (selected != null) "Artikel gevonden." else "EAN $code staat niet in de ingeladen lijst."
                    scanning = false
                },
                onClose = { scanning = false }
            )
        }
        if (scannedEan.isNotBlank()) Text("Gescannde EAN: $scannedEan", style = MaterialTheme.typography.titleMedium)
        selected?.let { article ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Artikel gevonden", style = MaterialTheme.typography.titleLarge)
                    Detail("EAN-nummer", article.ean)
                    Detail("Eigen artikelnummer", article.articleNo)
                    Detail("Locatie", article.location)
                    Detail("Omschrijving", article.description)
                }
            }
        }
        if (scannedEan.isNotBlank() && selected == null) {
            Card(Modifier.fillMaxWidth()) {
                Text("Geen artikel gevonden voor deze EAN-code.", Modifier.padding(16.dp))
            }
        }
        Text(message, color = MaterialTheme.colorScheme.secondary)
        Text("Excel-kolommen: A EAN-nummer · B Eigen artikelnummer · C Locatie · D Omschrijving",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Detail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun BarcodeCamera(onBarcode: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    Box(Modifier.fillMaxWidth().height(360.dp)) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                    val scanner = BarcodeScanning.getClient()
                    analysis.setAnalyzer(executor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null) {
                            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                            scanner.process(image)
                                .addOnSuccessListener { barcodes ->
                                    val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                    if (value != null) onBarcode(value)
                                }
                                .addOnCompleteListener { imageProxy.close() }
                        } else imageProxy.close()
                    }
                    try {
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    } catch (_: Exception) { }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )
        Button(onClick = onClose, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) { Text("Annuleren") }
    }
}

fun loadArticles(context: Context): List<Article> {
    val raw = context.getSharedPreferences("articles", Context.MODE_PRIVATE).getString("data", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Article(o.optString("ean"), o.optString("articleNo"), o.optString("location"), o.optString("description"))
        }
    } catch (_: Exception) { emptyList() }
}

fun saveArticles(context: Context, articles: List<Article>) {
    val array = JSONArray()
    articles.forEach { a ->
        array.put(JSONObject().put("ean", a.ean).put("articleNo", a.articleNo).put("location", a.location).put("description", a.description))
    }
    context.getSharedPreferences("articles", Context.MODE_PRIVATE).edit().putString("data", array.toString()).apply()
}
