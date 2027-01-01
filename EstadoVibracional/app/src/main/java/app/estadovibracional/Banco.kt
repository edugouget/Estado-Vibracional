package app.estadovibracional

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDateTime

class Banco private constructor(context: Context) :
    SQLiteOpenHelper(context, "registros.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE registro (id INTEGER PRIMARY KEY AUTOINCREMENT, quando TEXT NOT NULL, " +
            "nota INTEGER NOT NULL, extras TEXT NOT NULL DEFAULT '', comentario TEXT NOT NULL DEFAULT '')"
    )

    override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) {
        if (antiga < 2) db.execSQL("ALTER TABLE registro ADD COLUMN extras TEXT NOT NULL DEFAULT ''")
        if (antiga < 3) db.execSQL("ALTER TABLE registro ADD COLUMN comentario TEXT NOT NULL DEFAULT ''")
    }

    fun inserir(quando: LocalDateTime, nota: Nota, comentario: String, extras: List<Celula> = emptyList()) {
        writableDatabase.insertOrThrow("registro", null, valores(quando, nota, comentario, extras))
    }

    fun atualizar(r: Registro) {
        writableDatabase.update("registro", valores(r.quando, r.nota, r.comentario, r.extras), "id = ?", arrayOf(r.id.toString()))
    }

    fun editar(id: Long, quando: LocalDateTime, comentario: String) {
        val valores = ContentValues().apply {
            put("quando", quando.toString())
            put("comentario", comentario)
        }
        writableDatabase.update("registro", valores, "id = ?", arrayOf(id.toString()))
    }

    fun excluir(id: Long) {
        writableDatabase.delete("registro", "id = ?", arrayOf(id.toString()))
    }

    /** Executa tudo ou nada. */
    fun emTransacao(acao: () -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            acao()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Do mais antigo para o mais recente. */
    fun listar(): List<Registro> =
        readableDatabase.rawQuery("SELECT id, quando, nota, extras, comentario FROM registro", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Registro(
                            c.getLong(0),
                            LocalDateTime.parse(c.getString(1)),
                            Nota.de(c.getInt(2)),
                            lerExtras(c.getString(3)),
                            c.getString(4),
                        )
                    )
                }
            }
        }.sortedWith(compareBy({ it.quando }, { it.id }))

    private fun valores(
        quando: LocalDateTime,
        nota: Nota,
        comentario: String,
        extras: List<Celula>,
    ) = ContentValues().apply {
        put("quando", quando.toString())
        put("nota", nota.valor)
        put("comentario", comentario)
        // Cada célula leva um prefixo: n para número, t para texto.
        put("extras", extras.joinToString(SEPARADOR) { (if (it.numero) "n" else "t") + it.valor })
    }

    private fun lerExtras(texto: String): List<Celula> =
        if (texto.isEmpty()) emptyList()
        else texto.split(SEPARADOR).map { Celula(it.drop(1), it.startsWith("n")) }

    companion object {
        private const val SEPARADOR = "\u001F"

        @Volatile private var instancia: Banco? = null
        fun de(context: Context): Banco = instancia ?: synchronized(this) {
            instancia ?: Banco(context.applicationContext).also { instancia = it }
        }
    }
}
