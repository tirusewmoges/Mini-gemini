package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "ChatPdfExporter"
private const val EXPORTED_PDF_DIR = "exported_pdfs"

// A4 at 72 dpi (PDF points)
private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN_X = 36f
private const val MARGIN_TOP = 40f
private const val MARGIN_BOTTOM = 44f
private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f
private const val CARD_PADDING_X = 14f
private const val CARD_PADDING_Y = 12f
private const val CARD_GAP = 14f
private const val MAX_IMAGE_HEIGHT = 300f

object ChatPdfExporter {

    private val headerBgColor = Color.rgb(255, 241, 228)
    private val headerAccentColor = Color.rgb(198, 92, 42)
    private val userBgColor = Color.rgb(255, 232, 210)
    private val userBorderColor = Color.rgb(232, 178, 134)
    private val modelBgColor = Color.rgb(248, 247, 245)
    private val modelBorderColor = Color.rgb(222, 216, 208)
    private val titleTextColor = Color.rgb(38, 28, 22)
    private val bodyTextColor = Color.rgb(44, 38, 34)
    private val mutedTextColor = Color.rgb(112, 102, 94)

    fun exportToUri(
        context: Context,
        destinationUri: Uri,
        conversationTitle: String,
        messages: List<ChatMessage>,
        bitmapsByMessageId: Map<String, Bitmap>
    ): Result<Unit> {
        return try {
            val out = context.contentResolver.openOutputStream(destinationUri)
                ?: return Result.failure(IllegalStateException("Could not open destination file for PDF."))
            out.use { stream ->
                writePdf(
                    context = context,
                    outputStream = stream,
                    conversationTitle = conversationTitle,
                    messages = messages,
                    bitmapsByMessageId = bitmapsByMessageId
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export chat PDF to URI", e)
            Result.failure(e)
        }
    }

    fun createSharePdfUri(
        context: Context,
        conversationTitle: String,
        messages: List<ChatMessage>,
        bitmapsByMessageId: Map<String, Bitmap>
    ): Result<Uri> {
        return try {
            val dir = File(context.cacheDir, EXPORTED_PDF_DIR).apply { mkdirs() }
            val safeSlug = conversationTitle
                .replace(Regex("[^A-Za-z0-9_-]+"), "_")
                .trim('_')
                .take(32)
                .ifBlank { "mini_gemini_chat" }
            val file = File(dir, "${safeSlug}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { stream ->
                writePdf(
                    context = context,
                    outputStream = stream,
                    conversationTitle = conversationTitle,
                    messages = messages,
                    bitmapsByMessageId = bitmapsByMessageId
                )
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Result.success(uri)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create shareable PDF URI", e)
            Result.failure(e)
        }
    }

    fun writePdf(
        context: Context,
        outputStream: OutputStream,
        conversationTitle: String,
        messages: List<ChatMessage>,
        bitmapsByMessageId: Map<String, Bitmap>
    ) {
        val doc = PdfDocument()
        try {
            val cleanTitle = conversationTitle.trim().ifBlank { "Mini Gemini Conversation" }
            val exportDate = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date())

            val resolvedBitmaps = buildMap<String, Bitmap> {
                for (msg in messages) {
                    val existing = bitmapsByMessageId[msg.id]
                    if (existing != null) {
                        put(msg.id, existing)
                    } else if (msg.hasImage && msg.id.isNotBlank()) {
                        MediaStorageHelper.loadChatBitmapLocally(context, msg.id)?.let {
                            put(msg.id, it)
                        }
                    }
                }
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = titleTextColor
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedTextColor
                textSize = 9.5f
            }
            val speakerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = headerAccentColor
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bodyTextColor
                textSize = 10.5f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedTextColor
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var cursorY = MARGIN_TOP

            fun drawFooter(targetCanvas: Canvas, number: Int) {
                targetCanvas.drawText(
                    "Mini Gemini • Page $number",
                    PAGE_WIDTH / 2f,
                    PAGE_HEIGHT - 18f,
                    footerPaint
                )
            }

            fun startNewPage() {
                drawFooter(canvas, pageNumber)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                cursorY = MARGIN_TOP
            }

            val bottomLimit = PAGE_HEIGHT - MARGIN_BOTTOM

            // Page 1 header card
            val headerTitleLayout = buildLayout(
                cleanTitle,
                titlePaint,
                (CONTENT_WIDTH - CARD_PADDING_X * 2f).toInt()
            )
            val metaLine = buildString {
                append("Exported $exportDate  •  ${messages.size} messages")
                if (resolvedBitmaps.isNotEmpty()) {
                    append("  •  ${resolvedBitmaps.size} picture")
                    if (resolvedBitmaps.size != 1) append('s')
                }
            }
            val headerMetaLayout = buildLayout(
                metaLine,
                subtitlePaint,
                (CONTENT_WIDTH - CARD_PADDING_X * 2f).toInt()
            )
            val headerHeight = headerTitleLayout.height + 6f + headerMetaLayout.height + 24f
            val headerRect = RectF(MARGIN_X, cursorY, MARGIN_X + CONTENT_WIDTH, cursorY + headerHeight)
            fillPaint.color = headerBgColor
            canvas.drawRoundRect(headerRect, 12f, 12f, fillPaint)
            strokePaint.color = userBorderColor
            canvas.drawRoundRect(headerRect, 12f, 12f, strokePaint)

            // Left accent bar
            fillPaint.color = headerAccentColor
            canvas.drawRoundRect(
                RectF(MARGIN_X, cursorY, MARGIN_X + 5f, cursorY + headerHeight),
                4f,
                4f,
                fillPaint
            )

            canvas.save()
            canvas.translate(MARGIN_X + CARD_PADDING_X + 4f, cursorY + 12f)
            headerTitleLayout.draw(canvas)
            canvas.translate(0f, headerTitleLayout.height + 6f)
            headerMetaLayout.draw(canvas)
            canvas.restore()

            cursorY += headerHeight + 18f

            val innerWidth = (CONTENT_WIDTH - CARD_PADDING_X * 2f).toInt()

            messages.forEach { msg ->
                val isUser = msg.role == "user"
                val speakerLabel = if (isUser) {
                    "You"
                } else {
                    "Mini Gemini (${msg.modelUsed?.ifBlank { "Gemini" } ?: "Gemini"})"
                }
                val bitmap = resolvedBitmaps[msg.id]
                val cleanBody = normalizeMarkdownForPdf(msg.text)
                val bodyLayout = buildLayout(cleanBody.ifBlank { if (bitmap != null) "[Picture attached]" else "" }, bodyPaint, innerWidth)
                val speakerLayout = buildLayout(speakerLabel, speakerPaint, innerWidth)

                var drawnImgW = 0f
                var drawnImgH = 0f
                if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                    val maxW = innerWidth.toFloat()
                    val scale = minOf(maxW / bitmap.width.toFloat(), MAX_IMAGE_HEIGHT / bitmap.height.toFloat(), 1f)
                    drawnImgW = (bitmap.width * scale).coerceAtLeast(1f)
                    drawnImgH = (bitmap.height * scale).coerceAtLeast(1f)
                }

                val missingImgNoteHeight = if (bitmap == null && msg.hasImage) 18f else 0f
                val imageBlockHeight = if (drawnImgH > 0f) drawnImgH + 10f else missingImgNoteHeight

                val totalCardHeight =
                    CARD_PADDING_Y * 2f + speakerLayout.height + 6f + imageBlockHeight + bodyLayout.height

                // If card fits on a fresh page, move it intact; otherwise paginate line-by-line cleanly.
                val maxSinglePageHeight = bottomLimit - MARGIN_TOP
                if (cursorY + totalCardHeight <= bottomLimit) {
                    drawMessageCardBackground(
                        canvas = canvas,
                        isUser = isUser,
                        top = cursorY,
                        height = totalCardHeight,
                        fillPaint = fillPaint,
                        strokePaint = strokePaint
                    )
                    var y = cursorY + CARD_PADDING_Y
                    speakerPaint.color = if (isUser) headerAccentColor else Color.rgb(66, 86, 112)
                    drawLayoutAt(canvas, speakerLayout, MARGIN_X + CARD_PADDING_X, y)
                    y += speakerLayout.height + 6f

                    if (bitmap != null && drawnImgH > 0f) {
                        val imgLeft = MARGIN_X + CARD_PADDING_X
                        val destRect = RectF(imgLeft, y, imgLeft + drawnImgW, y + drawnImgH)
                        canvas.drawBitmap(
                            bitmap,
                            Rect(0, 0, bitmap.width, bitmap.height),
                            destRect,
                            bitmapPaint
                        )
                        strokePaint.color = if (isUser) userBorderColor else modelBorderColor
                        canvas.drawRect(destRect, strokePaint)
                        y += drawnImgH + 10f
                    } else if (msg.hasImage) {
                        canvas.drawText(
                            "[Picture not cached on this device]",
                            MARGIN_X + CARD_PADDING_X,
                            y + 10f,
                            subtitlePaint
                        )
                        y += 18f
                    }

                    drawLayoutAt(canvas, bodyLayout, MARGIN_X + CARD_PADDING_X, y)
                    cursorY += totalCardHeight + CARD_GAP
                } else {
                    // Split tall messages gracefully across multiple pages
                    if (cursorY + 68f > bottomLimit) {
                        startNewPage()
                    }
                    speakerPaint.color = if (isUser) headerAccentColor else Color.rgb(66, 86, 112)
                    fillPaint.color = if (isUser) userBgColor else modelBgColor
                    strokePaint.color = if (isUser) userBorderColor else modelBorderColor

                    // Draw speaker + image header
                    val headerChunkH = CARD_PADDING_Y + speakerLayout.height + 6f + imageBlockHeight
                    if (cursorY + headerChunkH > bottomLimit && headerChunkH <= maxSinglePageHeight) {
                        startNewPage()
                    }
                    drawLayoutAt(canvas, speakerLayout, MARGIN_X + CARD_PADDING_X, cursorY + 4f)
                    cursorY += speakerLayout.height + 10f

                    if (bitmap != null && drawnImgH > 0f) {
                        if (cursorY + drawnImgH > bottomLimit) {
                            startNewPage()
                        }
                        val imgLeft = MARGIN_X + CARD_PADDING_X
                        val destRect = RectF(imgLeft, cursorY, imgLeft + drawnImgW, cursorY + drawnImgH)
                        canvas.drawBitmap(
                            bitmap,
                            Rect(0, 0, bitmap.width, bitmap.height),
                            destRect,
                            bitmapPaint
                        )
                        canvas.drawRect(destRect, strokePaint)
                        cursorY += drawnImgH + 10f
                    } else if (msg.hasImage) {
                        canvas.drawText(
                            "[Picture not cached on this device]",
                            MARGIN_X + CARD_PADDING_X,
                            cursorY + 10f,
                            subtitlePaint
                        )
                        cursorY += 18f
                    }

                    // Paginate body line-by-line
                    var lineIdx = 0
                    val lineCount = bodyLayout.lineCount
                    while (lineIdx < lineCount) {
                        val firstLineTop = bodyLayout.getLineTop(lineIdx)
                        val available = bottomLimit - cursorY - 12f
                        if (available < 24f) {
                            startNewPage()
                            continue
                        }
                        var endLine = lineIdx
                        while (endLine < lineCount) {
                            val lineBottom = bodyLayout.getLineBottom(endLine)
                            if (lineBottom - firstLineTop > available && endLine > lineIdx) {
                                break
                            }
                            endLine++
                        }
                        val sliceBottom = bodyLayout.getLineBottom(endLine - 1)
                        val sliceHeight = (sliceBottom - firstLineTop).toFloat()

                        val sliceRect = RectF(
                            MARGIN_X,
                            cursorY - 4f,
                            MARGIN_X + CONTENT_WIDTH,
                            cursorY + sliceHeight + 8f
                        )
                        canvas.drawRoundRect(sliceRect, 8f, 8f, fillPaint)
                        canvas.drawRoundRect(sliceRect, 8f, 8f, strokePaint)

                        canvas.save()
                        canvas.clipRect(
                            MARGIN_X + CARD_PADDING_X,
                            cursorY,
                            MARGIN_X + CONTENT_WIDTH - CARD_PADDING_X,
                            cursorY + sliceHeight + 2f
                        )
                        canvas.translate(MARGIN_X + CARD_PADDING_X, cursorY - firstLineTop)
                        bodyLayout.draw(canvas)
                        canvas.restore()

                        cursorY += sliceHeight + 14f
                        lineIdx = endLine
                        if (lineIdx < lineCount) {
                            startNewPage()
                        }
                    }
                    cursorY += 6f
                }
            }

            drawFooter(canvas, pageNumber)
            doc.finishPage(page)
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    private fun drawMessageCardBackground(
        canvas: Canvas,
        isUser: Boolean,
        top: Float,
        height: Float,
        fillPaint: Paint,
        strokePaint: Paint
    ) {
        val rect = RectF(MARGIN_X, top, MARGIN_X + CONTENT_WIDTH, top + height)
        fillPaint.color = if (isUser) userBgColor else modelBgColor
        strokePaint.color = if (isUser) userBorderColor else modelBorderColor
        canvas.drawRoundRect(rect, 12f, 12f, fillPaint)
        canvas.drawRoundRect(rect, 12f, 12f, strokePaint)
    }

    private fun drawLayoutAt(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(100)
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    internal fun normalizeMarkdownForPdf(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace(Regex("```[A-Za-z0-9_+.-]*\\n"), "\n")
            .replace("```", "")
            .replace(Regex("^#{1,6}\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("__([^_]+)__"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1 ($2)")
            .trim()
    }
}
