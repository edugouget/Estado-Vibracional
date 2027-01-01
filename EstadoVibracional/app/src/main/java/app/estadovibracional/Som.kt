package app.estadovibracional

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.provider.OpenableColumns
import androidx.core.net.toUri

/** O som do alarme contínuo: um toque do celular ou um arquivo de áudio do usuário. */
object Som {
    val ATRIBUTOS: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Pronto para tocar sem parar, ou nulo se o som não existe ou não pode ser lido. */
    fun abrir(context: Context, uri: Uri): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(ATRIBUTOS)
            player.setDataSource(context, uri)
            player.isLooping = true
            player.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            player.prepare()
            player
        } catch (_: Exception) {
            player.release()
            null
        }
    }

    fun padrao(context: Context, tipo: Int): MediaPlayer? =
        (RingtoneManager.getActualDefaultRingtoneUri(context, tipo) ?: RingtoneManager.getDefaultUri(tipo))
            ?.let { abrir(context, it) }

    /** Passa a usar [uri], ou o padrão do celular se for nulo. Devolve falso se o som não abre. */
    fun escolher(context: Context, uri: Uri?, arquivo: Boolean): Boolean {
        val ajustes = Ajustes(context)
        val resolver = context.contentResolver
        val nome = uri?.let {
            // Sem isto, o acesso ao arquivo se perde quando o celular reinicia.
            if (arquivo) runCatching { resolver.takePersistableUriPermission(it, LEITURA) }
            abrir(context, it)?.release() ?: return false
            if (arquivo) nomeDoArquivo(context, it) else RingtoneManager.getRingtone(context, it)?.getTitle(context)
        }
        val anterior = ajustes.somUri?.toUri()
        if (anterior != null && anterior != uri) runCatching { resolver.releasePersistableUriPermission(anterior, LEITURA) }
        ajustes.somUri = uri?.toString()
        ajustes.somNome = nome
        return true
    }

    private fun nomeDoArquivo(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    private const val LEITURA = Intent.FLAG_GRANT_READ_URI_PERMISSION
}
