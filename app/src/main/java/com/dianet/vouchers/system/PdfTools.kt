package com.dianet.vouchers.system

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.OutputStream

data class PdfText(val text: String, val pages: Int, val error: String? = null)

object PdfCardExtractor {
    /**
     * يقرأ طبقة النص من كل صفحة على حدة (ذاكرة محدودة، ولا خلط بين الصفحات).
     * sorted=false: ترتيب الرسم الأصلي (غالباً يحفظ كل كرت متصلاً). sorted=true: ترتيب بالموضع.
     */
    fun read(ctx: Context, uri: Uri, sorted: Boolean): PdfText {
        return try {
            PDFBoxResourceLoader.init(ctx.applicationContext)
            val input = ctx.contentResolver.openInputStream(uri) ?: return PdfText("", 0, "تعذر فتح الملف")
            input.use { ins ->
                PDDocument.load(ins).use { doc ->
                    val n = doc.numberOfPages
                    val sb = StringBuilder()
                    for (p in 1..n) {
                        val st = PDFTextStripper()
                        st.sortByPosition = sorted
                        st.startPage = p
                        st.endPage = p
                        st.setSpacingTolerance(0.3f)
                        st.setAverageCharTolerance(0.3f)
                        sb.append(st.getText(doc)).append('\n')
                    }
                    if (sb.isBlank()) PdfText("", n, "لا توجد طبقة نص في الملف (صور فقط)")
                    else PdfText(sb.toString(), n)
                }
            }
        } catch (t: Throwable) {
            PdfText("", 0, "تعذر قراءة الملف: ${t.localizedMessage ?: t.javaClass.simpleName}")
        }
    }
}

/** تصدير جداول عربية (من اليمين لليسار) إلى PDF بدون أي مكتبة خارجية. */
object PdfExporter {
    private const val W = 595
    private const val H = 842
    private const val M = 32f
    private const val ROW = 24f

    fun write(
        out: OutputStream, title: String, subtitle: String,
        headers: List<String>, rows: List<List<String>>, weights: List<Float>? = null
    ) {
        val doc = PdfDocument()
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.BLACK; textAlign = Paint.Align.RIGHT }
        val head = TextPaint(body).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD }
        val big = TextPaint(body).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(11, 79, 138) }
        val small = TextPaint(body).apply { textSize = 9f; color = Color.GRAY }
        val fill = Paint().apply { color = Color.rgb(11, 79, 138) }
        val zebra = Paint().apply { color = Color.rgb(238, 244, 250) }
        val line = Paint().apply { color = Color.rgb(210, 220, 230); strokeWidth = 0.6f }

        val usable = W - 2 * M
        val w = (weights ?: List(headers.size) { 1f }).let { l -> val t = l.sum(); l.map { it / t * usable } }

        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            val c = page!!.canvas
            y = M
            if (pageNo == 1) {
                c.drawText(title, W - M, y + 14, big); y += 26
                c.drawText(subtitle, W - M, y + 6, small); y += 20
            }
            c.drawRect(M, y, W - M, y + ROW, fill)
            var x = W - M
            headers.forEachIndexed { i, h ->
                c.drawText(TextUtils.ellipsize(h, head, w[i] - 8, TextUtils.TruncateAt.END).toString(), x - 5, y + 16, head)
                x -= w[i]
            }
            y += ROW
        }
        newPage()
        rows.forEachIndexed { idx, r ->
            if (y + ROW > H - M - 14) newPage()
            val c = page!!.canvas
            if (idx % 2 == 1) c.drawRect(M, y, W - M, y + ROW, zebra)
            var x = W - M
            r.forEachIndexed { i, cell ->
                if (i < w.size) {
                    c.drawText(TextUtils.ellipsize(cell, body, w[i] - 8, TextUtils.TruncateAt.END).toString(), x - 5, y + 16, body)
                    x -= w[i]
                }
            }
            c.drawLine(M, y + ROW, W - M, y + ROW, line)
            y += ROW
        }
        page?.let {
            it.canvas.drawText("صفحة $pageNo", W / 2f, H - 16f, small.apply { textAlign = Paint.Align.CENTER })
            doc.finishPage(it)
        }
        doc.writeTo(out)
        doc.close()
    }
}
