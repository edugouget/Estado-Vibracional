package app.estadovibracional

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Um conjunto de registros e a média das suas notas. */
data class Grupo(val nome: String, val media: Double, val quantidade: Int)

/** Um ponto do eixo horizontal de um gráfico; sem [grupo] quando não há registros ali. */
data class Posicao(val rotulo: String, val grupo: Grupo?)

data class Extremos(val melhor: Grupo, val pior: Grupo)

private val BRASIL: Locale = Locale.forLanguageTag("pt-BR")

/** Uma casa decimal, com vírgula. */
fun decimal(valor: Double): String = String.format(BRASIL, "%.1f", valor)

/** As contas da aba Resumo. */
class Resumo(private val registros: List<Registro>) {
    val total = registros.size
    val media: Double = if (registros.isEmpty()) 0.0 else registros.map { it.nota.valor }.average()

    /** Quantos registros há de cada nota, de 0 a 4. */
    val porNota: List<Int> = Nota.entries.map { n -> registros.count { it.nota == n } }

    /** Da primeira à última hora com registros. */
    val porHora: List<Posicao> = agrupar { it.quando.hour }.let { grupos ->
        if (grupos.isEmpty()) emptyList()
        else (grupos.keys.min()..grupos.keys.max()).map { h ->
            Posicao("${h}h", grupos[h]?.let { grupo("das ${h}h às ${(h + 1) % 24}h", it) })
        }
    }

    val porDiaDaSemana: List<Posicao> = agrupar { it.quando.dayOfWeek }.let { grupos ->
        DayOfWeek.entries.map { d ->
            Posicao(DIAS[d.ordinal].take(3), grupos[d]?.let { grupo(DIAS[d.ordinal], it) })
        }
    }

    private val porData: List<Grupo> =
        agrupar { it.quando.toLocalDate() }.toSortedMap().map { (dia, r) -> grupo(dia.format(DIA), r) }

    /** Dia a dia; em períodos longos, semana a semana. */
    val porSemana: Boolean
    val evolucao: List<Posicao>

    init {
        val dias = registros.map { it.quando.toLocalDate() }
        val extensao = if (dias.isEmpty()) 0 else ChronoUnit.DAYS.between(dias.min(), dias.max())
        porSemana = extensao > MAXIMO_DE_DIAS
        val passo = if (porSemana) 7L else 1L
        fun inicio(dia: LocalDate) =
            if (porSemana) dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) else dia
        val grupos = agrupar { inicio(it.quando.toLocalDate()) }
        evolucao = if (dias.isEmpty()) emptyList()
        else generateSequence(inicio(dias.min())) { it.plusDays(passo) }.takeWhile { it <= dias.max() }.map { dia ->
            val nome = if (porSemana) "semana de ${dia.format(DIA)}" else dia.format(DIA)
            Posicao(dia.format(DIA_CURTO), grupos[dia]?.let { grupo(nome, it) })
        }.toList()
    }

    val horarios: Extremos? = extremos(porHora.mapNotNull { it.grupo })
    val diasDaSemana: Extremos? = extremos(porDiaDaSemana.mapNotNull { it.grupo })
    val datas: Extremos? = extremos(porData)

    private fun <K> agrupar(chave: (Registro) -> K): Map<K, List<Registro>> = registros.groupBy(chave)

    private fun grupo(nome: String, r: List<Registro>) = Grupo(nome, r.map { it.nota.valor }.average(), r.size)

    companion object {
        /** Com menos registros que isso, a média de um horário ou dia diz pouco. */
        const val MINIMO = 3
        private const val MAXIMO_DE_DIAS = 60
        private val DIAS = listOf("segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo")
        private val DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        private val DIA_CURTO = DateTimeFormatter.ofPattern("dd/MM")

        /** Nulo se não há dois grupos comparáveis com médias diferentes. No empate, vale o que tem mais registros. */
        fun extremos(grupos: List<Grupo>): Extremos? {
            val validos = grupos.filter { it.quantidade >= MINIMO }.sortedByDescending { it.quantidade }
            val melhor = validos.maxByOrNull { it.media } ?: return null
            val pior = validos.minBy { it.media }
            return if (melhor.media > pior.media) Extremos(melhor, pior) else null
        }
    }
}
