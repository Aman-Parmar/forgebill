package com.singhsec.forgebill.pdf

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.paidCents
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.core.totals
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Payment
import java.io.File
import java.io.FileOutputStream

/** Three clean templates: 0 Classic, 1 Modern (dark band), 2 Minimal. */
object PdfGenerator {
    private const val W = 595 // A4 points
    private const val H = 842
    private const val M = 48f

    fun generate(
        context: Context,
        profile: BusinessProfile,
        doc: Document,
        lines: List<LineItem>,
        payments: List<Payment>,
        watermark: Boolean,
    ): File {
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
        draw(page.canvas, profile, doc, lines.filter { it.docId == doc.id }.sortedBy { it.sortOrder },
            payments, watermark)
        pdf.finishPage(page)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "${doc.number.ifBlank { "document" }}.pdf")
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.rgb(28, 25, 23),
                      align: Paint.Align = Paint.Align.LEFT): Paint = Paint().apply {
        textSize = size; this.color = color; textAlign = align; isAntiAlias = true
        typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
    }

    private fun draw(c: Canvas, profile: BusinessProfile, doc: Document,
                     lines: List<LineItem>, payments: List<Payment>, watermark: Boolean) {
        val template = doc.templateId
        val amber = Color.rgb(180, 83, 9)
        val ink = Color.rgb(28, 25, 23)
        val gray = Color.rgb(87, 83, 78)
        var y = M + 10f

        if (template == 1) {
            val band = Paint().apply { color = ink }
            c.drawRect(0f, 0f, W.toFloat(), 118f, band)
            c.drawText(profile.name.ifBlank { "Your Business" }, M, 58f,
                paint(22f, true, Color.WHITE))
            c.drawText(listOf(profile.email, profile.phone).filter { it.isNotBlank() }.joinToString("  ·  "),
                M, 82f, paint(10f, color = Color.rgb(214, 205, 189)))
            val title = if (doc.kind == DocKind.ESTIMATE) "ESTIMATE" else "INVOICE"
            c.drawText(title, W - M, 58f, paint(22f, true, Color.rgb(245, 158, 11), Paint.Align.RIGHT))
            c.drawText(doc.number, W - M, 82f, paint(11f, color = Color.WHITE, align = Paint.Align.RIGHT))
            y = 152f
        } else {
            // Logo
            if (profile.logoPath.isNotBlank()) {
                BitmapFactory.decodeFile(profile.logoPath)?.let { bmp ->
                    val scale = 56f / bmp.height.coerceAtLeast(1)
                    c.drawBitmap(bmp, null,
                        android.graphics.RectF(M, y - 28f, M + bmp.width * scale, y + 28f), null)
                }
            }
            val textX = if (profile.logoPath.isNotBlank()) M + 72f else M
            c.drawText(profile.name.ifBlank { "Your Business" }, textX, y, paint(20f, true, ink))
            var ly = y + 16f
            for (line in listOf(profile.address, profile.email, profile.phone,
                if (profile.taxId.isNotBlank()) "Tax ID: ${profile.taxId}" else "")) {
                if (line.isNotBlank()) { c.drawText(line, textX, ly, paint(10f, color = gray)); ly += 13f }
            }
            val title = if (doc.kind == DocKind.ESTIMATE) "ESTIMATE" else "INVOICE"
            c.drawText(title, W - M, y, paint(24f, true,
                if (template == 2) ink else amber, Paint.Align.RIGHT))
            c.drawText(doc.number, W - M, y + 20f, paint(12f, true, ink, Paint.Align.RIGHT))
            y = maxOf(ly, y + 44f) + 18f
            if (template == 0) {
                val rule = Paint().apply { color = amber; strokeWidth = 2.5f }
                c.drawLine(M, y, W - M, y, rule); y += 22f
            }
        }

        c.drawText("BILL TO", M, y, paint(9f, true, gray))
        c.drawText(doc.clientName.ifBlank { "Client" }, M, y + 17f, paint(13f, true, ink))
        if (doc.jobLabel.isNotBlank())
            c.drawText(doc.jobLabel, M, y + 33f, paint(10f, color = gray))
        c.drawText("Issued: ${formatDay(doc.issueEpochDay)}", W - M, y,
            paint(10f, color = gray, align = Paint.Align.RIGHT))
        c.drawText("${if (doc.kind == DocKind.ESTIMATE) "Valid until" else "Due"}: ${formatDay(doc.dueEpochDay)}",
            W - M, y + 16f, paint(10f, true, ink, Paint.Align.RIGHT))
        y += 58f

        // Table header
        val colQty = W - M - 210f; val colRate = W - M - 130f; val colAmt = W - M
        if (template != 2) {
            val hdr = Paint().apply { color = Color.rgb(240, 233, 222) }
            c.drawRect(M, y - 14f, W - M, y + 6f, hdr)
        }
        c.drawText("DESCRIPTION", M + 4f, y, paint(9f, true, gray))
        c.drawText("QTY", colQty, y, paint(9f, true, gray, Paint.Align.RIGHT))
        c.drawText("RATE", colRate, y, paint(9f, true, gray, Paint.Align.RIGHT))
        c.drawText("AMOUNT", colAmt, y, paint(9f, true, gray, Paint.Align.RIGHT))
        y += 22f

        for (line in lines) {
            val amount = Money.lineTotalCents(line.qtyMilli, line.rateCents, line.discountBps)
            wrapText(line.description, 52).forEachIndexed { i, part ->
                c.drawText(part, M + 4f, y + i * 13f, paint(11f, color = ink))
            }
            c.drawText(qtyText(line.qtyMilli), colQty, y, paint(11f, color = ink, align = Paint.Align.RIGHT))
            c.drawText(Money.format(line.rateCents, doc.currency), colRate, y,
                paint(11f, color = ink, align = Paint.Align.RIGHT))
            c.drawText(Money.format(amount, doc.currency), colAmt, y,
                paint(11f, color = ink, align = Paint.Align.RIGHT))
            y += 20f
            val hair = Paint().apply { color = Color.rgb(231, 224, 212); strokeWidth = 0.7f }
            c.drawLine(M, y - 6f, W - M, y - 6f, hair)
            if (y > H - 220f) break // v1: single page; long docs truncate with note below
        }

        val totals = doc.totals(lines)
        y += 8f
        fun totalRow(label: String, cents: Long, bold: Boolean = false, size: Float = 11f) {
            c.drawText(label, colRate, y, paint(size, bold, if (bold) ink else gray, Paint.Align.RIGHT))
            c.drawText(Money.format(cents, doc.currency), colAmt, y,
                paint(size, bold, ink, Paint.Align.RIGHT))
            y += 18f
        }
        totalRow("Subtotal", totals.subtotalCents)
        if (totals.discountCents > 0) totalRow("Discount", -totals.discountCents)
        if (totals.taxCents > 0) totalRow("Tax", totals.taxCents)
        y += 2f
        val rule = Paint().apply { color = if (template == 2) ink else amber; strokeWidth = 1.6f }
        c.drawLine(colQty - 20f, y - 12f, W - M, y - 12f, rule)
        totalRow("TOTAL", totals.totalCents, bold = true, size = 14f)
        val paid = doc.paidCents(payments)
        if (doc.kind == DocKind.INVOICE && paid > 0) {
            totalRow("Paid", -paid)
            totalRow("BALANCE DUE", doc.balanceCents(lines, payments), bold = true, size = 13f)
        } else if (doc.depositBps > 0) {
            totalRow("Deposit due", com.singhsec.forgebill.core.InvoiceMath.depositDue(totals.totalCents, doc.depositBps))
        }

        y += 14f
        if (profile.paymentInstructions.isNotBlank()) {
            c.drawText("PAYMENT", M, y, paint(9f, true, gray)); y += 15f
            wrapText(profile.paymentInstructions, 88).forEach { c.drawText(it, M, y, paint(10f, color = ink)); y += 13f }
            y += 8f
        }
        if (doc.notes.isNotBlank()) {
            wrapText(doc.notes, 88).forEach { c.drawText(it, M, y, paint(10f, color = gray)); y += 13f }
            y += 8f
        }
        if (doc.terms.isNotBlank()) {
            c.drawText("TERMS", M, y, paint(9f, true, gray)); y += 15f
            wrapText(doc.terms, 88).forEach { c.drawText(it, M, y, paint(9.5f, color = gray)); y += 12f }
        }

        if (watermark) {
            c.drawText("Made with HammerBill", W / 2f, H - 36f,
                paint(10f, color = Color.rgb(168, 162, 158), align = Paint.Align.CENTER))
        }
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        val out = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            var line = ""
            for (word in paragraph.split(" ")) {
                if ((line + " " + word).trim().length > maxChars && line.isNotEmpty()) {
                    out += line; line = word
                } else line = (line + " " + word).trim()
            }
            if (line.isNotEmpty()) out += line
        }
        return out.ifEmpty { listOf("") }
    }
}
