package nl.mijnartikelscanner

import org.w3c.dom.Element
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Kleine XLSX-lezer voor het eerste werkblad.
 * Verwacht kolommen A-D: EAN, eigen artikelnummer, locatie, omschrijving.
 */
object XlsxImporter {
    fun read(input: InputStream): List<Article> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) entries[entry.name] = zip.readBytes()
                zip.closeEntry()
            }
        }
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = entries["xl/worksheets/sheet1.xml"]
            ?: throw IllegalArgumentException("Geen eerste werkblad gevonden in dit .xlsx-bestand.")
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        val doc = factory.newDocumentBuilder().parse(sheetBytes.inputStream())
        val rows = doc.getElementsByTagNameNS("*", "row")
        val result = mutableListOf<Article>()
        for (r in 0 until rows.length) {
            val row = rows.item(r) as? Element ?: continue
            val cells = row.getElementsByTagNameNS("*", "c")
            val values = mutableMapOf<Int, String>()
            for (c in 0 until cells.length) {
                val cell = cells.item(c) as? Element ?: continue
                val ref = cell.getAttribute("r")
                val col = columnIndex(ref)
                if (col !in 0..3) continue
                val type = cell.getAttribute("t")
                val valueNode = cell.getElementsByTagNameNS("*", "v").item(0)
                val value = when (type) {
                    "s" -> valueNode?.textContent?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                    "inlineStr" -> cell.getElementsByTagNameNS("*", "t").item(0)?.textContent.orEmpty()
                    else -> valueNode?.textContent.orEmpty()
                }
                values[col] = value.trim()
            }
            // Sla een kopregel over; alleen regels met een EAN in kolom A worden gebruikt.
            val ean = values[0].orEmpty()
            if (ean.isNotBlank() && ean.any { it.isDigit() }) {
                result.add(Article(ean, values[1].orEmpty(), values[2].orEmpty(), values[3].orEmpty()))
            }
        }
        if (result.isEmpty()) throw IllegalArgumentException("Geen artikelen gevonden. Controleer of EAN in kolom A staat.")
        return result
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
        val items = doc.getElementsByTagNameNS("*", "si")
        return (0 until items.length).map { i ->
            val si = items.item(i) as Element
            val texts = si.getElementsByTagNameNS("*", "t")
            (0 until texts.length).joinToString("") { texts.item(it).textContent }
        }
    }

    private fun columnIndex(cellRef: String): Int {
        val letters = cellRef.takeWhile { it.isLetter() }.uppercase()
        var n = 0
        letters.forEach { n = n * 26 + (it - 'A' + 1) }
        return n - 1
    }
}
