package app.estadovibracional

import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class LeitorXlsxTest {
    private val registros = (0 until 1440).map {
        Registro(it + 1L, LocalDateTime.of(2027, 1, 1, 0, 0, 20).plusMinutes(it.toLong()), Nota.de(it % 5))
    }

    private fun escrever(r: List<Registro>, extras: List<String> = emptyList()) =
        ByteArrayOutputStream().also { Xlsx.escrever(r, extras, it) }.toByteArray()

    /** Um arquivo como o Excel grava: textos compartilhados e colunas fora de ordem. */
    private fun excel(linhas: String): ByteArray {
        val ns = """xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main""""
        val textos = listOf("Nota", "Hora", "Data", "Local", "casa & rua", "1/2/2027", "07:05", "abc")
        return ByteArrayOutputStream().also { saida ->
            ZipOutputStream(saida).use { zip ->
                mapOf(
                    "xl/workbook.xml" to """<workbook $ns xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="a" sheetId="4" r:id="rId9"/></sheets></workbook>""",
                    "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId9" Target="/xl/worksheets/folha.xml"/></Relationships>""",
                    "xl/sharedStrings.xml" to "<sst $ns>" + textos.joinToString("") { "<si><t>${it.replace("&", "&amp;")}</t></si>" } + "</sst>",
                    "xl/worksheets/folha.xml" to """<worksheet $ns><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c><c r="E1" t="s"><v>3</v></c></row>$linhas</sheetData></worksheet>""",
                ).forEach { (nome, corpo) -> zip.putNextEntry(ZipEntry(nome)); zip.write(corpo.toByteArray()) }
            }
        }.toByteArray()
    }

    @Test fun leDeVoltaOQueEscreveu() {
        val linhas = LeitorXlsx.ler(escrever(registros)).linhas
        assertEquals(registros, linhas.map { Registro(it.id!!, it.quando, it.nota, it.extras) })
        assertEquals(Conciliacao(emptyList(), emptyList(), emptyList()), Conciliacao.comparar(registros, linhas))
    }

    @Test fun guardaComentarios() {
        val r = registros.take(3).mapIndexed { i, r -> r.copy(comentario = listOf("calmo & \"leve\" <1>\nlinha 2", "", "😀")[i]) }
        val linhas = LeitorXlsx.ler(escrever(r)).linhas
        assertEquals(r.map { it.comentario }, linhas.map { it.comentario })

        // Apagar o texto na planilha apaga no app; ao juntar planilhas, ou sem a coluna, o do app fica.
        val limpa = listOf(linhas[0].copy(comentario = ""))
        assertEquals("", Conciliacao.comparar(r.take(1), limpa).alterados.single().comentario)
        assertTrue(Conciliacao.comparar(r.take(1), limpa, usarIds = false).alterados.isEmpty())
        assertTrue(Conciliacao.comparar(r.take(1), listOf(linhas[0].copy(comentario = null))).alterados.isEmpty())
    }

    @Test fun preservaColunasDoUsuario() {
        val r = registros.take(2).map { it.copy(extras = listOf(Celula("sono < 6h", false), Celula("7.5", true))) }
        val lido = LeitorXlsx.ler(escrever(r, listOf("Obs", "Horas")))
        assertEquals(listOf("Obs", "Horas"), lido.colunasExtras)
        assertEquals(r.map { it.extras }, lido.linhas.map { it.extras })
    }

    @Test fun leArquivoSalvoPeloExcelEIgnoraLinhasVazias() {
        val lido = LeitorXlsx.ler(
            excel("""<row r="2"><c r="A2"/></row><row r="5"><c r="A5"><v>3</v></c><c r="B5" t="s"><v>6</v></c><c r="C5" t="s"><v>5</v></c><c r="E5" t="s"><v>4</v></c></row>""")
        )
        assertEquals(listOf("Local"), lido.colunasExtras)
        assertEquals(
            listOf(Linha(null, LocalDateTime.of(2027, 2, 1, 7, 5), Nota.TRES, listOf(Celula("casa & rua", false)))),
            lido.linhas,
        )
    }

    @Test fun apontaALinhaComErro() {
        fun erro(linha: String) = assertThrows(PlanilhaInvalida::class.java) { LeitorXlsx.ler(excel(linha)) }.message!!
        assertTrue(erro("""<row r="3"><c r="A3"><v>7</v></c><c r="B3"><v>0.5</v></c><c r="C3"><v>46388</v></c></row>""").contains("Linha 3"))
        assertTrue(erro("""<row r="4"><c r="A4"><v>1</v></c><c r="B4" t="s"><v>7</v></c><c r="C4"><v>46388</v></c></row>""").contains("hora"))
        assertTrue(erro("""<row r="6"><c r="A6"><v>1</v></c></row>""").contains("data"))
    }

    @Test fun identificaEdicoesNovasEFaltas() {
        val (a, b, c) = registros
        val hora = a.quando.plusHours(3)
        val m = Conciliacao.comparar(
            listOf(a, b, c),
            listOf(
                Linha(a.id, hora, Nota.QUATRO, emptyList()),
                Linha(null, b.quando, b.nota, emptyList()), // igual a b, sem ID
                Linha(a.id, hora, Nota.ZERO, emptyList()), // linha copiada com o mesmo ID
            ),
        )
        assertEquals(listOf(Registro(a.id, hora, Nota.QUATRO)), m.alterados)
        assertEquals(listOf(Nota.ZERO), m.novas.map { it.nota })
        assertEquals(listOf(c), m.faltando)
    }

    /** Opcional: confere um arquivo regravado por um programa de planilhas de verdade. */
    @Test fun leArquivoDoLibreOffice() {
        val arquivo = File("build/libreoffice.xlsx")
        assumeTrue(arquivo.exists())
        assertEquals(Nota.entries, LeitorXlsx.ler(arquivo.readBytes()).linhas.map { it.nota })
    }
}
