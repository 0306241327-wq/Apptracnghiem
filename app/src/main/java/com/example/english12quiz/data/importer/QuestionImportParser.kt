package com.example.english12quiz.data.importer

import com.example.english12quiz.data.model.Question
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

object QuestionImportParser {
    const val MAX_QUESTIONS = 300
    const val MAX_FILE_BYTES = 8 * 1024 * 1024
    private const val MAX_XML_BYTES = 24 * 1024 * 1024
    private val required = listOf("text", "optiona", "optionb", "optionc", "optiond", "correctanswer")

    fun parse (fileName: String, bytes: ByteArray): List <Question> {
        require (bytes.isNotEmpty ()) { "File rỗng" }
        require (bytes.size <= MAX_FILE_BYTES) { "File vượt quá 8 MB" }
        val rows = when {
            fileName.lowercase (Locale.ROOT).endsWith (".csv") -> readCsv (bytes)
            fileName.lowercase (Locale.ROOT).endsWith (".xlsx") -> readXlsx (bytes)
            else -> throw IllegalArgumentException ("Chỉ hỗ trợ file .csv hoặc .xlsx (không hỗ trợ .xls)")
        }
        return rowsToQuestions (rows)
    }

    private fun readCsv (bytes: ByteArray): List <List <String>> {
        val content = bytes.toString(Charsets.UTF_8).removePrefix ("\uFEFF")
        for (delimiter in listOf(',', ';', '\t')) {
            val rows = parseDelimited (content, delimiter)
            val header = rows.firstOrNull ()?.map (::normalize).orEmpty ()
            if (required.all { it in header }) return rows
        }
        throw IllegalArgumentException (
            "CSV phải có cột text, optionA, optionB, optionC, optionD, correctAnswer"
        )
    }

    private fun parseDelimited (text: String, delimiter: Char): List <List <String>> {
        val rows = mutableListOf <List <String>> ()
        var row = mutableListOf <String> ()
        val cell = StringBuilder ()
        var quoted = false
        var i = 0
        while (i < text.length) {
            when (val ch = text [i]) {
                '"' -> {
                    if (quoted && i + 1 < text.length && text [i + 1] == '"') {
                        cell.append ('"')
                        i++
                    } else {
                        quoted = !quoted
                    }
                }
                delimiter -> if (!quoted) {
                    row.add (cell.toString ())
                    cell.setLength (0)
                } else cell.append (ch)
                '\r', '\n' -> if (!quoted) {
                    if (ch == '\r' && i + 1 < text.length && text [i + 1] == '\n') i++
                    row.add (cell.toString ())
                    cell.setLength(0)
                    if (row.any { it.isNotBlank () }) rows.add (row)
                    row = mutableListOf ()
                } else cell.append (ch)
                else -> cell.append (ch)
            }
            i++
        }
        require (!quoted) { "CSV có dấu nháy kép chưa đóng" }
        row.add (cell.toString ())
        if (row.any { it.isNotBlank () }) rows.add (row)
        return rows
    }

    private fun rowsToQuestions (rows: List <List <String>>): List <Question> {
        require (rows.isNotEmpty ()) { "File không có dòng tiêu đề" }
        val header = rows.first ().map (::normalize)
        require (required.all { it in header }) {
            "Thiếu cột bắt buộc: ${required.filterNot { it in header }.joinToString ()}"
        }
        require (header.size == header.toSet ().size) { "Tên cột bị trùng" }
        val indices = header.withIndex ().associate { it.value to it.index }
        fun get (row: List <String>, name: String): String =
            row.getOrNull (indices[name] ?: -1).orEmpty ().trim ()

        val questions = mutableListOf <Question> ()
        for ((index, row) in rows.drop (1).withIndex ()) {
            if (row.all { it.isBlank () }) continue
            val line = index + 2
            val text = get (row, "text")
            val a = get (row, "optiona")
            val b = get (row, "optionb")
            val c = get (row, "optionc")
            val d = get (row, "optiond")
            val answer = get (row, "correctanswer").uppercase (Locale.ROOT)
            require(listOf (text, a, b, c, d).all { it.isNotEmpty () }) {
                "Dòng $line: Nội dung và 4 đáp án không được để trống"
            }
            require (answer in listOf ("A", "B", "C", "D")) {
                "Dòng $line: correctAnswer phải là A, B, C hoặc D"
            }
            val rawPoints = get (row, "points")
            val points = if (rawPoints.isBlank ()) 1.0 else rawPoints.toDoubleOrNull()
            require (points != null && points.isFinite () && points > 0) {
                "Dòng $line: points phải là số lớn hơn 0"
            }
            questions.add (
                Question (text = text, optionA = a, optionB = b,
                    optionC = c, optionD = d, correctAnswer = answer, points = points)
            )
            require (questions.size <= MAX_QUESTIONS) {
                "Mỗi lần chỉ nhập tối đa $MAX_QUESTIONS câu hỏi"
            }
        }
        require (questions.isNotEmpty ()) { "File chưa có câu hỏi nào" }
        return questions
    }

    private fun normalize (value: String): String = value
        .removePrefix ("\uFEFF")
        .trim ()
        .lowercase  (Locale.ROOT)
        .replace (Regex ("[\\s_-]+"), "")

    private fun readXlsx (bytes: ByteArray): List <List<String>> {
        val xmlFiles = mutableMapOf<String, ByteArray>()
        var totalXmlBytes = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace ('\\', '/')
                val useEntry = !entry.isDirectory && (
                    name == "xl/workbook.xml" ||
                    name == "xl/_rels/workbook.xml.rels" ||
                    name == "xl/sharedStrings.xml" ||
                    (name.startsWith ("xl/worksheets/") && name.endsWith (".xml"))
                )
                if (useEntry) {
                    val output = ByteArrayOutputStream ()
                    val buffer = ByteArray (8192)
                    while (true) {
                        val read = zip.read (buffer)
                        if (read == -1) break
                        totalXmlBytes += read
                        require (totalXmlBytes <= MAX_XML_BYTES) { "Excel chứa quá nhiều dữ liệu XML" }
                        output.write (buffer, 0, read)
                    }
                    xmlFiles [name] = output.toByteArray ()
                }
                zip.closeEntry ()
            }
        }
        require (xmlFiles.isNotEmpty ()) { "Không đọc được cấu trúc .xlsx" }
        val sharedStrings = readSharedStrings (xmlFiles["xl/sharedStrings.xml"])
        val worksheetPath = findFirstWorksheet (xmlFiles)
        val worksheetBytes = xmlFiles [worksheetPath]
            ?: throw IllegalArgumentException ("Không tìm thấy sheet đầu tiên của Excel")
        val sheet = parseXml (worksheetBytes)
        val rowNodes = sheet.getElementsByTagNameNS ("*", "row")
        val rows = mutableListOf <List<String>> ()
        require (rowNodes.length <= MAX_QUESTIONS + 100) { "Sheet có quá nhiều dòng" }
        for (i in 0 until rowNodes.length) {
            val rowNode = rowNodes.item (i)
            val cells = mutableMapOf <Int, String> ()
            var nextColumn = 0
            for (j in 0 until rowNode.childNodes.length) {
                val node = rowNode.childNodes.item (j)
                if (node.nodeType != Node.ELEMENT_NODE || node.localName != "c") continue
                val cell = node as Element
                val columnLetters = cell.getAttribute ("r").takeWhile { it.isLetter() }
                val column = if (columnLetters.isEmpty ()) nextColumn else letterColumn (columnLetters)
                nextColumn = column + 1
                if (column !in 0..31) continue
                val type = cell.getAttribute ("t")
                val raw = when (type) {
                    "inlineStr" -> childTexts (cell, "t")
                    else -> firstChildText (cell, "v")
                }
                cells[column] = if (type == "s") {
                    val sharedIndex = raw.toIntOrNull ()
                        ?: throw IllegalArgumentException ("Ô Excel có chỉ số chuỗi không hợp lệ")
                    sharedStrings.getOrNull (sharedIndex)
                        ?: throw IllegalArgumentException ("Ô Excel tham chiếu chuỗi không tồn tại")
                } else raw
            }
            val maxCol = cells.keys.maxOrNull () ?: -1
            if (maxCol >= 0) rows.add ((0..maxCol).map { cells [it].orEmpty () })
        }
        return rows
    }

    private fun findFirstWorksheet (files: Map<String, ByteArray>): String {
        val wb = files ["xl/workbook.xml"]
        val rels = files ["xl/_rels/workbook.xml.rels"]
        if (wb != null && rels != null) {
            val document = parseXml (wb)
            val firstSheet = document.getElementsByTagNameNS ("*", "sheet").item (0) as? Element
            val relId = firstSheet?.getAttributeNS (
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id"
            ).orEmpty ()
            val relations = parseXml (rels).getElementsByTagNameNS ("*", "Relationship")
            for (i in 0 until relations.length) {
                val rel = relations.item (i) as Element
                if (rel.getAttribute ("Id") == relId) {
                    val target = rel.getAttribute ("Target").replace('\\', '/')
                    val path = if (target.startsWith ("/")) target.removePrefix ("/") else "xl/$target"
                    if (path in files) return path
                }
            }
        }
        return files.keys.filter { it.startsWith ("xl/worksheets/") && it.endsWith (".xml") }
            .sorted ().firstOrNull ()
            ?: throw IllegalArgumentException ("Excel không có sheet")
    }

    private fun readSharedStrings (bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList ()
        val document = parseXml (bytes)
        val items = document.getElementsByTagNameNS ("*", "si")
        return (0 until items.length).map { childTexts (items.item (it), "t") }
    }

    private fun firstChildText (node: Node, tag: String): String {
        val nodes = (node as Element).getElementsByTagNameNS ("*", tag)
        return if (nodes.length == 0) "" else nodes.item (0).textContent.orEmpty()
    }

    private fun childTexts (node: Node, tag: String): String {
        val nodes = (node as Element).getElementsByTagNameNS ("*", tag)
        return (0 until nodes.length).joinToString ("") { nodes.item (it).textContent.orEmpty () }
    }

    private fun letterColumn (label: String): Int {
        var number = 0
        for (char in label.uppercase (Locale.ROOT)) {
            if (char !in 'A'..'Z') break
            number = number * 26 + (char - 'A' + 1)
        }
        return number - 1
    }

    private fun parseXml (bytes: ByteArray): Document {
        require (!bytes.toString (Charsets.UTF_8).contains ("<!DOCTYPE", ignoreCase = true)) {
            "Excel không hợp lệ (DOCTYPE)"
        }
        val factory = DocumentBuilderFactory.newInstance ()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        runCatching { factory.setFeature ("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature ("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature ("http://xml.org/sax/features/external-parameter-entities", false) }
        return factory.newDocumentBuilder ().parse (ByteArrayInputStream (bytes))
    }
}
