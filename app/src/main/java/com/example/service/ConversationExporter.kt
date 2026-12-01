package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.ChatMessage
import com.example.data.model.MessageSender
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ConversationExporter {

    private fun exportsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply {
            if (!exists()) mkdirs()
        }
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String
    ): Boolean {
        return try {
            val uri = getShareUri(context, file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun createImageFileFromBase64(
        context: Context,
        imageBase64: String
    ): File? {
        if (imageBase64.isBlank()) return null
        return try {
            val rawBytes = android.util.Base64.decode(imageBase64, android.util.Base64.DEFAULT)
            if (rawBytes.isEmpty()) return null
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            val outFile = File(exportsDir(context), "ramses_ai_image_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                if (bitmap != null) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 96, fos)
                    bitmap.recycle()
                } else {
                    fos.write(rawBytes)
                }
                fos.flush()
            }
            outFile
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Generates a sleek Apple Liquid Glass Quote Card PNG for sharing any AI response.
     */
    fun createShareQuoteCardPngFile(
        context: Context,
        quoteText: String,
        personaLabel: String,
        isArabic: Boolean,
        isLightTheme: Boolean = false
    ): File {
        val width = 1080
        val paddingHorizontal = 84f
        val cardMargin = 54f
        val innerWidth = (width - (paddingHorizontal * 2)).toInt()

        val cleanQuote = quoteText.trim().take(1200)
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightTheme) Color.parseColor("#09090B") else Color.parseColor("#F3F4F6")
            textSize = 40f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

        val alignment = if (isArabic) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        val staticLayout = StaticLayout.Builder
            .obtain(cleanQuote, 0, cleanQuote.length, bodyPaint, innerWidth)
            .setAlignment(alignment)
            .setLineSpacing(10f, 1.15f)
            .build()

        val headerHeight = 165f
        val footerHeight = 135f
        val minHeight = 760
        val height = (cardMargin * 2 + headerHeight + staticLayout.height + footerHeight)
            .toInt()
            .coerceAtLeast(minHeight)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Pure Black / Frost Atmospheric Backdrop (Zero Blue)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                if (isLightTheme) {
                    intArrayOf(
                        Color.parseColor("#FAFAFC"),
                        Color.parseColor("#F0F0F4"),
                        Color.parseColor("#E6E6EB")
                    )
                } else {
                    intArrayOf(
                        Color.parseColor("#000000"),
                        Color.parseColor("#09090B"),
                        Color.parseColor("#040406")
                    )
                },
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Frosted Glass Card Container with Semi-White Frame
        val cardRect = RectF(cardMargin, cardMargin, width - cardMargin, height - cardMargin)
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.left, cardRect.bottom,
                if (isLightTheme) Color.parseColor("#EBFFFFFF") else Color.parseColor("#4D202025"),
                if (isLightTheme) Color.parseColor("#D9F4F4F6") else Color.parseColor("#8808080A"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardFillPaint)

        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                if (isLightTheme) Color.WHITE else Color.parseColor("#99FFFFFF"),
                Color.parseColor("#66E5E7EB"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardBorderPaint)

        // 3. Header Crest & Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightTheme) Color.parseColor("#18181B") else Color.parseColor("#F3F4F6")
            textSize = 38f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = if (isArabic) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightTheme) Color.parseColor("#52525B") else Color.parseColor("#A1A1AA")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = if (isArabic) Paint.Align.RIGHT else Paint.Align.LEFT
        }

        val headerX = if (isArabic) width - paddingHorizontal else paddingHorizontal
        canvas.drawText(
            "👑 $personaLabel",
            headerX,
            cardMargin + 80f,
            titlePaint
        )
        canvas.drawText(
            if (isArabic) "موسوعة اسأل رمسيس • Gemini AI" else "Ask Ramses • Liquid Glass Edition",
            headerX,
            cardMargin + 118f,
            subtitlePaint
        )

        // Subtle semi-white divider
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightTheme) Color.parseColor("#2618181B") else Color.parseColor("#38F3F4F6")
            strokeWidth = 2f
        }
        canvas.drawLine(
            paddingHorizontal,
            cardMargin + 145f,
            width - paddingHorizontal,
            cardMargin + 145f,
            dividerPaint
        )

        // 4. Quote Body
        canvas.save()
        canvas.translate(paddingHorizontal, cardMargin + headerHeight + 16f)
        staticLayout.draw(canvas)
        canvas.restore()

        // 5. Footer Watermark
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightTheme) Color.parseColor("#52525B") else Color.parseColor("#A1A1AA")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        val dateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        canvas.drawText(
            "Ask Ramses • $dateText",
            width / 2f,
            height - cardMargin - 42f,
            footerPaint
        )

        val outFile = File(exportsDir(context), "ramses_card_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            fos.flush()
        }
        bitmap.recycle()
        return outFile
    }

    /**
     * Exports a conversation to a clean multi-page PDF document using Android's native PdfDocument,
     * falling back to a valid minimal PDF-1.4 stream if native Skia PDF is unavailable (e.g. headless JVM).
     */
    fun createConversationPdfFile(
        context: Context,
        sessionTitle: String,
        messages: List<ChatMessage>,
        isArabic: Boolean
    ): File {
        val outFile = File(exportsDir(context), "ramses_chat_${System.currentTimeMillis()}.pdf")
        val itemsToExport = if (messages.isEmpty()) {
            listOf(
                ChatMessage(
                    sender = MessageSender.RAMSES,
                    text = if (isArabic) "لا توجد رسائل مسجلة في هذه الجلسة بعد." else "No messages recorded in this session yet."
                )
            )
        } else {
            messages
        }

        val nativeSucceeded = try {
            writeNativePdfDocument(outFile, sessionTitle, itemsToExport, isArabic)
            true
        } catch (_: Throwable) {
            false
        }

        if (!nativeSucceeded || !outFile.exists() || outFile.length() == 0L) {
            writeMinimalFallbackPdf(outFile, sessionTitle, itemsToExport, isArabic)
        }
        return outFile
    }

    private fun writeNativePdfDocument(
        outFile: File,
        sessionTitle: String,
        itemsToExport: List<ChatMessage>,
        isArabic: Boolean
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 42f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val pdf = PdfDocument()
        try {
            var pageNumber = 1
            var currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = currentPage.canvas
            var cursorY = margin + 12f

            val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#09090B")
                textSize = 18f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val headerMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#52525B")
                textSize = 10.5f
            }
            val goldLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B48318")
                strokeWidth = 2f
            }
            val senderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 11.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#18181B")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            }

            val titleLine = if (isArabic) "👑 سجل محادثة اسأل رمسيس: $sessionTitle" else "👑 Ask Ramses Conversation: $sessionTitle"
            canvas.drawText(titleLine.take(64), margin, cursorY + 14f, headerTitlePaint)
            cursorY += 28f
            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            canvas.drawText(
                if (isArabic) "تاريخ التصدير: $dateStr • عدد الرسائل: ${itemsToExport.size}" else "Exported: $dateStr • Messages: ${itemsToExport.size}",
                margin,
                cursorY + 6f,
                headerMetaPaint
            )
            cursorY += 16f
            canvas.drawLine(margin, cursorY, pageWidth - margin, cursorY, goldLinePaint)
            cursorY += 20f

            fun startNextPage() {
                pdf.finishPage(currentPage)
                pageNumber += 1
                currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = currentPage.canvas
                cursorY = margin + 10f
            }

            for (msg in itemsToExport) {
                val isUser = msg.sender == MessageSender.USER
                val senderLabel = when {
                    isUser -> if (isArabic) "أنت" else "You"
                    msg.responderPersona == "GEMINI_DEFAULT" || msg.responderPersona == "CODE" -> "Google Gemini"
                    else -> if (isArabic) "الملك رمسيس الثاني" else "King Ramses II"
                }
                senderPaint.color = if (isUser) Color.parseColor("#18181B") else Color.parseColor("#52525B")

                val safeBody = msg.text.ifBlank { "[Media]" }
                val alignment = if (isArabic) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                val layout = StaticLayout.Builder
                    .obtain(safeBody, 0, safeBody.length, bodyTextPaint, contentWidth)
                    .setAlignment(alignment)
                    .setLineSpacing(3f, 1.12f)
                    .build()

                val blockHeight = 20f + layout.height + 18f
                if (cursorY + blockHeight > pageHeight - margin) {
                    startNextPage()
                }

                canvas.drawText(senderLabel, margin, cursorY + 12f, senderPaint)
                cursorY += 18f

                canvas.save()
                canvas.translate(margin, cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += layout.height + 16f
            }

            pdf.finishPage(currentPage)

            FileOutputStream(outFile).use { fos ->
                pdf.writeTo(fos)
                fos.flush()
            }
        } finally {
            runCatching { pdf.close() }
        }
    }

    private fun writeMinimalFallbackPdf(
        outFile: File,
        sessionTitle: String,
        messages: List<ChatMessage>,
        isArabic: Boolean
    ) {
        fun escapePdfAscii(text: String): String {
            return text.map { ch ->
                when (ch) {
                    '\\' -> "\\\\"
                    '(' -> "\\("
                    ')' -> "\\)"
                    in '\u0020'..'\u007E' -> ch.toString()
                    else -> "?"
                }
            }.joinToString("")
        }

        val lines = buildList {
            add("Ask Ramses Conversation Export (${if (isArabic) "AR" else "EN"}): ${escapePdfAscii(sessionTitle.take(60))}")
            add("Messages: ${messages.size}")
            messages.take(30).forEach { msg ->
                val who = if (msg.sender == MessageSender.USER) "User" else "Ramses/Gemini"
                add("$who: ${escapePdfAscii(msg.text.replace('\n', ' ').take(90))}")
            }
        }

        val streamOps = buildString {
            append("BT\n/F1 11 Tf\n48 780 Td\n16 TL\n")
            lines.forEachIndexed { idx, line ->
                if (idx > 0) append("T*\n")
                append("(${line}) Tj\n")
            }
            append("ET\n")
        }
        val streamBytes = streamOps.toByteArray(Charsets.US_ASCII)

        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n${streamOps}endstream\nendobj\n"
        )

        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets += sb.length
            sb.append(obj)
        }
        val xrefOffset = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

        outFile.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
    }
}
