package app.estadovibracional

import android.content.Context
import androidx.core.content.edit
import java.time.LocalTime

/** Como o app avisa a hora do EV. */
enum class Modo(val nome: String, val descricao: String) {
    NOTIFICACAO("Notificação", "Um toque curto, com vibração."),
    ALARME("Alarme", "Toca e vibra sem parar, até você desligar."),
}

class Ajustes(context: Context) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var plano: Plano
        get() = Plano(
            LocalTime.parse(prefs.getString("inicio", "08:00")),
            LocalTime.parse(prefs.getString("fim", "22:00")),
            prefs.getInt("total", Plano.TOTAL_PADRAO),
        )
        set(v) = prefs.edit {
            putString("inicio", v.inicio.toString())
            putString("fim", v.fim.toString())
            putInt("total", v.total)
        }

    var alarmesLigados: Boolean
        get() = prefs.getBoolean("ligados", false)
        set(v) = prefs.edit { putBoolean("ligados", v) }

    var modo: Modo
        get() = Modo.entries.find { it.name == prefs.getString("modo", null) } ?: Modo.NOTIFICACAO
        set(v) = prefs.edit { putString("modo", v.name) }

    /** Som do alarme contínuo; nulo para usar o padrão do celular. */
    var somUri: String?
        get() = prefs.getString("somUri", null)
        set(v) = prefs.edit { putString("somUri", v) }

    var somNome: String?
        get() = prefs.getString("somNome", null)
        set(v) = prefs.edit { putString("somNome", v) }

    /** Impressão digital da última versão da planilha que o app gravou ou leu. */
    var planilhaHash: String?
        get() = prefs.getString("planilhaHash", null)
        set(v) = prefs.edit(commit = true) { putString("planilhaHash", v) }

    /** Planilha escolhida pelo usuário; nulo quando é a que o próprio app criou. */
    var planilhaVinculada: String?
        get() = prefs.getString("planilhaVinculada", null)
        set(v) = prefs.edit(commit = true) { putString("planilhaVinculada", v) }

    /** Esta instalação já teve uma planilha em Documentos. */
    var planilhaCriada: Boolean
        get() = prefs.getBoolean("planilhaCriada", false)
        set(v) = prefs.edit(commit = true) { putBoolean("planilhaCriada", v) }

    /** O usuário preferiu a planilha na pasta Documentos, criada no primeiro registro. */
    var planilhaNoCelular: Boolean
        get() = prefs.getBoolean("planilhaNoCelular", false)
        set(v) = prefs.edit(commit = true) { putBoolean("planilhaNoCelular", v) }

    /** Primeiro uso: ainda não se sabe onde guardar a planilha. */
    val semPlanilha: Boolean
        get() = !planilhaCriada && planilhaVinculada == null && !planilhaNoCelular

    /** Títulos das colunas que o usuário acrescentou. */
    var colunasExtras: List<String>
        get() = prefs.getString("colunasExtras", null)?.split(SEPARADOR).orEmpty()
        set(v) = prefs.edit(commit = true) {
            putString("colunasExtras", if (v.isEmpty()) null else v.joinToString(SEPARADOR))
        }

    /** Verdadeiro se há registros que ainda não chegaram à planilha. */
    var planilhaPendente: Boolean
        get() = prefs.getBoolean("pendente", false)
        set(v) = prefs.edit(commit = true) { putBoolean("pendente", v) }

    private companion object {
        const val SEPARADOR = "\u001F"
    }
}
