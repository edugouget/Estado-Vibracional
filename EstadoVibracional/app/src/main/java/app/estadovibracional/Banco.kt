package app.estadovibracional

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDateTime

class Banco private constructor(context: Context) :
    SQLiteOpenHelper(context, "registros.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE registro (id INTEGER PRIMARY KEY AUTOINCREMENT, quando TEXT NOT NULL, nota INTEGER NOT NULL)"
    )

    override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) = Unit

    fun inserir(quando: LocalDateTime, nota: Nota) {
        writableDatabase.insertOrThrow("registro", null, ContentValues().apply {
            put("quando", quando.toString())
            put("nota", nota.valor)
        })
    }

    fun excluir(id: Long) {
        writableDatabase.delete("registro", "id = ?", arrayOf(id.toString()))
    }

    /** Do mais antigo para o mais recente. */
    fun listar(): List<Registro> =
        readableDatabase.rawQuery("SELECT id, quando, nota FROM registro ORDER BY id", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Registro(c.getLong(0), LocalDateTime.parse(c.getString(1)), Nota.de(c.getInt(2))))
                }
            }
        }

    companion object {
        @Volatile private var instancia: Banco? = null
        fun de(context: Context): Banco = instancia ?: synchronized(this) {
            instancia ?: Banco(context.applicationContext).also { instancia = it }
        }
    }
}
