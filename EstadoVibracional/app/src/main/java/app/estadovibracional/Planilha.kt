package app.estadovibracional

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest

/**
 * Mantém a planilha e o banco do app iguais, nos dois sentidos.
 * O que o usuário editou na planilha é lido antes de o app gravar qualquer coisa nela.
 * Chamar fora da thread principal.
 */
object Planilha {
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val NOME = "Estado Vibracional"
    const val ARQUIVO = "$NOME.xlsx"
    private val PASTA = Environment.DIRECTORY_DOCUMENTS + "/"
    private val COLECAO: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /**
     * [faltando] são registros do app que sumiram da planilha: o usuário decide se foram excluídos.
     * [falha] explica por que a planilha não pôde ser lida ou gravada.
     */
    data class Resultado(
        val registros: List<Registro>,
        val faltando: List<Registro> = emptyList(),
        val falha: String? = null,
        val aplicado: Boolean = true,
    )

    /** Traz para o app o que mudou na planilha. */
    @Synchronized
    fun sincronizar(context: Context): Resultado = resultado(context) {
        importar(context).also { if (it.isEmpty() && Ajustes(context).planilhaPendente) salvar(context) }
    }

    /**
     * Lê a planilha, aplica [acao] no banco e grava. Com [exigirPlanilha], uma planilha com erro
     * impede a ação; sem ele, a ação vale no app e chega à planilha quando ela for corrigida.
     */
    @Synchronized
    fun alterar(context: Context, exigirPlanilha: Boolean, acao: (Banco) -> Unit): Resultado {
        val banco = Banco.de(context)
        val importacao = runCatching { importar(context) }
        val falha = importacao.exceptionOrNull()
        if (falha != null && exigirPlanilha) {
            return Resultado(banco.listar(), falha = explicar(falha), aplicado = false)
        }
        Ajustes(context).planilhaPendente = true
        acao(banco)
        return resultado(context) {
            importacao.getOrThrow().also { if (it.isEmpty()) salvar(context) }
        }
    }

    /** Resposta do usuário sobre os registros que sumiram da planilha. */
    @Synchronized
    fun resolver(context: Context, faltando: List<Registro>, excluir: Boolean): Resultado = resultado(context) {
        val banco = Banco.de(context)
        if (excluir) banco.emTransacao { faltando.forEach { banco.excluir(it.id) } }
        salvar(context)
        emptyList()
    }

    /** Passa a usar a planilha escolhida, juntando os registros dela aos do app. */
    @Synchronized
    fun vincular(context: Context, uri: Uri): Resultado = resultado(context) {
        val conteudo = lerConteudo(ler(context, uri) ?: throw IOException("Arquivo não encontrado"))
        context.contentResolver.takePersistableUriPermission(uri, PERMISSOES)
        aplicar(context, conteudo, usarIds = false)
        Ajustes(context).planilhaVinculada = uri.toString()
        salvar(context)
        emptyList()
    }

    /** Passa a gravar na planilha que o usuário acabou de criar, no Google Drive ou em outra pasta. */
    @Synchronized
    fun guardarEm(context: Context, uri: Uri): Resultado {
        // No seletor também dá para tocar num arquivo que já existe: o conteúdo dele não pode se perder.
        if (tamanho(context, uri) > 0) return vincular(context, uri)
        return resultado(context) {
            val ajustes = Ajustes(context)
            val anterior = ajustes.planilhaVinculada
            context.contentResolver.takePersistableUriPermission(uri, PERMISSOES)
            ajustes.planilhaVinculada = uri.toString()
            try {
                salvar(context)
            } catch (e: Exception) {
                ajustes.planilhaVinculada = anterior
                throw e
            }
            emptyList()
        }
    }

    private fun tamanho(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getLong(0) else 0 }
    }.getOrNull() ?: 0

    /**
     * Sem permissão de armazenamento, a consulta só devolve arquivos criados por esta instalação.
     * Uma planilha de outra instalação, ou substituída por outro app, precisa ser vinculada.
     */
    fun localizar(context: Context): Uri? = vinculada(context) ?: context.contentResolver.query(
        COLECAO,
        arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
        arrayOf(PASTA, "$NOME%.xlsx"),
        "${MediaStore.MediaColumns._ID} DESC",
    )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(COLECAO, c.getLong(0)) else null }

    private fun vinculada(context: Context): Uri? {
        val uri = Ajustes(context).planilhaVinculada?.toUri() ?: return null
        val permitida = context.contentResolver.persistedUriPermissions
            .any { it.uri == uri && it.isReadPermission && it.isWritePermission }
        // Criar outra em Documentos sem avisar faria o usuário olhar para uma planilha parada.
        if (!permitida) throw PlanilhaInvalida("O app perdeu o acesso à planilha. No Histórico, toque em \"Vincular\" e escolha o arquivo.")
        return uri
    }

    /** Devolve os registros que sumiram da planilha. */
    private fun importar(context: Context): List<Registro> {
        val ajustes = Ajustes(context)
        val bytes = localizar(context)?.let { ler(context, it) }
        if (bytes == null) {
            // Apagada ou substituída por outro app: gravar de novo resolve o primeiro caso e acusa o segundo.
            if (ajustes.planilhaCriada) salvar(context)
            return emptyList()
        }
        ajustes.planilhaCriada = true
        val hash = resumo(bytes)
        if (hash == ajustes.planilhaHash) return emptyList()

        val pendente = ajustes.planilhaPendente
        // Uma gravação do próprio app interrompida no meio deixa o arquivo vazio.
        if (bytes.isEmpty() && pendente) return emptyList()

        val mudancas = aplicar(context, lerConteudo(bytes), usarIds = true)
        // Com gravação pendente, o que falta na planilha pode nunca ter chegado a ela: fica no app.
        val faltando = if (pendente) emptyList() else mudancas.faltando
        if (faltando.isEmpty()) {
            if (pendente || mudancas.novas.isNotEmpty()) salvar(context) else ajustes.planilhaHash = hash
        }
        return faltando
    }

    private fun aplicar(context: Context, conteudo: LeitorXlsx.Conteudo, usarIds: Boolean): Conciliacao {
        val banco = Banco.de(context)
        val mudancas = Conciliacao.comparar(banco.listar(), conteudo.linhas, usarIds)
        banco.emTransacao {
            mudancas.alterados.forEach(banco::atualizar)
            mudancas.novas.forEach { banco.inserir(it.quando, it.nota, it.comentario.orEmpty(), it.extras) }
        }
        Ajustes(context).colunasExtras = conteudo.colunasExtras
        return mudancas
    }

    private fun salvar(context: Context) {
        val ajustes = Ajustes(context)
        ajustes.planilhaPendente = true
        val bytes = ByteArrayOutputStream()
            .also { Xlsx.escrever(Banco.de(context).listar(), ajustes.colunasExtras, it) }.toByteArray()
        val uri = localizar(context) ?: criar(context)
        val saida = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("não foi possível abrir o arquivo")
        saida.use { it.write(bytes) }
        ajustes.planilhaCriada = true
        ajustes.planilhaHash = resumo(bytes)
        ajustes.planilhaPendente = false
    }

    private fun criar(context: Context): Uri {
        val resolver = context.contentResolver
        val uri = resolver.insert(
            COLECAO,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$NOME.xlsx")
                put(MediaStore.MediaColumns.MIME_TYPE, MIME)
                put(MediaStore.MediaColumns.RELATIVE_PATH, PASTA)
            },
        ) ?: throw IOException("não foi possível criar o arquivo em Documentos")
        val nome = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        // "(1)" no nome: a planilha ainda existe, mas outro app a salvou e o Android a escondeu deste.
        if (nome != "$NOME.xlsx" && Ajustes(context).planilhaCriada) {
            resolver.delete(uri, null, null)
            throw PlanilhaInvalida("Outro app substituiu a planilha. No Histórico, toque em \"Vincular\" e escolha o arquivo.")
        }
        return uri
    }

    private fun ler(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (_: FileNotFoundException) {
        null
    }

    private fun lerConteudo(bytes: ByteArray): LeitorXlsx.Conteudo = try {
        LeitorXlsx.ler(bytes)
    } catch (e: PlanilhaInvalida) {
        throw e
    } catch (e: Exception) {
        throw PlanilhaInvalida("Não consegui ler a planilha. Salve-a no formato .xlsx, sem senha.")
    }

    private fun resultado(context: Context, acao: () -> List<Registro>): Resultado {
        val r = runCatching(acao)
        return Resultado(Banco.de(context).listar(), r.getOrDefault(emptyList()), r.exceptionOrNull()?.let(::explicar))
    }

    private fun explicar(e: Throwable) =
        if (e is PlanilhaInvalida) e.message!! else "Não foi possível usar a planilha: ${e.message}"

    /** O prefixo muda com o formato da planilha, para que o app a releia depois de atualizado. */
    private fun resumo(bytes: ByteArray) =
        "2:" + MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private const val PERMISSOES =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
}
