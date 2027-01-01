package app.estadovibracional

import java.io.OutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Gera um .xlsx mínimo, sem bibliotecas. Data e hora são valores reais do Excel, não texto. */
object Xlsx {
    private const val XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG = "http://schemas.openxmlformats.org/package/2006"
    private const val TIPO = "application/vnd.openxmlformats-officedocument.spreadsheetml"
    private val EPOCA: LocalDate = LocalDate.of(1899, 12, 30)

    fun escrever(registros: List<Registro>, saida: OutputStream) {
        ZipOutputStream(saida).use { zip ->
            fun parte(nome: String, corpo: String) {
                zip.putNextEntry(ZipEntry(nome))
                zip.write((XML + corpo).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            parte(
                "[Content_Types].xml",
                """<Types xmlns="$PKG/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="$TIPO.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="$TIPO.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="$TIPO.styles+xml"/></Types>"""
            )
            parte(
                "_rels/.rels",
                """<Relationships xmlns="$PKG/relationships"><Relationship Id="rId1" Type="$REL/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
            )
            parte(
                "xl/workbook.xml",
                """<workbook xmlns="$MAIN" xmlns:r="$REL"><sheets><sheet name="Registros" sheetId="1" r:id="rId1"/></sheets></workbook>"""
            )
            parte(
                "xl/_rels/workbook.xml.rels",
                """<Relationships xmlns="$PKG/relationships"><Relationship Id="rId1" Type="$REL/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$REL/styles" Target="styles.xml"/></Relationships>"""
            )
            parte(
                "xl/styles.xml",
                """<styleSheet xmlns="$MAIN"><numFmts count="2"><numFmt numFmtId="164" formatCode="dd/mm/yyyy"/><numFmt numFmtId="165" formatCode="hh:mm"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="4"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs></styleSheet>"""
            )
            parte("xl/worksheets/sheet1.xml", folha(registros))
        }
    }

    private fun folha(registros: List<Registro>) = buildString {
        append("""<worksheet xmlns="$MAIN"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        append("""<cols><col min="1" max="1" width="12" customWidth="1"/><col min="2" max="3" width="8" customWidth="1"/><col min="4" max="4" width="48" customWidth="1"/></cols><sheetData><row r="1">""")
        listOf("Data", "Hora", "Nota", "Descrição").forEachIndexed { i, t -> append(texto("${'A' + i}1", t, 1)) }
        append("</row>")
        registros.forEachIndexed { i, r ->
            val l = i + 2
            val dia = ChronoUnit.DAYS.between(EPOCA, r.quando.toLocalDate())
            val hora = r.quando.toLocalTime().toSecondOfDay() / 86400.0
            append("""<row r="$l"><c r="A$l" s="2"><v>$dia</v></c><c r="B$l" s="3"><v>$hora</v></c><c r="C$l"><v>${r.nota.valor}</v></c>""")
            append(texto("D$l", r.nota.descricao, 0)).append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun texto(celula: String, valor: String, estilo: Int): String {
        val seguro = valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """<c r="$celula" s="$estilo" t="inlineStr"><is><t>$seguro</t></is></c>"""
    }
}
