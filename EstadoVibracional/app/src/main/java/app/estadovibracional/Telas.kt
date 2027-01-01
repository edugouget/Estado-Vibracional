package app.estadovibracional

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DIA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DIA_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(aba: Int, mudarAba: (Int) -> Unit) {
    val context = LocalContext.current.applicationContext
    val escopo = rememberCoroutineScope()
    val avisos = remember { SnackbarHostState() }
    val versao = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    var registros by remember { mutableStateOf(emptyList<Registro>()) }
    var faltando by remember { mutableStateOf(emptyList<Registro>()) }
    var semPlanilha by remember { mutableStateOf(Ajustes(context).semPlanilha) }
    var erroPlanilha by remember { mutableStateOf<String?>(null) }

    fun avisar(texto: String, erro: Boolean = false) {
        escopo.launch {
            avisos.currentSnackbarData?.dismiss()
            avisos.showSnackbar(
                texto,
                withDismissAction = erro,
                duration = if (erro) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    fun mostrar(r: Planilha.Resultado, sucesso: String? = null) {
        registros = r.registros
        faltando = r.faltando
        when {
            r.falha == null -> sucesso?.let { avisar(it) }
            sucesso != null && r.aplicado -> avisar("Guardado no app, mas não na planilha. ${r.falha}", erro = true)
            else -> avisar(r.falha, erro = true)
        }
    }

    fun executar(sucesso: String? = null, acao: () -> Planilha.Resultado) {
        escopo.launch { mostrar(withContext(Dispatchers.IO) { acao() }, sucesso) }
    }

    fun escolherPlanilha(acao: () -> Planilha.Resultado) {
        escopo.launch {
            val r = withContext(Dispatchers.IO) { acao() }
            semPlanilha = Ajustes(context).semPlanilha
            // No primeiro uso a pergunta continua aberta e cobre os avisos: o erro aparece dentro dela.
            erroPlanilha = r.falha.takeIf { semPlanilha }
            if (erroPlanilha == null) mostrar(r, "Planilha pronta")
        }
    }

    // Ao abrir o app ou voltar do editor, traz o que foi mudado na planilha.
    LifecycleResumeEffect(Unit) {
        executar { Planilha.sincronizar(context) }
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Estado Vibracional")
                        Text("© 2027 Eduardo Gouget", style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    Text(
                        "Versão $versao",
                        Modifier.padding(end = 16.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(avisos) },
    ) { margem ->
        Column(Modifier.padding(margem).fillMaxSize()) {
            AlarmeService.tocando?.let { numero ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(Alarmes.titulo(context, numero), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Button({ Alarmes.desligar(context) }) { Text("Desligar") }
                }
            }
            PrimaryScrollableTabRow(selectedTabIndex = aba, edgePadding = 0.dp) {
                listOf("Registrar", "Alarmes", "Histórico", "Resumo").forEachIndexed { i, nome ->
                    Tab(selected = aba == i, onClick = { mudarAba(i) }, text = { Text(nome) })
                }
            }
            when (aba) {
                0 -> TelaRegistrar(registros) { nota, horario, comentario ->
                    val quando = horario ?: LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)
                    Alarmes.desligar(context)
                    executar("Nota ${nota.valor} registrada: ${quando.format(DIA_HORA)}") {
                        Planilha.alterar(context, exigirPlanilha = false) { it.inserir(quando, nota, comentario) }
                    }
                }
                1 -> TelaAlarmes()
                2 -> TelaHistorico(
                    registros,
                    excluir = { r ->
                        executar("Registro excluído") {
                            Planilha.alterar(context, exigirPlanilha = true) { it.excluir(r.id) }
                        }
                    },
                    editar = { r, quando, comentario ->
                        executar("Registro alterado") {
                            Planilha.alterar(context, exigirPlanilha = true) { it.editar(r.id, quando, comentario) }
                        }
                    },
                    criar = { uri -> escolherPlanilha { Planilha.guardarEm(context, uri) } },
                    vincular = { uri -> escolherPlanilha { Planilha.vincular(context, uri) } },
                    avisar = { avisar(it) },
                )
                else -> TelaResumo(registros)
            }
        }
    }

    if (semPlanilha) {
        EscolherPlanilha(
            erro = erroPlanilha,
            criar = { uri -> escolherPlanilha { Planilha.guardarEm(context, uri) } },
            vincular = { uri -> escolherPlanilha { Planilha.vincular(context, uri) } },
            noCelular = {
                Ajustes(context).planilhaNoCelular = true
                semPlanilha = false
            },
        )
    }

    if (faltando.isNotEmpty()) {
        val sumidos = faltando
        fun resolver(excluir: Boolean) {
            faltando = emptyList()
            executar(if (excluir) "Registros excluídos" else "Registros devolvidos à planilha") {
                Planilha.resolver(context, sumidos, excluir)
            }
        }
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Registros fora da planilha") },
            text = {
                val lista = sumidos.take(5).joinToString("\n") { "${it.quando.format(DIA_HORA)}, nota ${it.nota.valor}" }
                val resto = if (sumidos.size > 5) "\ne mais ${sumidos.size - 5}" else ""
                Text("Estes registros do app não estão mais na planilha:\n\n$lista$resto\n\nVocê os apagou de propósito?")
            },
            confirmButton = { TextButton({ resolver(false) }) { Text("Não, manter") } },
            dismissButton = { TextButton({ resolver(true) }) { Text("Sim, excluir") } },
        )
    }
}

@Composable
private fun TelaRegistrar(registros: List<Registro>, registrar: (Nota, LocalDateTime?, String) -> Unit) {
    var escolhida by rememberSaveable { mutableStateOf<Nota?>(null) }
    // Nulo significa "agora".
    var horario by rememberSaveable { mutableStateOf<LocalDateTime?>(null) }
    var mudando by remember { mutableStateOf(false) }
    var comentario by rememberSaveable { mutableStateOf("") }
    var comentando by remember { mutableStateOf(false) }
    val hoje = registros.filter { it.quando.toLocalDate() == LocalDate.now() }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (hoje.isEmpty()) "Nenhum EV registrado hoje"
                else "Hoje: ${hoje.size} ${if (hoje.size == 1) "EV" else "EVs"}, média ${decimal(hoje.map { it.nota.valor }.average())}",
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
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Horário: ${horario?.format(DIA_HORA) ?: "agora"}", Modifier.weight(1f))
            if (horario != null) TextButton({ horario = null }) { Text("Usar agora") }
            TextButton({ mudando = true }) { Text("Mudar") }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Comentário: ${comentario.ifEmpty { "nenhum" }}",
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton({ comentando = true }) { Text(if (comentario.isEmpty()) "Adicionar" else "Editar") }
        }
        Button(
            onClick = {
                escolhida?.let { registrar(it, horario, comentario) }
                escolhida = null
                horario = null
                comentario = ""
            },
            enabled = escolhida != null,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) { Text("Registrar") }
    }

    if (mudando) {
        EscolherDataHora(
            titulo = "Horário do EV",
            atual = horario ?: LocalDateTime.now(),
            cancelar = { mudando = false },
        ) { quando, _ -> horario = quando; mudando = false }
    }

    if (comentando) {
        var texto by remember { mutableStateOf(comentario) }
        AlertDialog(
            onDismissRequest = { comentando = false },
            title = { Text("Comentário") },
            text = { CampoComentario(texto) { texto = it } },
            confirmButton = { TextButton({ comentario = texto.trim(); comentando = false }) { Text("OK") } },
            dismissButton = { TextButton({ comentando = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun TelaAlarmes() {
    val context = LocalContext.current
    val ajustes = remember { Ajustes(context) }
    var plano by remember { mutableStateOf(ajustes.plano) }
    var ligados by remember { mutableStateOf(ajustes.alarmesLigados) }
    var podeNotificar by remember { mutableStateOf(Alarmes.podeNotificar(context)) }
    var modo by remember { mutableStateOf(ajustes.modo) }
    var editandoInicio by remember { mutableStateOf<Boolean?>(null) }
    var editandoTotal by remember { mutableStateOf(false) }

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
        if (!valor) Alarmes.desligar(context)
        Alarmes.reagendar(context)
        podeNotificar = Alarmes.podeNotificar(context)
        if (valor && !podeNotificar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun mudarPlano(novo: Plano) {
        plano = novo
        ajustes.plano = novo
        if (!novo.valido) ligar(false) else Alarmes.reagendar(context)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Alarmes do EV", style = MaterialTheme.typography.titleLarge)
                Text("${plano.total} por dia, todos os dias")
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
        OutlinedButton({ editandoTotal = true }, Modifier.fillMaxWidth()) {
            Text("EVs por dia: ${plano.total}")
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Tipo de aviso", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Modo.entries.forEachIndexed { i, opcao ->
                    SegmentedButton(
                        selected = modo == opcao,
                        onClick = { modo = opcao; ajustes.modo = opcao },
                        shape = SegmentedButtonDefaults.itemShape(i, Modo.entries.size),
                    ) { Text(opcao.nome) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(modo.descricao, Modifier.weight(1f))
                TextButton({
                    if (podeNotificar || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Alarmes.avisar(context, 0)
                    else pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Testar") }
            }
            if (modo == Modo.ALARME) EscolherSom(ajustes)
            else TextButton({
                // No modo notificação, quem guarda o som é o próprio Android.
                context.startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, Alarmes.CANAL)
                )
            }) { Text("Escolher som nas configurações") }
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
                "O período precisa ter pelo menos ${plano.duracaoMinima} minutos para caber ${plano.total} alarmes.",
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
            editandoInicio = null
            mudarPlano(if (inicio) plano.copy(inicio = hora) else plano.copy(fim = hora))
        }
    }

    if (editandoTotal) {
        var texto by remember { mutableStateOf(plano.total.toString()) }
        val total = texto.toIntOrNull()?.takeIf { it in Plano.LIMITES }
        AlertDialog(
            onDismissRequest = { editandoTotal = false },
            title = { Text("EVs por dia") },
            text = {
                OutlinedTextField(
                    value = texto,
                    onValueChange = { novo -> texto = novo.filter { it in '0'..'9' }.take(3) },
                    label = { Text("Quantidade") },
                    supportingText = {
                        Text("De ${Plano.LIMITES.first} a ${Plano.LIMITES.last}. O padrão é ${Plano.TOTAL_PADRAO}.")
                    },
                    isError = total == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { editandoTotal = false; total?.let { mudarPlano(plano.copy(total = it)) } },
                    enabled = total != null,
                ) { Text("OK") }
            },
            dismissButton = { TextButton({ editandoTotal = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun EscolherSom(ajustes: Ajustes) {
    val context = LocalContext.current
    val escopo = rememberCoroutineScope()
    var nome by remember { mutableStateOf(ajustes.somNome) }
    var falhou by remember { mutableStateOf(false) }
    var aberto by remember { mutableStateOf(false) }

    fun usar(uri: Uri?, arquivo: Boolean) {
        escopo.launch {
            falhou = !withContext(Dispatchers.IO) { Som.escolher(context.applicationContext, uri, arquivo) }
            nome = ajustes.somNome
        }
    }

    val escolherToque = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri = r.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            usar(uri.takeIf { it != Settings.System.DEFAULT_ALARM_ALERT_URI }, arquivo = false)
        }
    }
    val escolherArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { usar(it, arquivo = true) }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Som: ${nome ?: "padrão do celular"}", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        TextButton({ aberto = true }) { Text("Escolher som") }
    }
    if (falhou) Text("Não consegui tocar esse som. Escolha outro.", color = MaterialTheme.colorScheme.error)

    if (aberto) {
        AlertDialog(
            onDismissRequest = { aberto = false },
            title = { Text("Som do alarme") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        aberto = false
                        escolherToque.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Som do alarme")
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, ajustes.somUri?.toUri()
                                    ?: Settings.System.DEFAULT_ALARM_ALERT_URI)
                        )
                    }, Modifier.fillMaxWidth()) { Text("Toques do celular") }
                    OutlinedButton({
                        aberto = false
                        escolherArquivo.launch(arrayOf("audio/*"))
                    }, Modifier.fillMaxWidth()) { Text("Arquivo de áudio") }
                    OutlinedButton({
                        aberto = false
                        usar(null, arquivo = false)
                    }, Modifier.fillMaxWidth()) { Text("Padrão do celular") }
                }
            },
            confirmButton = { TextButton({ aberto = false }) { Text("Cancelar") } },
        )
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

private const val TAMANHO_COMENTARIO = 500

@Composable
private fun CampoComentario(texto: String, mudar: (String) -> Unit) {
    OutlinedTextField(
        value = texto,
        onValueChange = { mudar(it.take(TAMANHO_COMENTARIO)) },
        label = { Text("Comentário") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 5,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/** Data e hora de um registro, que não pode ficar no futuro. Com [comentario], ele também é editável. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EscolherDataHora(
    titulo: String,
    atual: LocalDateTime,
    comentario: String? = null,
    cancelar: () -> Unit,
    confirmar: (LocalDateTime, String) -> Unit,
) {
    var texto by remember { mutableStateOf(comentario.orEmpty()) }
    var quando by remember { mutableStateOf(atual.truncatedTo(ChronoUnit.MINUTES)) }
    var editando by remember { mutableStateOf<String?>(null) }
    // Um registro vindo da planilha pode estar no futuro: sem mudar a hora, o resto continua editável.
    val futuro = quando != atual.truncatedTo(ChronoUnit.MINUTES) && quando.isAfter(LocalDateTime.now())

    when (editando) {
        "hora" -> EscolherHora(titulo, quando.toLocalTime(), { editando = null }) {
            quando = quando.toLocalDate().atTime(it)
            editando = null
        }
        "data" -> {
            // O DatePicker trabalha com a meia-noite em UTC.
            val estado = rememberDatePickerState(
                quando.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            )
            DatePickerDialog(
                onDismissRequest = { editando = null },
                confirmButton = {
                    TextButton({
                        estado.selectedDateMillis?.let {
                            val dia = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            quando = dia.atTime(quando.toLocalTime())
                        }
                        editando = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton({ editando = null }) { Text("Cancelar") } },
            ) { DatePicker(estado, Modifier.verticalScroll(rememberScrollState())) }
        }
        else -> AlertDialog(
            onDismissRequest = cancelar,
            title = { Text(titulo) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton({ editando = "data" }, Modifier.fillMaxWidth()) {
                        Text("Data: ${quando.format(DIA)}")
                    }
                    OutlinedButton({ editando = "hora" }, Modifier.fillMaxWidth()) {
                        Text("Hora: ${quando.format(HORA)}")
                    }
                    if (futuro) {
                        Text("Escolha um horário que já passou.", color = MaterialTheme.colorScheme.error)
                    }
                    if (comentario != null) CampoComentario(texto) { texto = it }
                }
            },
            confirmButton = { TextButton({ confirmar(quando, texto.trim()) }, enabled = !futuro) { Text("Salvar") } },
            dismissButton = { TextButton(cancelar) { Text("Cancelar") } },
        )
    }
}

/** Onde guardar a planilha. Aparece no primeiro uso, com [noCelular], e no botão Vincular, com [cancelar]. */
@Composable
private fun EscolherPlanilha(
    criar: (Uri) -> Unit,
    vincular: (Uri) -> Unit,
    erro: String? = null,
    noCelular: (() -> Unit)? = null,
    cancelar: (() -> Unit)? = null,
) {
    val criarArquivo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Planilha.MIME)) { uri ->
        uri?.let(criar)
    }
    val abrirArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vincular)
    }
    AlertDialog(
        onDismissRequest = { cancelar?.invoke() },
        title = { Text("Onde guardar a planilha?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Para usar o Google Drive, toque no botão abaixo, abra o menu ☰, escolha Drive e toque em Salvar.")
                Button({ criarArquivo.launch(Planilha.ARQUIVO) }, Modifier.fillMaxWidth()) { Text("Criar no Google Drive") }
                noCelular?.let { OutlinedButton(it, Modifier.fillMaxWidth()) { Text("Guardar neste celular") } }
                OutlinedButton({ abrirArquivo.launch(arrayOf(Planilha.MIME)) }, Modifier.fillMaxWidth()) {
                    Text("Já tenho uma planilha")
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { cancelar?.let { TextButton(it) { Text("Cancelar") } } },
    )
}

@Composable
private fun TelaHistorico(
    registros: List<Registro>,
    excluir: (Registro) -> Unit,
    editar: (Registro, LocalDateTime, String) -> Unit,
    criar: (Uri) -> Unit,
    vincular: (Uri) -> Unit,
    avisar: (String) -> Unit,
) {
    val context = LocalContext.current
    var aExcluir by remember { mutableStateOf<Registro?>(null) }
    var aEditar by remember { mutableStateOf<Registro?>(null) }
    var escolhendo by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ abrirPlanilha(context, avisar) }, Modifier.weight(1f)) { Text("Editar planilha") }
            OutlinedButton({ escolhendo = true }) { Text("Vincular") }
        }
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
                        if (r.comentario.isNotEmpty()) {
                            Text(
                                r.comentario,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton({ aEditar = r }) { Text("Editar") }
                        TextButton({ aExcluir = r }) { Text("Excluir") }
                    }
                }
                HorizontalDivider()
            }
        }
    }

    if (escolhendo) {
        EscolherPlanilha(
            criar = { escolhendo = false; criar(it) },
            vincular = { escolhendo = false; vincular(it) },
            cancelar = { escolhendo = false },
        )
    }

    aEditar?.let { r ->
        EscolherDataHora("Editar registro", r.quando, r.comentario, cancelar = { aEditar = null }) { quando, comentario ->
            // Os segundos só se perdem se o horário mudou de fato.
            val mudou = quando != r.quando.truncatedTo(ChronoUnit.MINUTES)
            editar(r, if (mudou) quando else r.quando, comentario)
            aEditar = null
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
    try {
        val uri = Planilha.localizar(context)
            ?: return avisar("A planilha é criada no primeiro registro.")
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, Planilha.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
    } catch (e: PlanilhaInvalida) {
        avisar(e.message!!)
    } catch (_: ActivityNotFoundException) {
        avisar("Instale um app de planilhas, como Excel ou Google Planilhas.")
    }
}
