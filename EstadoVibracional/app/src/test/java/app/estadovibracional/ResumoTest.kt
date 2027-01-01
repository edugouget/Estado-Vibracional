package app.estadovibracional

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumoTest {
    private var id = 0L
    private fun r(quando: String, vararg notas: Int) =
        notas.mapIndexed { i, n -> Registro(++id, LocalDateTime.parse(quando).plusMinutes(i.toLong()), Nota.de(n)) }

    @Test fun achaMelhorEPiorHorarioEDia() {
        // 01/01/2027 é uma sexta; 04/01/2027, uma segunda.
        val resumo = Resumo(
            r("2027-01-01T08:00", 4, 4, 3) + r("2027-01-01T23:10", 1, 1, 2) +
                r("2027-01-04T08:30", 3, 3, 3) + r("2027-01-04T10:00", 0) // um só registro não conta
        )
        assertEquals("das 8h às 9h", resumo.horarios!!.melhor.nome)
        assertEquals(6, resumo.horarios.melhor.quantidade)
        assertEquals("das 23h às 0h", resumo.horarios.pior.nome)
        assertEquals("sexta", resumo.diasDaSemana!!.melhor.nome)
        assertEquals("segunda", resumo.diasDaSemana.pior.nome)
        assertEquals("01/01/2027", resumo.datas!!.melhor.nome)
        assertEquals(listOf(1, 2, 1, 4, 2), resumo.porNota)
        assertEquals("2,4", decimal(resumo.media))
    }

    @Test fun eixosIncluemAsFalhas() {
        val resumo = Resumo(r("2027-01-01T08:00", 4) + r("2027-01-04T11:00", 2))
        assertEquals(listOf("8h", "9h", "10h", "11h"), resumo.porHora.map { it.rotulo })
        assertEquals(listOf("01/01", "02/01", "03/01", "04/01"), resumo.evolucao.map { it.rotulo })
        assertNull(resumo.evolucao[1].grupo)
        assertEquals(7, resumo.porDiaDaSemana.size)
        assertNull(resumo.horarios)
        assertFalse(resumo.porSemana)
    }

    @Test fun periodoLongoVaiPorSemana() {
        val resumo = Resumo(r("2026-10-01T08:00", 4, 2) + r("2027-01-04T11:00", 2))
        assertTrue(resumo.porSemana)
        assertEquals("28/09", resumo.evolucao.first().rotulo)
        assertEquals("04/01", resumo.evolucao.last().rotulo)
        assertEquals(3, resumo.evolucao.sumOf { it.grupo?.quantidade ?: 0 })
    }

    @Test fun semRegistrosOuSemDiferenca() {
        assertTrue(Resumo(emptyList()).evolucao.isEmpty())
        assertNull(Resumo(r("2027-01-01T08:00", 3, 3, 3) + r("2027-01-02T10:00", 3, 3, 3)).horarios)
    }
}
