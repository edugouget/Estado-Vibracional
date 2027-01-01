package app.estadovibracional

import java.time.LocalDateTime

enum class Nota(val valor: Int, val descricao: String) {
    ZERO(0, "Tentei instalar o EV, mas não senti nada."),
    UM(1, "Percebi a energia circular com dificuldade."),
    DOIS(2, "Percebi a energia circular com facilidade."),
    TRES(3, "Percebi o EV."),
    QUATRO(4, "Percebi o EV intensamente.");

    companion object {
        fun de(valor: Int) = entries.first { it.valor == valor }
    }
}

data class Registro(val id: Long, val quando: LocalDateTime, val nota: Nota)
