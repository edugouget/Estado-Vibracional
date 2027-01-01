package app.estadovibracional

import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanoTest {
    private fun plano(a: String, b: String) = Plano(LocalTime.parse(a), LocalTime.parse(b))
    private fun em(s: String) = LocalDateTime.parse(s)

    @Test fun vinteHorariosDoInicioAoFim() {
        val h = plano("08:00", "22:00").horarios
        assertEquals(20, h.distinct().size)
        assertEquals(LocalTime.of(8, 0), h.first())
        assertEquals(LocalTime.of(22, 0), h.last())
        h.zipWithNext { a, b -> assertTrue((b.toSecondOfDay() - a.toSecondOfDay()) / 60 in 44..45) }
    }

    @Test fun avancaPeloDiaEViraParaOSeguinte() {
        val p = plano("08:00", "22:00")
        assertEquals(Ocorrencia(1, em("2027-01-01T08:00")), p.proximo(em("2027-01-01T07:59")))
        assertEquals(Ocorrencia(2, em("2027-01-01T08:44")), p.proximo(em("2027-01-01T08:00")))
        assertEquals(Ocorrencia(1, em("2027-01-02T08:00")), p.proximo(em("2027-01-01T22:00")))
    }

    @Test fun atravessaMeiaNoite() {
        val p = plano("20:00", "02:00")
        assertEquals(360, p.duracaoMinutos)
        assertEquals(Ocorrencia(20, em("2027-01-02T02:00")), p.proximo(em("2027-01-02T01:59")))
        assertEquals(Ocorrencia(1, em("2027-01-02T20:00")), p.proximo(em("2027-01-02T02:00")))
    }

    @Test fun quantidadeEscolhidaPeloUsuario() {
        val p = plano("08:00", "22:00")
        assertEquals(listOf("08:00", "15:00", "22:00"), p.copy(total = 3).horarios.map { it.toString() })
        assertEquals(100, p.copy(total = 100).horarios.distinct().size)
        assertFalse(p.copy(total = 0).valido)
        assertFalse(plano("08:00", "08:30").copy(total = 32).valido)

        val um = p.copy(total = 1)
        assertEquals(listOf(LocalTime.of(8, 0)), um.horarios)
        assertEquals(Ocorrencia(1, em("2027-01-02T08:00")), um.proximo(em("2027-01-01T08:00")))
        assertTrue(plano("08:00", "08:00").copy(total = 1).valido)
    }

    @Test fun periodoCurtoDemais() {
        assertFalse(plano("08:00", "08:00").valido)
        assertFalse(plano("08:00", "08:18").valido)
        assertTrue(plano("08:00", "08:19").valido)
        assertEquals(20, plano("08:00", "08:19").horarios.distinct().size)
    }
}
