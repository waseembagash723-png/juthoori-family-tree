package com.example.core.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.core.model.FamilyMember
import com.example.core.model.FamilyRelationship
import com.example.core.model.FamilyTree
import com.example.core.model.MemberGender
import com.example.core.model.RelationshipType
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class ExportFormat { PNG, JPG, PDF }
enum class ExportLayoutType { PORTRAIT, LANDSCAPE, POSTER, MULTI_PAGE }
enum class ExportScope { ENTIRE_TREE, BRANCH, GENERATION }

enum class FamilyCardTemplate { ROYAL_EMERALD, HERITAGE_PARCHMENT, DEEP_NAVY }

data class FamilyCardSpec(
    val familyName: String,
    val treeTitle: String,
    val motto: String,
    val oldestAncestor: String,
    val branchName: String,
    val qrContent: String,
    val template: FamilyCardTemplate,
    val primaryHex: Int,
    val accentHex: Int
)

object ExportEngine {

    private fun loadHeritageTypeface(context: Context): Typeface {
        return try {
            ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
    }

    private fun loadDisplayTypeface(context: Context): Typeface {
        return try {
            ResourcesCompat.getFont(context, R.font.amiri) ?: Typeface.DEFAULT_BOLD
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }
    }

    fun renderFamilyTreeBitmap(
        context: Context,
        family: FamilyTree,
        members: List<FamilyMember>,
        relationships: List<FamilyRelationship>,
        layoutType: ExportLayoutType,
        isArabic: Boolean,
        darkMode: Boolean = false
    ): Bitmap {
        val treeLayout = TreeLayoutEngine.computeLayout(
            members = members,
            relationships = relationships,
            displayMode = TreeDisplayMode.CLASSIC
        )

        val (targetW, targetH) = when (layoutType) {
            ExportLayoutType.PORTRAIT -> 1240 to 1754
            ExportLayoutType.LANDSCAPE -> 1754 to 1240
            ExportLayoutType.POSTER -> 2480 to 1754
            ExportLayoutType.MULTI_PAGE -> 1754 to 1240
        }

        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawTreePageOnCanvas(
            context = context,
            canvas = canvas,
            pageWidth = targetW.toFloat(),
            pageHeight = targetH.toFloat(),
            family = family,
            layout = treeLayout,
            isArabic = isArabic,
            darkMode = darkMode,
            pageNumber = 1,
            totalPages = 1,
            viewportOffsetX = 0f,
            viewportOffsetY = 0f,
            fitEntireTree = true
        )
        return bitmap
    }

    fun exportTreeToFile(
        context: Context,
        family: FamilyTree,
        members: List<FamilyMember>,
        relationships: List<FamilyRelationship>,
        format: ExportFormat,
        layoutType: ExportLayoutType,
        isArabic: Boolean,
        darkMode: Boolean = false
    ): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = family.familyName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "juthoori_tree" }

        return when (format) {
            ExportFormat.PNG, ExportFormat.JPG -> {
                val bitmap = renderFamilyTreeBitmap(context, family, members, relationships, layoutType, isArabic, darkMode)
                val ext = if (format == ExportFormat.PNG) "png" else "jpg"
                val file = File(dir, "${safeName}_tree.$ext")
                FileOutputStream(file).use { out ->
                    val comp = if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    bitmap.compress(comp, 95, out)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            ExportFormat.PDF -> {
                val treeLayout = TreeLayoutEngine.computeLayout(members, relationships, displayMode = TreeDisplayMode.CLASSIC)
                val (pageW, pageH) = when (layoutType) {
                    ExportLayoutType.PORTRAIT -> 595 to 842
                    ExportLayoutType.LANDSCAPE -> 842 to 595
                    ExportLayoutType.POSTER -> 1190 to 842
                    ExportLayoutType.MULTI_PAGE -> 842 to 595
                }
                val pdf = PdfDocument()

                if (layoutType == ExportLayoutType.MULTI_PAGE && (treeLayout.totalWidth > pageW * 1.4f || treeLayout.totalHeight > pageH * 1.4f)) {
                    val cols = max(1, ceil((treeLayout.totalWidth / (pageW * 0.85f)).toDouble()).toInt()).coerceAtMost(4)
                    val rows = max(1, ceil((treeLayout.totalHeight / (pageH * 0.75f)).toDouble()).toInt()).coerceAtMost(4)
                    val totalPages = cols * rows
                    var pageNum = 1
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                            val page = pdf.startPage(pageInfo)
                            drawTreePageOnCanvas(
                                context = context,
                                canvas = page.canvas,
                                pageWidth = pageW.toFloat(),
                                pageHeight = pageH.toFloat(),
                                family = family,
                                layout = treeLayout,
                                isArabic = isArabic,
                                darkMode = darkMode,
                                pageNumber = pageNum,
                                totalPages = totalPages,
                                viewportOffsetX = c * (treeLayout.totalWidth / cols),
                                viewportOffsetY = r * (treeLayout.totalHeight / rows),
                                fitEntireTree = false,
                                tileCols = cols,
                                tileRows = rows
                            )
                            pdf.finishPage(page)
                            pageNum++
                        }
                    }
                } else {
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
                    val page = pdf.startPage(pageInfo)
                    drawTreePageOnCanvas(
                        context = context,
                        canvas = page.canvas,
                        pageWidth = pageW.toFloat(),
                        pageHeight = pageH.toFloat(),
                        family = family,
                        layout = treeLayout,
                        isArabic = isArabic,
                        darkMode = darkMode,
                        pageNumber = 1,
                        totalPages = 1,
                        viewportOffsetX = 0f,
                        viewportOffsetY = 0f,
                        fitEntireTree = true
                    )
                    pdf.finishPage(page)
                }

                val file = File(dir, "${safeName}_tree.pdf")
                FileOutputStream(file).use { out -> pdf.writeTo(out) }
                pdf.close()
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }
    }

    private fun drawTreePageOnCanvas(
        context: Context,
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        family: FamilyTree,
        layout: TreeLayoutResult,
        isArabic: Boolean,
        darkMode: Boolean,
        pageNumber: Int,
        totalPages: Int,
        viewportOffsetX: Float,
        viewportOffsetY: Float,
        fitEntireTree: Boolean,
        tileCols: Int = 1,
        tileRows: Int = 1
    ) {
        val bgColor = if (darkMode) Color.parseColor("#0B1519") else Color.parseColor("#F8F8F4")
        val primaryColor = Color.parseColor("#075B40")
        val goldColor = Color.parseColor("#D6B15E")
        val cardColor = if (darkMode) Color.parseColor("#172C25") else Color.WHITE
        val textColor = if (darkMode) Color.parseColor("#F1F4F1") else Color.parseColor("#202A25")
        val subTextColor = if (darkMode) Color.parseColor("#A7B5AE") else Color.parseColor("#78827C")

        val bodyTypeface = loadHeritageTypeface(context)
        val displayTypeface = loadDisplayTypeface(context)

        canvas.drawColor(bgColor)

        val headerH = pageHeight * 0.11f
        val footerH = pageHeight * 0.06f

        // Header bar
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor }
        canvas.drawRect(0f, 0f, pageWidth, headerH, headerPaint)
        val goldLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            strokeWidth = max(2f, pageHeight * 0.004f)
        }
        canvas.drawLine(0f, headerH, pageWidth, headerH, goldLinePaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = displayTypeface
            textSize = max(16f, headerH * 0.42f)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(family.treeTitle.ifBlank { family.familyName }, pageWidth / 2f, headerH * 0.52f, titlePaint)

        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            typeface = bodyTypeface
            textSize = max(10f, headerH * 0.22f)
            textAlign = Paint.Align.CENTER
        }
        val subText = if (isArabic) "جذوري – شجرة العائلة والتراث" else "Juthoori – Family Tree & Heritage"
        canvas.drawText(subText, pageWidth / 2f, headerH * 0.82f, subtitlePaint)

        // Draw tree inside safe content box
        val contentRect = RectF(24f, headerH + 20f, pageWidth - 24f, pageHeight - footerH - 16f)
        canvas.save()
        canvas.clipRect(contentRect)

        val scale = if (fitEntireTree) {
            min(
                contentRect.width() / layout.totalWidth,
                contentRect.height() / layout.totalHeight
            ).coerceAtMost(1.8f)
        } else {
            min(
                (contentRect.width() * tileCols) / layout.totalWidth,
                (contentRect.height() * tileRows) / layout.totalHeight
            ).coerceAtMost(1.6f)
        }

        val scaledW = layout.totalWidth * scale
        val scaledH = layout.totalHeight * scale
        val offsetX = if (fitEntireTree) {
            contentRect.left + (contentRect.width() - scaledW) / 2f - layout.minX * scale
        } else {
            contentRect.left - (layout.minX + viewportOffsetX) * scale
        }
        val offsetY = if (fitEntireTree) {
            contentRect.top + (contentRect.height() - scaledH) / 2f - layout.minY * scale
        } else {
            contentRect.top - (layout.minY + viewportOffsetY) * scale
        }

        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        // Draw edges
        val parentEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14845B")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val spouseEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        for (edge in layout.edges) {
            if (edge.type == RelationshipType.PARENT_CHILD) {
                val midY = (edge.fromY + edge.toY) / 2f
                canvas.drawLine(edge.fromX, edge.fromY, edge.fromX, midY, parentEdgePaint)
                canvas.drawLine(edge.fromX, midY, edge.toX, midY, parentEdgePaint)
                canvas.drawLine(edge.toX, midY, edge.toX, edge.toY, parentEdgePaint)
            } else {
                canvas.drawLine(edge.fromX, edge.fromY, edge.toX, edge.toY, spouseEdgePaint)
            }
        }

        // Draw nodes
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardColor; style = Paint.Style.FILL }
        val maleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val femaleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val nodeNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            typeface = bodyTypeface
            textSize = 18f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val nodeMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subTextColor
            typeface = bodyTypeface
            textSize = 13f
            textAlign = Paint.Align.CENTER
        }

        for (node in layout.nodes) {
            val rect = RectF(
                node.x - node.width / 2f,
                node.y - node.height / 2f,
                node.x + node.width / 2f,
                node.y + node.height / 2f
            )
            canvas.drawRoundRect(rect, 18f, 18f, cardFill)
            canvas.drawRoundRect(
                rect,
                18f,
                18f,
                if (node.member.genderEnum() == MemberGender.MALE) maleStroke else femaleStroke
            )

            val genText = if (isArabic) "الجيل ${node.generation + 1}" else "Gen ${node.generation + 1}"
            val yearText = if (!node.member.hideBirthDate && node.member.birthYear != null) {
                " • ${node.member.birthYear}"
            } else ""

            val nameLayout = StaticLayout.Builder.obtain(
                node.member.fullName,
                0,
                node.member.fullName.length,
                nodeNamePaint,
                (node.width - 18f).toInt()
            ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .build()

            canvas.save()
            canvas.translate(node.x, node.y - 24f)
            nameLayout.draw(canvas)
            canvas.restore()

            canvas.drawText("$genText$yearText", node.x, node.y + 34f, nodeMetaPaint)
        }
        canvas.restore()

        // Footer with page number
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subTextColor
            typeface = bodyTypeface
            textSize = max(9f, footerH * 0.4f)
            textAlign = Paint.Align.CENTER
        }
        val pageLabel = if (isArabic) "صفحة $pageNumber من $totalPages • جذوري" else "Page $pageNumber of $totalPages • Juthoori"
        canvas.drawText(pageLabel, pageWidth / 2f, pageHeight - footerH * 0.35f, footerPaint)
    }

    fun renderFamilyCardBitmap(
        context: Context,
        spec: FamilyCardSpec,
        isArabic: Boolean
    ): Bitmap {
        val width = 1080
        val height = 1480
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bg = when (spec.template) {
            FamilyCardTemplate.ROYAL_EMERALD -> spec.primaryHex
            FamilyCardTemplate.HERITAGE_PARCHMENT -> Color.parseColor("#F8F8F4")
            FamilyCardTemplate.DEEP_NAVY -> Color.parseColor("#0B1519")
        }
        val textPrimary = when (spec.template) {
            FamilyCardTemplate.HERITAGE_PARCHMENT -> Color.parseColor("#202A25")
            else -> Color.WHITE
        }
        val textSecondary = when (spec.template) {
            FamilyCardTemplate.HERITAGE_PARCHMENT -> Color.parseColor("#5B6660")
            else -> Color.parseColor("#DCE7E1")
        }

        val displayTypeface = loadDisplayTypeface(context)
        val bodyTypeface = loadHeritageTypeface(context)

        canvas.drawColor(bg)

        // Gold border frame
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.accentHex
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawRoundRect(RectF(40f, 40f, width - 40f, height - 40f), 42f, 42f, borderPaint)
        borderPaint.strokeWidth = 3f
        canvas.drawRoundRect(RectF(62f, 62f, width - 62f, height - 62f), 32f, 32f, borderPaint)

        // Brand tag
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.accentHex
            typeface = bodyTypeface
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(if (isArabic) "جذوري • بطاقة العائلة" else "JUTHOORI • FAMILY CARD", width / 2f, 155f, brandPaint)

        // Family Name
        val familyTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            typeface = displayTypeface
            textSize = 84f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(spec.familyName.ifBlank { "Family" }, width / 2f, 320f, familyTitlePaint)

        // Tree Title
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            typeface = bodyTypeface
            textSize = 42f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(spec.treeTitle, width / 2f, 400f, subPaint)

        // Divider
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.accentHex
            strokeWidth = 4f
        }
        canvas.drawLine(240f, 455f, width - 240f, 455f, divPaint)

        // Motto / Ancestor / Branch
        val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            typeface = bodyTypeface
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        var currentY = 545f
        if (spec.motto.isNotBlank()) {
            canvas.drawText("“${spec.motto}”", width / 2f, currentY, detailPaint)
            currentY += 80f
        }
        if (spec.oldestAncestor.isNotBlank()) {
            val label = if (isArabic) "الجد المؤسس: ${spec.oldestAncestor}" else "Founding Ancestor: ${spec.oldestAncestor}"
            canvas.drawText(label, width / 2f, currentY, subPaint)
            currentY += 70f
        }
        if (spec.branchName.isNotBlank()) {
            val branchLabel = if (isArabic) "الفرع: ${spec.branchName}" else "Branch: ${spec.branchName}"
            canvas.drawText(branchLabel, width / 2f, currentY, subPaint)
        }

        // QR Code frame
        val qrSize = 360
        val qrBitmap = QrCodeGenerator.generateQrBitmap(
            content = spec.qrContent,
            sizePx = qrSize,
            foregroundColor = Color.parseColor("#075B40"),
            backgroundColor = Color.WHITE
        )
        val qrLeft = (width - qrSize) / 2f
        val qrTop = 830f
        val qrFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(
            RectF(qrLeft - 24f, qrTop - 24f, qrLeft + qrSize + 24f, qrTop + qrSize + 24f),
            28f,
            28f,
            qrFramePaint
        )
        canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)

        val scanLabel = if (isArabic) "امسح الرمز للانضمام المصرح به" else "Scan for authorized family access"
        canvas.drawText(scanLabel, width / 2f, qrTop + qrSize + 85f, brandPaint)

        return bitmap
    }

    fun exportCardToFile(
        context: Context,
        spec: FamilyCardSpec,
        format: ExportFormat,
        isArabic: Boolean
    ): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val bitmap = renderFamilyCardBitmap(context, spec, isArabic)
        val safeName = spec.familyName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "family_card" }

        return when (format) {
            ExportFormat.PNG, ExportFormat.JPG -> {
                val ext = if (format == ExportFormat.PNG) "png" else "jpg"
                val file = File(dir, "${safeName}_card.$ext")
                FileOutputStream(file).use { out ->
                    val comp = if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    bitmap.compress(comp, 95, out)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            ExportFormat.PDF -> {
                val pdf = PdfDocument()
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                val page = pdf.startPage(pageInfo)
                val destRect = RectF(20f, 20f, 575f, 822f)
                page.canvas.drawBitmap(bitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
                val file = File(dir, "${safeName}_card.pdf")
                FileOutputStream(file).use { out -> pdf.writeTo(out) }
                pdf.close()
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }
    }

    fun shareExportedUri(context: Context, uri: Uri, format: ExportFormat, title: String) {
        val mime = when (format) {
            ExportFormat.PNG -> "image/png"
            ExportFormat.JPG -> "image/jpeg"
            ExportFormat.PDF -> "application/pdf"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
