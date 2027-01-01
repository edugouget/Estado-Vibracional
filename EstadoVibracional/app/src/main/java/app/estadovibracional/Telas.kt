package app.estadovibracional

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DIA_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(aba: Int, mudarAba: (Int) -> Unit) {
    val context = LocalContext.current.applicationContext
    val escopo = rememberCoroutineScope()
    val avisos = remember { SnackbarHostState() }
    var registros by remember { mutableStateOf(emptyList<Registro>()) }

    fun avisar(texto: String) {
        escopo.launch {
            avisos.currentSnackbarData?.dismiss()
            avisos.showSnackbar(texto)
        }
    }

    /** Altera o banco, regrava a planilha e atualiza a tela. */
    fun alterar(sucesso: String, acao: (Banco) -> Unit) {
        escopo.launch {
            val banco = Banco.de(context)
            registros = withContext(Dispatchers.IO) { acao(banco); banco.listar() }
            val falha = withContext(Dispatchers.IO) { runCatching { Planilha.salvar(context) }.exceptionOrNull() }
            avisar(if (falha == null) sucesso else "Guardado no app, mas a planilha falhou: ${falha.message}")
        }
    }

    LaunchedEffect(Unit) {
        registros = withContext(Dispatchers.IO) {
            if (Ajustes(context).planilhaPendente) runCatching { Planilha.salvar(context) }
            Banco.de(context).listar()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Estado Vibracional") }) },
        snackbarHost = { SnackbarHost(avisos) },
    ) { margem ->
        Column(Modifier.padding(margem).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = aba) {
                listOf("Registrar", "Alarmes", "Histórico").forEachIndexed { i, nome ->
                    Tab(selected = aba == i, onClick = { mudarAba(i) }, text = { Text(nome) })
                }
            }
            when (aba) {
                0 -> TelaRegistrar(registros) { nota ->
                    val agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)
                    Alarmes.limparNotificacao(context)
                    alterar("Nota ${nota.valor} registrada às ${agora.format(HORA)}") { it.inserir(agora, nota) }
                }
                1 -> TelaAlarmes()
                else -> TelaHistorico(
                    registros,
                    excluir = { r -> alterar("Registro excluído") { it.excluir(r.id) } },
                    avisar = ::avisar,
                )
            }
        }
    }
}

@Composable
private fun TelaRegistrar(registros: List<Registro>, registrar: (Nota) -> Unit) {
    var escolhida by rememberSaveable { mutableStateOf<Nota?>(null) }
    val hoje = registros.filter { it.quando.toLocalDate() == LocalDate.now() }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (hoje.isEmpty()) "Nenhum EV registrado hoje"
                else "Hoje: ${hoje.size} ${if (hoje.size == 1) "EV" else "EVs"}, média %.1f".format(hoje.map { it.nota.valor }.average()),
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Como foi o seu EV?", style = MaterialTheme.typography.headlineSmall)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Nota.entries.forEach { nota ->
                    val marcada = nota == escolhida
                    Card(
                        Modifier.fillMaxWidth().selectable(marcada, role = Role.RadioButton) { escolhida = nota },
                        colors = CardDefaults.cardColors(
                            containerColor = if (marcada) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${nota.valor}", style = MaterialTheme.typography.headlineMedium)
                            Text(nota.descricao, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        Button(
            onClick = { escolhida?.let(registrar); escolhida = null },
            enabled = escolhida != null,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text("Registrar agora") }
    }
}

@Composable
private fun TelaAlarmes() {
    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    var plano by remember { mutableStateOf(ajustes.plano) }
    var ligados by remember { mutableStateOf(ajustes.alarmesLigados) }
    var podeNotificar by remember { mutableStateOf(Alarmes.podeNotificar(context)) }
    var editandoInicio by remember { mutableStateOf<Boolean?>(null) }

    // Atualiza o aviso ao voltar das configurações do Android.
    LifecycleResumeEffect(Unit) {
        podeNotificar = Alarmes.podeNotificar(context)
        onPauseOrDispose { }
    }

    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        podeNotificar = Alarmes.podeNotificar(context)
    }

    fun ligar(valor: Boolean) {
        ligados = valor
        ajustes.alarmesLigados = valor
        Alarmes.reagendar(context)
        podeNotificar = Alarmes.podeNotificar(context)
        if (valor && !podeNotificar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Alarmes do EV", style = MaterialTheme.typography.titleLarge)
                Text("${Plano.TOTAL} por dia, todos os dias")
            }
            Switch(checked = ligados, onCheckedChange = ::ligar, enabled = plano.valido || ligados)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ editandoInicio = true }, Modifier.weight(1f)) {
                Text("Início: ${plano.inicio.format(HORA)}")
            }
            OutlinedButton({ editandoInicio = false }, Modifier.weight(1f)) {
                Text("Fim: ${plano.fim.format(HORA)}")
            }
        }
        if (ligados && !podeNotificar) {
            Text(
                "As notificações estão bloqueadas, então os alarmes não vão aparecer.",
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton({
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }) { Text("Permitir notificações") }
        }
        if (plano.valido) {
            Text("Horários", style = MaterialTheme.typography.titleMedium)
            plano.horarios.chunked(4).forEach { linha ->
                Row(Modifier.fillMaxWidth()) {
                    linha.forEach { Text(it.format(HORA), Modifier.weight(1f)) }
                }
            }
        } else {
            Text(
                "O período precisa ter pelo menos ${Plano.DURACAO_MINIMA} minutos para caber ${Plano.TOTAL} alarmes.",
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    editandoInicio?.let { inicio ->
        EscolherHora(
            titulo = if (inicio) "Hora de início" else "Hora final",
            atual = if (inicio) plano.inicio else plano.fim,
            cancelar = { editandoInicio = null },
        ) { hora ->
            plano = if (inicio) plano.copy(inicio = hora) else plano.copy(fim = hora)
            ajustes.plano = plano
            editandoInicio = null
            if (!plano.valido) ligar(false) else Alarmes.reagendar(context)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EscolherHora(titulo: String, atual: LocalTime, cancelar: () -> Unit, confirmar: (LocalTime) -> Unit) {
    val estado = rememberTimePickerState(atual.hour, atual.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text(titulo) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(estado) } },
        confirmButton = { TextButton({ confirmar(LocalTime.of(estado.hour, estado.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(cancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun TelaHistorico(registros: List<Registro>, excluir: (Registro) -> Unit, avisar: (String) -> Unit) {
    val context = LocalContext.current
    var aExcluir by remember { mutableStateOf<Registro?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedButton(
            onClick = { abrirPlanilha(context, avisar) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        ) { Text("Abrir planilha") }
        if (registros.isEmpty()) Text("Seus registros vão aparecer aqui.")
        LazyColumn(Modifier.weight(1f)) {
            items(registros.asReversed(), key = { it.id }) { r ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${r.nota.valor}", style = MaterialTheme.typography.headlineMedium)
                    Column(Modifier.weight(1f)) {
                        Text(r.quando.format(DIA_HORA), style = MaterialTheme.typography.titleSmall)
                        Text(r.nota.descricao, style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton({ aExcluir = r }) { Text("Excluir") }
                }
                HorizontalDivider()
            }
        }
    }

    aExcluir?.let { r ->
        AlertDialog(
            onDismissRequest = { aExcluir = null },
            title = { Text("Excluir registro?") },
            text = { Text("Nota ${r.nota.valor} de ${r.quando.format(DIA_HORA)}. Ele também sai da planilha.") },
            confirmButton = { TextButton({ excluir(r); aExcluir = null }) { Text("Excluir") } },
            dismissButton = { TextButton({ aExcluir = null }) { Text("Cancelar") } },
        )
    }
}

private fun abrirPlanilha(context: Context, avisar: (String) -> Unit) {
    val uri = Planilha.localizar(context)
        ?: return avisar("A planilha é criada no primeiro registro.")
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, Planilha.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    } catch (_: ActivityNotFoundException) {
        avisar("Instale um app de planilhas. O arquivo está na pasta Documentos.")
    }
}
