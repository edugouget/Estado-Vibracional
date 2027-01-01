package app.estadovibracional

import android.content.Context
import androidx.core.content.edit
import java.time.LocalTime

class Ajustes(context: Context) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var plano: Plano
        get() = Plano(
            LocalTime.parse(prefs.getString("inicio", "08:00")),
            LocalTime.parse(prefs.getString("fim", "22:00")),
        )
        set(v) = prefs.edit {
            putString("inicio", v.inicio.toString())
            putString("fim", v.fim.toString())
        }

    var alarmesLigados: Boolean
        get() = prefs.getBoolean("ligados", false)
        set(v) = prefs.edit { putBoolean("ligados", v) }

    /** Verdadeiro se há registros que ainda não chegaram à planilha. */
    var planilhaPendente: Boolean
        get() = prefs.getBoolean("pendente", false)
        set(v) = prefs.edit(commit = true) { putBoolean("pendente", v) }
}
