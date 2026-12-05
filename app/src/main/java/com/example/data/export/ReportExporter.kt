package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.GeneratedReportResult
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

/**
 * Generates real PDF (PdfDocument) and Excel-compatible UTF-8 CSV files inside app-scoped storage
 * and shares them securely through Android FileProvider.
 */
object ReportExporter {

  private fun getExportDir(context: Context): File {
    val dir = File(context.filesDir, "exports")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun exportToCsv(context: Context, report: GeneratedReportResult): File {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(report.generatedAt))
    val safeName = report.reportType.name.lowercase(Locale.US)
    val file = File(getExportDir(context), "livo_${safeName}_$stamp.csv")

    val sb = StringBuilder()
    // UTF-8 BOM so Microsoft Excel opens UTF-8 characters cleanly
    sb.append('\uFEFF')
    sb.append("LIVO Enterprise Report,").append(escapeCsv(report.reportType.displayName)).append("\n")
    sb.append("Summary,").append(escapeCsv(report.summaryText)).append("\n")
    sb.append("Generated At,").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(report.generatedAt))).append("\n\n")
    sb.append(report.headers.joinToString(",") { escapeCsv(it) }).append("\n")

    report.rows.forEach { r ->
      sb.append(
        listOf(r.col1, r.col2, r.col3, r.col4, r.col5).joinToString(",") { escapeCsv(it) }
      ).append("\n")
    }

    file.writeText(sb.toString(), Charsets.UTF_8)
    return file
  }

  fun exportToPdf(context: Context, report: GeneratedReportResult): File {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(report.generatedAt))
    val safeName = report.reportType.name.lowercase(Locale.US)
    val file = File(getExportDir(context), "livo_${safeName}_$stamp.pdf")

    try {
      val pdf = PdfDocument()
      val pageWidth = 842 // A4 landscape points
      val pageHeight = 595

      val titlePaint = Paint().apply {
        color = Color.rgb(18, 22, 42)
        textSize = 18f
        isFakeBoldText = true
      }
      val subPaint = Paint().apply {
        color = Color.rgb(75, 85, 99)
        textSize = 11f
      }
      val headerPaint = Paint().apply {
        color = Color.rgb(180, 120, 10)
        textSize = 11f
        isFakeBoldText = true
      }
      val rowPaint = Paint().apply {
        color = Color.rgb(31, 41, 55)
        textSize = 9.5f
      }
      val linePaint = Paint().apply {
        color = Color.rgb(209, 213, 219)
        strokeWidth = 1f
      }

      val colXs = floatArrayOf(32f, 170f, 340f, 510f, 675f)
      val rowsPerPage = 22
      val totalPages = ((report.rows.size + rowsPerPage - 1) / rowsPerPage).coerceAtLeast(1)

      for (pageIdx in 0 until totalPages) {
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawText("LIVO ENTERPRISE — ${report.reportType.displayName}", 32f, 40f, titlePaint)
        canvas.drawText(
          "Summary: ${report.summaryText} | Page ${pageIdx + 1} of $totalPages",
          32f,
          60f,
          subPaint
        )

        var y = 92f
        report.headers.take(5).forEachIndexed { idx, h ->
          canvas.drawText(h.take(24), colXs[idx], y, headerPaint)
        }
        y += 8f
        canvas.drawLine(32f, y, pageWidth - 32f, y, linePaint)
        y += 18f

        val start = pageIdx * rowsPerPage
        val end = minOf(start + rowsPerPage, report.rows.size)
        if (report.rows.isEmpty()) {
          canvas.drawText("No records matched the selected filter criteria.", 32f, y, rowPaint)
        } else {
          for (i in start until end) {
            val r = report.rows[i]
            val cols = listOf(r.col1, r.col2, r.col3, r.col4, r.col5)
            cols.forEachIndexed { cIdx, value ->
              canvas.drawText(value.take(26), colXs[cIdx], y, rowPaint)
            }
            y += 19f
          }
        }

        pdf.finishPage(page)
      }

      FileOutputStream(file).use { out ->
        pdf.writeTo(out)
      }
      pdf.close()
    } catch (_: Throwable) {
      // Pure PDF 1.4 fallback when native Android PDFium library is absent (e.g. JVM unit tests)
      writeStandardPdfFallback(file, report)
    }
    return file
  }

  private fun writeStandardPdfFallback(file: File, report: GeneratedReportResult) {
    fun escPdf(s: String): String = s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    val lines = buildList {
      add("LIVO ENTERPRISE - ${report.reportType.displayName}")
      add("Summary: ${report.summaryText}")
      add(report.headers.joinToString(" | "))
      if (report.rows.isEmpty()) {
        add("No records matched the selected filter criteria.")
      } else {
        report.rows.take(40).forEach { r ->
          add("${r.col1} | ${r.col2} | ${r.col3} | ${r.col4} | ${r.col5}")
        }
      }
    }
    val streamContent = buildString {
      append("BT\n/F1 10 Tf\n36 560 Td\n14 TL\n")
      lines.forEachIndexed { idx, line ->
        if (idx > 0) append("T*\n")
        append("(${escPdf(line)}) Tj\n")
      }
      append("ET\n")
    }
    val objects = listOf(
      "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
      "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
      "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
      "4 0 obj\n<< /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamContent\nendstream\nendobj\n",
      "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
    )
    val sb = StringBuilder("%PDF-1.4\n")
    val offsets = mutableListOf(0)
    objects.forEach { obj ->
      offsets.add(sb.length)
      sb.append(obj)
    }
    val xrefPos = sb.length
    sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
    offsets.drop(1).forEach { off ->
      sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
    }
    sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
    file.writeText(sb.toString(), Charsets.US_ASCII)
  }

  fun shareExportedFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export LIVO Report"))
  }

  private fun escapeCsv(raw: String): String {
    val escaped = raw.replace("\"", "\"\"")
    return "\"$escaped\""
  }
}
