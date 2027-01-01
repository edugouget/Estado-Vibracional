package app.estadovibracional

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Um dos alarmes do dia: [numero] vai de 1 a [Plano.total]. */
data class Ocorrencia(val numero: Int, val quando: LocalDateTime)

/** Distribui [total] EVs entre [inicio] e [fim], incluindo os dois extremos. Com um só, ele fica no início. */
data class Plano(val inicio: LocalTime, val fim: LocalTime, val total: Int = TOTAL_PADRAO) {

    /** Se o fim é menor que o início, o período atravessa a meia-noite. */
    val duracaoMinutos: Int =
        Math.floorMod((fim.toSecondOfDay() - inicio.toSecondOfDay()) / 60, 24 * 60)

    /** Garante ao menos um minuto entre um alarme e outro. */
    val duracaoMinima: Int get() = total - 1

    val valido: Boolean get() = total in LIMITES && duracaoMinutos >= duracaoMinima

    private val deslocamentos: List<Long> =
        (0 until total).map { Math.round(it * duracaoMinutos / (total - 1.0).coerceAtLeast(1.0)) }

    val horarios: List<LocalTime> get() = deslocamentos.map { inicio.plusMinutes(it) }

    fun proximo(agora: LocalDateTime): Ocorrencia {
        require(valido)
        val hoje: LocalDate = agora.toLocalDate()
        // Ontem entra na conta por causa dos períodos que atravessam a meia-noite.
        return (-1L..1L).asSequence()
            .flatMap { dia ->
                val base = hoje.plusDays(dia).atTime(inicio)
                deslocamentos.asSequence().mapIndexed { i, d -> Ocorrencia(i + 1, base.plusMinutes(d)) }
            }
            .first { it.quando.isAfter(agora) }
    }

    companion object {
        const val TOTAL_PADRAO = 20
        val LIMITES = 1..100
    }
}
