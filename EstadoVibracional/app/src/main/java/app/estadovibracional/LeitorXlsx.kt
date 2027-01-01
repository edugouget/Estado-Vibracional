package app.estadovibracional

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.floor
import kotlin.math.roundToLong
import org.w3c.dom.Document
import org.w3c.dom.Element

/** A planilha existe, mas tem algo que o usuário precisa corrigir. */
class PlanilhaInvalida(mensagem: String) : Exception(mensagem)

/** Lê de volta a planilha do app, mesmo depois de salva por Excel, LibreOffice ou Google Planilhas. */
object LeitorXlsx {
    data class Conteudo(val linhas: List<Linha>, val colunasExtras: List<String>)

    private val DIAS = listOf("d/M/uuuu", "uuuu-MM-dd").map(DateTimeFormatter::ofPattern)
    private val HORAS = listOf("H:mm", "H:mm:ss").map(DateTimeFormatter::ofPattern)
    private const val SEGUNDOS = 86400L

    fun ler(bytes: ByteArray): Conteudo {
        val partes = HashMap<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { partes[it.name.removePrefix("/")] = zip.readBytes() }
        }
        fun xml(nome: String): Document? = partes[nome]?.let {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                .newDocumentBuilder().parse(it.inputStream())
        }

        val livro = xml("xl/workbook.xml") ?: throw PlanilhaInvalida("O arquivo não é uma planilha do Excel.")
        val idFolha = livro.todos("sheet").first().let { folha ->
            (0 until folha.attributes.length).map(folha.attributes::item)
                .first { it.localName == "id" && it.namespaceURI != null }.nodeValue
        }
        val alvo = xml("xl/_rels/workbook.xml.rels")!!.todos("Relationship")
            .first { it.getAttribute("Id") == idFolha }.getAttribute("Target")
        val folha = xml(if (alvo.startsWith("/")) alvo.drop(1) else "xl/$alvo")!!
        val textos = xml("xl/sharedStrings.xml")?.todos("si")?.map(::textoDe).orEmpty()
        val base1904 = livro.todos("workbookPr").any { it.getAttribute("date1904") in setOf("1", "true") }
        val epoca = if (base1904) LocalDate.of(1904, 1, 1) else LocalDate.of(1899, 12, 30)

        var numeroAnterior = 0
        val tabela = folha.todos("row").map { linha ->
            val numero = linha.getAttribute("r").toIntOrNull() ?: (numeroAnterior + 1)
            numeroAnterior = numero
            var coluna = -1
            numero to linha.todos("c").associate { c ->
                val ref = c.getAttribute("r")
                coluna = if (ref.isEmpty()) coluna + 1 else indice(ref)
                coluna to celula(c, textos)
            }.filterValues { it.valor.isNotBlank() }
        }.filter { it.second.isNotEmpty() }

        val titulos = tabela.firstOrNull()?.second.orEmpty().mapValues { it.value.valor.trim() }
        fun achar(vararg nomes: String) =
            titulos.entries.find { t -> nomes.any { it.equals(t.value, ignoreCase = true) } }?.key
        fun exigir(nome: String) = achar(nome)
            ?: throw PlanilhaInvalida("Falta a coluna \"$nome\" na primeira linha da planilha.")

        val cData = exigir("Data")
        val cHora = exigir("Hora")
        val cNota = exigir("Nota")
        val cDescricao = achar("Descrição", "Descricao")
        val cComentario = achar("Comentário", "Comentario")
        val cId = achar("ID")
        val conhecidas = setOfNotNull(cData, cHora, cNota, cDescricao, cComentario, cId)
        val cExtras = tabela.flatMap { it.second.keys }.distinct().filter { it !in conhecidas }.sorted()

        val linhas = tabela.drop(1).map { (numero, celulas) ->
            fun erro(campo: String): Nothing =
                throw PlanilhaInvalida("Linha $numero da planilha: $campo.")
            val dia = celulas[cData]?.let { data(it, epoca) } ?: erro("data vazia ou inválida")
            val hora = celulas[cHora]?.let(::hora) ?: erro("hora vazia ou inválida")
            val valor = celulas[cNota]?.valor?.trim()?.toDoubleOrNull()
            val nota = Nota.entries.find { it.valor.toDouble() == valor } ?: erro("a nota deve ser de 0 a 4")
            Linha(
                id = cId?.let(celulas::get)?.valor?.toDoubleOrNull()?.toLong(),
                quando = LocalDateTime.of(dia, hora),
                nota = nota,
                extras = cExtras.map { celulas[it] ?: Celula("", false) }.dropLastWhile { it.valor.isEmpty() },
                comentario = cComentario?.let { celulas[it]?.valor.orEmpty() },
            )
        }
        return Conteudo(linhas, cExtras.map { titulos[it].orEmpty() })
    }

    private fun celula(c: Element, textos: List<String>): Celula {
        val valor = c.todos("v").firstOrNull()?.textContent.orEmpty()
        return when (c.getAttribute("t")) {
            "s" -> Celula(valor.trim().toIntOrNull()?.let(textos::getOrNull).orEmpty(), false)
            "inlineStr" -> Celula(c.todos("is").firstOrNull()?.let(::textoDe).orEmpty(), false)
            "", "n" -> Celula(valor, valor.toDoubleOrNull() != null)
            else -> Celula(valor, false)
        }
    }

    private fun data(c: Celula, epoca: LocalDate): LocalDate? =
        if (c.numero) c.valor.toDouble().takeIf { it in 1.0..2_958_465.0 }?.let { epoca.plusDays(floor(it).toLong()) }
        else tentar(DIAS) { LocalDate.parse(c.valor.trim(), it) }

    private fun hora(c: Celula): LocalTime? =
        if (c.numero) c.valor.toDouble().takeIf { it >= 0 }?.let {
            LocalTime.ofSecondOfDay(((it - floor(it)) * SEGUNDOS).roundToLong() % SEGUNDOS)
        } else tentar(HORAS) { LocalTime.parse(c.valor.trim(), it) }

    private fun <T> tentar(formatos: List<DateTimeFormatter>, ler: (DateTimeFormatter) -> T): T? =
        formatos.firstNotNullOfOrNull {
            try { ler(it) } catch (_: DateTimeParseException) { null }
        }

    /** Junta os trechos de texto, sem as anotações fonéticas. */
    private fun textoDe(e: Element): String =
        e.todos("t").filter { it.parentNode.localName != "rPh" }.joinToString("") { it.textContent }

    /** "B7" vira 1. */
    private fun indice(ref: String): Int =
        ref.takeWhile { it.isLetter() }.fold(0) { n, letra -> n * 26 + (letra.uppercaseChar() - 'A' + 1) } - 1

    private fun Document.todos(nome: String) = documentElement.todos(nome)
    private fun Element.todos(nome: String): List<Element> =
        getElementsByTagNameNS("*", nome).let { l -> List(l.length) { l.item(it) as Element } }
}
