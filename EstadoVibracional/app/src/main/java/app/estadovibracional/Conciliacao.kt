package app.estadovibracional

import java.time.LocalDateTime

/**
 * Uma linha lida da planilha. Sem [id] quando foi digitada pelo usuário.
 * [comentario] é nulo quando a planilha não tem essa coluna.
 */
data class Linha(
    val id: Long?,
    val quando: LocalDateTime,
    val nota: Nota,
    val extras: List<Celula>,
    val comentario: String? = null,
)

/** O que mudou na planilha em relação ao que o app tem guardado. */
data class Conciliacao(
    val alterados: List<Registro>,
    val novas: List<Linha>,
    val faltando: List<Registro>,
) {
    companion object {
        /** Casa as linhas pelo id e, na falta dele, por data, hora e nota iguais. */
        fun comparar(banco: List<Registro>, linhas: List<Linha>, usarIds: Boolean = true): Conciliacao {
            val restantes = banco.associateByTo(LinkedHashMap()) { it.id }
            val alterados = mutableListOf<Registro>()

            fun casar(registro: Registro, linha: Linha) {
                restantes.remove(registro.id)
                // Ao juntar duas planilhas, um comentário vazio não apaga o que já existe no app.
                val comentario = linha.comentario?.takeIf { usarIds || it.isNotEmpty() } ?: registro.comentario
                val novo = Registro(registro.id, linha.quando, linha.nota, linha.extras, comentario)
                if (novo != registro) alterados += novo
            }

            val semId = linhas.filter { linha ->
                val registro = if (usarIds) linha.id?.let(restantes::get) else null
                registro?.let { casar(it, linha) }
                registro == null
            }
            val novas = semId.filter { linha ->
                val igual = restantes.values.find { it.quando == linha.quando && it.nota == linha.nota }
                igual?.let { casar(it, linha) }
                igual == null
            }
            return Conciliacao(alterados, novas, restantes.values.toList())
        }
    }
}
