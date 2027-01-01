package app.estadovibracional

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Mantém Documentos/Estado Vibracional.xlsx igual ao banco de dados do app. */
object Planilha {
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val NOME = "Estado Vibracional"
    private val PASTA = Environment.DIRECTORY_DOCUMENTS + "/"
    private val COLECAO: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Regrava a planilha inteira. Chamar fora da thread principal. */
    @Synchronized
    fun salvar(context: Context) {
        val prefs = Ajustes(context)
        prefs.planilhaPendente = true
        val bytes = ByteArrayOutputStream().also { Xlsx.escrever(Banco.de(context).listar(), it) }.toByteArray()
        val uri = localizar(context) ?: criar(context)
        val saida = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Não foi possível abrir a planilha")
        saida.use { it.write(bytes) }
        prefs.planilhaPendente = false
    }

    /**
     * Sem permissão de armazenamento, a consulta só devolve arquivos criados por esta instalação.
     * Após reinstalar, a planilha antiga é preservada e o Android cria outra, com "(1)" no nome.
     */
    fun localizar(context: Context): Uri? = context.contentResolver.query(
        COLECAO,
        arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
        arrayOf(PASTA, "$NOME%.xlsx"),
        "${MediaStore.MediaColumns._ID} DESC",
    )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(COLECAO, c.getLong(0)) else null }

    private fun criar(context: Context): Uri = context.contentResolver.insert(
        COLECAO,
        ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$NOME.xlsx")
            put(MediaStore.MediaColumns.MIME_TYPE, MIME)
            put(MediaStore.MediaColumns.RELATIVE_PATH, PASTA)
        },
    ) ?: throw IOException("Não foi possível criar a planilha em Documentos")
}
