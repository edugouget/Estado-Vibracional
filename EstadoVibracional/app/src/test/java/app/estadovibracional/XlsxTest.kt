package app.estadovibracional

import java.io.File
import java.time.LocalDateTime
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XlsxTest {
    /** O arquivo fica em app/build/ para também ser aberto em um programa de planilhas. */
    @Test fun geraPlanilhaBemFormada() {
        val arquivo = File("build/exemplo.xlsx").apply { parentFile!!.mkdirs() }
        val registros = Nota.entries.mapIndexed { i, n ->
            Registro(i + 1L, LocalDateTime.of(2027, 1, 1, 8 + i, 44), n)
        }
        Xlsx.escrever(registros, emptyList(), arquivo.outputStream())
        ZipFile(arquivo).use { zip ->
            val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            zip.entries().asSequence().forEach { xml.parse(zip.getInputStream(it)) }
            val folha = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).reader().readText()
            assertEquals(6, Regex("<row ").findAll(folha).count())
            assertTrue(folha.contains("<v>46388</v>")) // 01/01/2027
        }
    }
}
