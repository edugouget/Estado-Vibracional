package app.estadovibracional

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Um dos alarmes do dia: [numero] vai de 1 a [Plano.TOTAL]. */
data class Ocorrencia(val numero: Int, val quando: LocalDateTime)

/** Distribui 20 EVs entre [inicio] e [fim], incluindo os dois extremos. */
data class Plano(val inicio: LocalTime, val fim: LocalTime) {

    /** Se o fim é menor que o início, o período atravessa a meia-noite. */
    val duracaoMinutos: Int =
        Math.floorMod((fim.toSecondOfDay() - inicio.toSecondOfDay()) / 60, 24 * 60)

    val valido: Boolean get() = duracaoMinutos >= DURACAO_MINIMA

    private val deslocamentos: List<Long> =
        (0 until TOTAL).map { Math.round(it * duracaoMinutos / (TOTAL - 1.0)) }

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
        const val TOTAL = 20
        /** Garante ao menos um minuto entre um alarme e outro. */
        const val DURACAO_MINIMA = TOTAL - 1
    }
}
