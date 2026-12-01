package com.example.service

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.Inflater

/**
 * Streaming, low-memory pure-Kotlin PDF page text extractor for standalone in-app PDF-to-RAG conversion.
 *
 * Scans PDF object boundaries using buffered file/byte-array I/O and records ONLY compact headers and
 * byte offsets—completely skipping embedded image/font binary streams so even 50–150 MB illustrated
 * PDFs convert cleanly without OutOfMemoryError.
 */
object PdfTextExtractor {

    data class ExtractedPdfPage(
        val pageNumber: Int, // 1-indexed
        val text: String
    )

    data class ExtractedPdfDocument(
        val pages: List<ExtractedPdfPage>,
        val totalPagesDetected: Int
    ) {
        val readablePagesCount: Int
            get() = pages.count { it.text.length >= 30 }
    }

    private data class IndexedPdfObject(
        val objNum: Int,
        val genNum: Int,
        val header: String,
        val streamStart: Long,
        val streamEnd: Long
    )

    private interface ByteSliceSource : AutoCloseable {
        val size: Long
        fun readRange(start: Long, length: Int): ByteArray
    }

    private class FileSliceSource(file: File) : ByteSliceSource {
        private val raf = RandomAccessFile(file, "r")
        override val size: Long = raf.length()

        override fun readRange(start: Long, length: Int): ByteArray {
            if (start < 0L || start >= size || length <= 0) return ByteArray(0)
            val safeLen = minOf(length.toLong(), size - start).toInt().coerceAtLeast(0)
            val buf = ByteArray(safeLen)
            raf.seek(start)
            var totalRead = 0
            while (totalRead < safeLen) {
                val r = raf.read(buf, totalRead, safeLen - totalRead)
                if (r <= 0) break
                totalRead += r
            }
            return if (totalRead == safeLen) buf else buf.copyOf(totalRead)
        }

        override fun close() {
            runCatching { raf.close() }
        }
    }

    private class ArraySliceSource(private val bytes: ByteArray) : ByteSliceSource {
        override val size: Long = bytes.size.toLong()

        override fun readRange(start: Long, length: Int): ByteArray {
            if (start < 0L || start >= size || length <= 0) return ByteArray(0)
            val s = start.toInt()
            val e = minOf(bytes.size.toLong(), start + length).toInt()
            return bytes.copyOfRange(s, e)
        }

        override fun close() = Unit
    }

    private const val MAX_SCAN_CHUNK_BYTES = 256 * 1024
    private const val SCAN_OVERLAP_BYTES = 256
    private const val MAX_HEADER_SLICE_BYTES = 16 * 1024
    private const val MAX_TEXT_STREAM_RAW_BYTES = 2 * 1024 * 1024
    private const val MAX_DECOMPRESSED_STREAM_BYTES = 2 * 1024 * 1024

    private val OBJ_START_REGEX = Regex("""(\d{1,7})\s+(\d{1,4})\s+obj\b""")
    private val REF_REGEX = Regex("""(\d+)\s+\d+\s+R""")
    private val CONTENTS_ARRAY_REGEX = Regex("""/Contents\s*\[([^\]]+)\]""")
    private val CONTENTS_SINGLE_REGEX = Regex("""/Contents\s+(\d+\s+\d+\s+R)""")
    private val TO_UNICODE_REGEX = Regex("""/ToUnicode\s+(\d+)\s+\d+\s+R""")
    private val KIDS_ARRAY_REGEX = Regex("""/Kids\s*\[([^\]]+)\]""")
    private val PAGE_TYPE_REGEX = Regex("""/Type\s*/Page(?![s\w])""")
    private val PAGES_TYPE_REGEX = Regex("""/Type\s*/Pages\b""")
    private val PARENT_PAGES_REGEX = Regex("""/Pages\s+(\d+)\s+\d+\s+R""")
    private val BT_ET_REGEX = Regex("""BT(.*?)ET""", setOf(RegexOption.DOT_MATCHES_ALL))

    fun extractTextFromPdfFile(file: File): ExtractedPdfDocument {
        if (!file.exists() || !file.isFile || file.length() < 16L) {
            return ExtractedPdfDocument(emptyList(), 0)
        }
        return try {
            FileSliceSource(file).use { source ->
                extractFromSource(source)
            }
        } catch (_: Throwable) {
            ExtractedPdfDocument(emptyList(), 0)
        }
    }

    fun extractTextFromPdfBytes(pdfBytes: ByteArray): ExtractedPdfDocument {
        if (pdfBytes.size < 16) return ExtractedPdfDocument(emptyList(), 0)
        return try {
            ArraySliceSource(pdfBytes).use { source ->
                extractFromSource(source)
            }
        } catch (_: Throwable) {
            ExtractedPdfDocument(emptyList(), 0)
        }
    }

    private fun extractFromSource(source: ByteSliceSource): ExtractedPdfDocument {
        val headerPreviewBytes = source.readRange(0L, minOf(1024L, source.size).toInt())
        val headerPreview = String(headerPreviewBytes, Charsets.ISO_8859_1)
        if (!headerPreview.contains("%PDF-")) {
            return ExtractedPdfDocument(emptyList(), 0)
        }

        val objOffsets = scanObjectStarts(source)
        if (objOffsets.isEmpty()) return ExtractedPdfDocument(emptyList(), 0)

        val objects = LinkedHashMap<Int, IndexedPdfObject>(objOffsets.size)
        for (i in objOffsets.indices) {
            val (objNum, genNum, bodyStart) = objOffsets[i]
            val nextObjBoundary = if (i + 1 < objOffsets.size) objOffsets[i + 1].third else source.size
            val previewLen = minOf(MAX_HEADER_SLICE_BYTES.toLong(), nextObjBoundary - bodyStart).toInt()
            if (previewLen <= 0) continue

            val previewStr = String(source.readRange(bodyStart, previewLen), Charsets.ISO_8859_1)
            val endObjRel = previewStr.indexOf("endobj")
            val streamMarkerIdx = previewStr.indexOf("stream")

            if (streamMarkerIdx >= 0 && (endObjRel < 0 || streamMarkerIdx < endObjRel)) {
                val dictPart = previewStr.substring(0, streamMarkerIdx)
                if (isBinaryNonTextStream(dictPart)) {
                    // Record header without ever loading image/font stream bytes
                    objects[objNum] = IndexedPdfObject(
                        objNum = objNum,
                        genNum = genNum,
                        header = dictPart,
                        streamStart = -1L,
                        streamEnd = -1L
                    )
                    continue
                }

                var dataStart = bodyStart + streamMarkerIdx + 6L
                val crlfCheck = source.readRange(dataStart, 2)
                if (crlfCheck.isNotEmpty() && crlfCheck[0] == '\r'.code.toByte()) {
                    dataStart++
                    if (crlfCheck.size > 1 && crlfCheck[1] == '\n'.code.toByte()) dataStart++
                } else if (crlfCheck.isNotEmpty() && crlfCheck[0] == '\n'.code.toByte()) {
                    dataStart++
                }

                val endStreamAbs = findEndStreamOffset(source, dataStart, nextObjBoundary)
                objects[objNum] = IndexedPdfObject(
                    objNum = objNum,
                    genNum = genNum,
                    header = dictPart,
                    streamStart = dataStart,
                    streamEnd = endStreamAbs
                )
            } else {
                val headerSlice = if (endObjRel >= 0) previewStr.substring(0, endObjRel) else previewStr
                objects[objNum] = IndexedPdfObject(
                    objNum = objNum,
                    genNum = genNum,
                    header = headerSlice,
                    streamStart = -1L,
                    streamEnd = -1L
                )
            }
        }

        // Parse referenced ToUnicode CMap objects sequentially (releasing each stream immediately)
        val combinedCMap = HashMap<Int, String>(512)
        val toUnicodeObjIds = objects.values
            .flatMap { TO_UNICODE_REGEX.findAll(it.header).mapNotNull { m -> m.groupValues[1].toIntOrNull() }.toList() }
            .toSet()

        for (id in toUnicodeObjIds) {
            val mapObj = objects[id] ?: continue
            val rawStream = readAndDecodeStream(source, mapObj) ?: continue
            val cmapText = String(rawStream, Charsets.ISO_8859_1)
            parseCMapInto(cmapText, combinedCMap)
        }

        // Order /Page objects via Catalog -> Pages tree; fall back to natural object order
        val orderedPageObjs = resolveOrderedPageObjects(objects)
        val pages = ArrayList<ExtractedPdfPage>(orderedPageObjs.size)

        for ((index, pageObj) in orderedPageObjs.withIndex()) {
            val contentRefs = resolveContentObjectRefs(pageObj.header)
            val sb = StringBuilder()
            for (refId in contentRefs) {
                val contentObj = objects[refId] ?: continue
                val streamBytes = readAndDecodeStream(source, contentObj) ?: continue
                val streamStr = String(streamBytes, Charsets.ISO_8859_1)
                if (streamStr.contains("beginbfchar") || streamStr.contains("beginbfrange")) {
                    parseCMapInto(streamStr, combinedCMap)
                    continue
                }
                val pageSegment = extractTextFromContentStream(streamStr, combinedCMap)
                if (pageSegment.isNotBlank()) {
                    if (sb.isNotEmpty()) sb.append('\n')
                    sb.append(pageSegment)
                }
            }
            val cleaned = cleanExtractedPageText(sb.toString())
            pages.add(ExtractedPdfPage(pageNumber = index + 1, text = cleaned))
        }

        return ExtractedPdfDocument(
            pages = pages,
            totalPagesDetected = orderedPageObjs.size
        )
    }

    private fun scanObjectStarts(source: ByteSliceSource): List<Triple<Int, Int, Long>> {
        val found = ArrayList<Triple<Int, Int, Long>>(256)
        val seenOffsets = HashSet<Long>(256)
        var offset = 0L
        while (offset < source.size) {
            val readLen = minOf((MAX_SCAN_CHUNK_BYTES + SCAN_OVERLAP_BYTES).toLong(), source.size - offset).toInt()
            val chunkBytes = source.readRange(offset, readLen)
            if (chunkBytes.isEmpty()) break
            val chunkStr = String(chunkBytes, Charsets.ISO_8859_1)
            for (m in OBJ_START_REGEX.findAll(chunkStr)) {
                val absStart = offset + m.range.first
                val bodyStart = offset + m.range.last + 1L
                // Ensure the match isn't inside the middle of a binary token by checking preceding char
                val prevValid = m.range.first == 0 || chunkStr[m.range.first - 1].let {
                    it == '\n' || it == '\r' || it == ' ' || it == '\t'
                }
                if (!prevValid) continue
                if (seenOffsets.add(absStart)) {
                    val objNum = m.groupValues[1].toIntOrNull() ?: continue
                    val genNum = m.groupValues[2].toIntOrNull() ?: 0
                    found.add(Triple(objNum, genNum, bodyStart))
                }
            }
            if (offset + readLen >= source.size) break
            offset += MAX_SCAN_CHUNK_BYTES
        }
        return found
    }

    private fun isBinaryNonTextStream(dictHeader: String): Boolean {
        return dictHeader.contains("/Subtype /Image") ||
            dictHeader.contains("/Subtype/Image") ||
            dictHeader.contains("/DCTDecode") ||
            dictHeader.contains("/JPXDecode") ||
            dictHeader.contains("/JBIG2Decode") ||
            dictHeader.contains("/CCITTFaxDecode") ||
            dictHeader.contains("/Length1")
    }

    private fun findEndStreamOffset(
        source: ByteSliceSource,
        dataStart: Long,
        upperBound: Long
    ): Long {
        if (dataStart >= upperBound) return dataStart
        val maxSearchEnd = minOf(upperBound, dataStart + MAX_TEXT_STREAM_RAW_BYTES)
        var pos = dataStart
        while (pos < maxSearchEnd) {
            val len = minOf((64 * 1024 + 32).toLong(), maxSearchEnd - pos).toInt()
            val slice = String(source.readRange(pos, len), Charsets.ISO_8859_1)
            val idx = slice.indexOf("endstream")
            if (idx >= 0) {
                var absEnd = pos + idx
                // Trim trailing CR/LF right before endstream
                val tailCheck = source.readRange(maxOf(dataStart, absEnd - 2L), minOf(2L, absEnd - dataStart).toInt())
                var k = tailCheck.size - 1
                while (k >= 0 && (tailCheck[k] == '\n'.code.toByte() || tailCheck[k] == '\r'.code.toByte())) {
                    absEnd--
                    k--
                }
                return absEnd.coerceAtLeast(dataStart)
            }
            if (pos + len >= maxSearchEnd) break
            pos += 64 * 1024
        }
        return dataStart
    }

    private fun readAndDecodeStream(source: ByteSliceSource, obj: IndexedPdfObject): ByteArray? {
        if (obj.streamStart < 0L || obj.streamEnd <= obj.streamStart) return null
        val rawLenLong = obj.streamEnd - obj.streamStart
        if (rawLenLong <= 0L || rawLenLong > MAX_TEXT_STREAM_RAW_BYTES) return null

        val raw = source.readRange(obj.streamStart, rawLenLong.toInt())
        if (raw.isEmpty()) return null
        if (!obj.header.contains("/FlateDecode")) return raw

        return runCatching {
            val inflater = Inflater()
            try {
                inflater.setInput(raw)
                val out = ByteArrayOutputStream(minOf(raw.size * 3, 64 * 1024))
                val buffer = ByteArray(4096)
                var guard = 0
                while (!inflater.finished() && guard < 1500 && out.size() < MAX_DECOMPRESSED_STREAM_BYTES) {
                    guard++
                    val count = inflater.inflate(buffer)
                    if (count > 0) {
                        out.write(buffer, 0, count)
                    } else if (inflater.needsInput() || inflater.needsDictionary()) {
                        break
                    }
                }
                out.toByteArray()
            } finally {
                runCatching { inflater.end() }
            }
        }.getOrNull() ?: raw
    }

    private fun resolveOrderedPageObjects(objects: Map<Int, IndexedPdfObject>): List<IndexedPdfObject> {
        val rootCatalog = objects.values.firstOrNull { it.header.contains("/Type") && it.header.contains("/Catalog") }
        val rootPagesId = rootCatalog?.let { PARENT_PAGES_REGEX.find(it.header)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            ?: objects.values.firstOrNull { PAGES_TYPE_REGEX.containsMatchIn(it.header) }?.objNum

        if (rootPagesId != null) {
            val ordered = mutableListOf<IndexedPdfObject>()
            val visited = HashSet<Int>()
            fun walk(nodeId: Int) {
                if (!visited.add(nodeId)) return
                val node = objects[nodeId] ?: return
                val kidsMatch = KIDS_ARRAY_REGEX.find(node.header)
                if (kidsMatch != null && (PAGES_TYPE_REGEX.containsMatchIn(node.header) || !PAGE_TYPE_REGEX.containsMatchIn(node.header))) {
                    val kidRefs = REF_REGEX.findAll(kidsMatch.groupValues[1]).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
                    for (kidId in kidRefs) {
                        walk(kidId)
                    }
                } else if (PAGE_TYPE_REGEX.containsMatchIn(node.header) || node.header.contains("/Contents")) {
                    ordered.add(node)
                }
            }
            walk(rootPagesId)
            if (ordered.isNotEmpty()) return ordered
        }

        return objects.values.filter { PAGE_TYPE_REGEX.containsMatchIn(it.header) }
    }

    private fun resolveContentObjectRefs(pageHeader: String): List<Int> {
        val arrMatch = CONTENTS_ARRAY_REGEX.find(pageHeader)
        if (arrMatch != null) {
            return REF_REGEX.findAll(arrMatch.groupValues[1])
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .toList()
        }
        val singleMatch = CONTENTS_SINGLE_REGEX.find(pageHeader)
        if (singleMatch != null) {
            val ref = REF_REGEX.find(singleMatch.groupValues[1])?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (ref != null) return listOf(ref)
        }
        return emptyList()
    }

    private fun parseCMapInto(cmapText: String, target: MutableMap<Int, String>) {
        val bfcharBlock = Regex("""beginbfchar(.*?)endbfchar""", setOf(RegexOption.DOT_MATCHES_ALL))
        for (block in bfcharBlock.findAll(cmapText)) {
            val pairRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
            for (pair in pairRegex.findAll(block.groupValues[1])) {
                val src = pair.groupValues[1].toIntOrNull(16) ?: continue
                val dst = decodeUtf16Hex(pair.groupValues[2])
                if (dst.isNotEmpty()) target[src] = dst
            }
        }

        val bfrangeBlock = Regex("""beginbfrange(.*?)endbfrange""", setOf(RegexOption.DOT_MATCHES_ALL))
        for (block in bfrangeBlock.findAll(cmapText)) {
            val rangeRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
            for (range in rangeRegex.findAll(block.groupValues[1])) {
                val start = range.groupValues[1].toIntOrNull(16) ?: continue
                val end = range.groupValues[2].toIntOrNull(16) ?: continue
                var dstStart = range.groupValues[3].toIntOrNull(16) ?: continue
                if (end - start in 0..512) {
                    for (code in start..end) {
                        target[code] = String(Character.toChars(dstStart))
                        dstStart++
                    }
                }
            }
        }
    }

    private fun extractTextFromContentStream(stream: String, cMap: Map<Int, String>): String {
        val sb = StringBuilder()
        val blocks = BT_ET_REGEX.findAll(stream).map { it.groupValues[1] }.toList()
        val targets = if (blocks.isNotEmpty()) blocks else listOf(stream)

        for (block in targets) {
            var i = 0
            val len = block.length
            val lineBuf = StringBuilder()
            while (i < len) {
                when (val ch = block[i]) {
                    '(' -> {
                        val (lit, nextIdx) = readPdfLiteralString(block, i)
                        lineBuf.append(lit)
                        i = nextIdx
                    }
                    '<' -> {
                        if (i + 1 < len && block[i + 1] == '<') {
                            i += 2
                        } else {
                            val endHex = block.indexOf('>', i + 1)
                            if (endHex > i) {
                                val hex = block.substring(i + 1, endHex)
                                lineBuf.append(decodePdfHexString(hex, cMap))
                                i = endHex + 1
                            } else {
                                i++
                            }
                        }
                    }
                    '\n', '\r' -> {
                        if (lineBuf.isNotEmpty()) {
                            val segment = lineBuf.toString().trim()
                            if (segment.isNotEmpty()) {
                                sb.append(segment).append(' ')
                            }
                            lineBuf.clear()
                        }
                        i++
                    }
                    'T' -> {
                        if (i + 1 < len && (block[i + 1] == 'd' || block[i + 1] == 'D' || block[i + 1] == '*')) {
                            if (lineBuf.isNotEmpty()) {
                                sb.append(lineBuf).append('\n')
                                lineBuf.clear()
                            } else if (sb.isNotEmpty() && sb.last() != '\n') {
                                sb.append('\n')
                            }
                        }
                        i++
                    }
                    else -> {
                        if (ch == '\'' || ch == '"') {
                            if (lineBuf.isNotEmpty()) {
                                sb.append(lineBuf).append('\n')
                                lineBuf.clear()
                            }
                        }
                        i++
                    }
                }
            }
            if (lineBuf.isNotEmpty()) {
                sb.append(lineBuf).append('\n')
            }
        }
        return sb.toString()
    }

    private fun readPdfLiteralString(src: String, openParenIndex: Int): Pair<String, Int> {
        val out = ByteArrayOutputStream()
        var i = openParenIndex + 1
        var depth = 1
        val len = src.length
        while (i < len && depth > 0) {
            val c = src[i]
            if (c == '\\' && i + 1 < len) {
                val next = src[i + 1]
                when (next) {
                    'n' -> { out.write('\n'.code); i += 2 }
                    'r' -> { out.write('\r'.code); i += 2 }
                    't' -> { out.write('\t'.code); i += 2 }
                    'b' -> { out.write('\b'.code); i += 2 }
                    'f' -> { out.write(12); i += 2 }
                    '(', ')', '\\' -> { out.write(next.code); i += 2 }
                    '\r' -> {
                        i += if (i + 2 < len && src[i + 2] == '\n') 3 else 2
                    }
                    '\n' -> { i += 2 }
                    in '0'..'7' -> {
                        var octEnd = i + 2
                        while (octEnd < len && octEnd < i + 4 && src[octEnd] in '0'..'7') {
                            octEnd++
                        }
                        val octVal = src.substring(i + 1, octEnd).toIntOrNull(8) ?: 32
                        out.write(octVal and 0xFF)
                        i = octEnd
                    }
                    else -> { out.write(next.code); i += 2 }
                }
            } else if (c == '(') {
                depth++
                out.write('('.code)
                i++
            } else if (c == ')') {
                depth--
                if (depth > 0) out.write(')'.code)
                i++
            } else {
                out.write(c.code and 0xFF)
                i++
            }
        }
        val bytes = out.toByteArray()
        val decoded = if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        } else {
            val utf8 = String(bytes, Charsets.UTF_8)
            if (utf8.contains('\uFFFD')) String(bytes, Charsets.ISO_8859_1) else utf8
        }
        return decoded to i
    }

    private fun decodePdfHexString(rawHex: String, cMap: Map<Int, String>): String {
        val clean = rawHex.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (clean.isEmpty()) return ""
        val padded = if (clean.length % 2 != 0) "${clean}0" else clean
        if (padded.startsWith("FEFF", ignoreCase = true) && padded.length >= 4) {
            return decodeUtf16Hex(padded.substring(4))
        }
        if (cMap.isNotEmpty() && padded.length % 4 == 0) {
            val sb = StringBuilder()
            var matchedAny = false
            for (idx in padded.indices step 4) {
                val code = padded.substring(idx, idx + 4).toIntOrNull(16) ?: continue
                val mapped = cMap[code]
                if (mapped != null) {
                    sb.append(mapped)
                    matchedAny = true
                } else if (code in 0x20..0x7E || code in 0x0600..0x06FF) {
                    sb.append(code.toChar())
                }
            }
            if (matchedAny) return sb.toString()
        }
        if (cMap.isNotEmpty() && padded.length % 2 == 0) {
            val sb = StringBuilder()
            var matchedAny = false
            for (idx in padded.indices step 2) {
                val code = padded.substring(idx, idx + 2).toIntOrNull(16) ?: continue
                val mapped = cMap[code]
                if (mapped != null) {
                    sb.append(mapped)
                    matchedAny = true
                } else if (code in 0x20..0x7E) {
                    sb.append(code.toChar())
                }
            }
            if (matchedAny) return sb.toString()
        }

        if (padded.length % 4 == 0) {
            val sb = StringBuilder()
            var looksUnicode = true
            for (idx in padded.indices step 4) {
                val code = padded.substring(idx, idx + 4).toIntOrNull(16) ?: 0
                if (code !in 0x0020..0x007E && code !in 0x0600..0x06FF && code !in 0xFB50..0xFEFF && code != 0x000A) {
                    looksUnicode = false
                    break
                }
                sb.append(code.toChar())
            }
            if (looksUnicode && sb.isNotEmpty()) return sb.toString()
        }

        val byteArr = ByteArray(padded.length / 2) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        return String(byteArr, Charsets.ISO_8859_1)
    }

    private fun decodeUtf16Hex(hex: String): String {
        val clean = hex.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (clean.length < 2) return ""
        return if (clean.length % 4 == 0) {
            buildString {
                for (i in clean.indices step 4) {
                    val code = clean.substring(i, i + 4).toIntOrNull(16) ?: continue
                    if (code > 0) append(code.toChar())
                }
            }
        } else {
            val code = clean.toIntOrNull(16) ?: return ""
            if (code > 0) String(Character.toChars(code)) else ""
        }
    }

    private fun cleanExtractedPageText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace('\u0000', ' ')
            .replace(Regex("[\\x01-\\x08\\x0B\\x0C\\x0E-\\x1F]"), " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
