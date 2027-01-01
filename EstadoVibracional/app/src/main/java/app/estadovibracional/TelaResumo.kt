package app.estadovibracional

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private enum class Periodo(val nome: String, val dias: Long?) {
    SEMANA("7 dias", 7), MES("30 dias", 30), TUDO("Tudo", null)
}

private fun evs(n: Int) = if (n == 1) "1 EV" else "$n EVs"

@Composable
fun TelaResumo(registros: List<Registro>) {
    var periodo by rememberSaveable { mutableStateOf(Periodo.MES) }
    val resumo = remember(registros, periodo) {
        val desde = periodo.dias?.let { LocalDate.now().minusDays(it - 1) }
        Resumo(registros.filter { desde == null || it.quando.toLocalDate() >= desde })
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Periodo.entries.forEach {
                FilterChip(selected = periodo == it, onClick = { periodo = it }, label = { Text(it.nome) })
            }
        }
        if (resumo.total == 0) {
            Text("Nenhum EV registrado neste período.")
            return@Column
        }
        Text("${evs(resumo.total)}, nota média ${decimal(resumo.media)}", style = MaterialTheme.typography.headlineSmall)
        Destaques(resumo)
        Grafico("Nota média por horário", resumo.porHora)
        Grafico("Nota média por dia da semana", resumo.porDiaDaSemana)
        Grafico(
            if (resumo.porSemana) "Nota média por semana" else "Nota média por dia",
            resumo.evolucao,
            emLinha = true,
        )
        Distribuicao(resumo)
    }
}

@Composable
private fun Destaques(resumo: Resumo) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                "Horário" to resumo.horarios,
                "Dia da semana" to resumo.diasDaSemana,
                "Data" to resumo.datas,
            ).forEachIndexed { i, (titulo, extremos) ->
                if (i > 0) HorizontalDivider()
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                if (extremos == null) {
                    Text("Ainda não há o que comparar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Destaque("Melhor", extremos.melhor, Modifier.weight(1f))
                    Destaque("Pior", extremos.pior, Modifier.weight(1f))
                }
            }
            Text(
                "Só entram na comparação horários e dias com pelo menos ${Resumo.MINIMO} EVs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Destaque(titulo: String, grupo: Grupo, modifier: Modifier) {
    Column(modifier) {
        Text(titulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(grupo.nome, style = MaterialTheme.typography.titleMedium)
        Text("média ${decimal(grupo.media)} em ${evs(grupo.quantidade)}", style = MaterialTheme.typography.bodySmall)
    }
}

/** Médias de 0 a 4 em barras ou em linha. Tocar numa posição mostra os valores dela. */
@Composable
private fun Grafico(titulo: String, posicoes: List<Posicao>, emLinha: Boolean = false) {
    var tocada by remember(posicoes) { mutableIntStateOf(-1) }
    val medidor = rememberTextMeasurer()
    val cores = MaterialTheme.colorScheme
    val estilo = MaterialTheme.typography.labelSmall.copy(color = cores.onSurfaceVariant)
    val descricao = titulo + ": " + posicoes.mapNotNull { it.grupo }
        .joinToString("; ") { "${it.nome}, média ${decimal(it.media)}, ${evs(it.quantidade)}" }

    Column {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        val posicao = posicoes.getOrNull(tocada)
        Text(
            when {
                posicao == null -> "Toque no gráfico para ver os valores."
                posicao.grupo == null -> "${posicao.rotulo}: sem registros"
                else -> posicao.grupo.run { "$nome: média ${decimal(media)} em ${evs(quantidade)}" }
            },
            style = MaterialTheme.typography.bodySmall,
            color = cores.onSurfaceVariant,
        )
        Canvas(
            Modifier.fillMaxWidth().height(180.dp).padding(top = 8.dp)
                .semantics { contentDescription = descricao }
                .pointerInput(posicoes) {
                    detectTapGestures {
                        val margem = 20.dp.toPx()
                        val i = ((it.x - margem) / (size.width - margem) * posicoes.size).toInt()
                        tocada = i.coerceIn(posicoes.indices)
                    }
                }
        ) {
            val esquerda = 20.dp.toPx()
            val topo = 8.dp.toPx()
            val base = size.height - 20.dp.toPx()
            val passo = (size.width - esquerda) / posicoes.size
            fun x(i: Int) = esquerda + passo * (i + 0.5f)
            fun y(media: Double) = base - (base - topo) * (media / 4).toFloat()

            for (nota in 0..4) {
                val altura = y(nota.toDouble())
                drawLine(cores.outlineVariant, Offset(esquerda, altura), Offset(size.width, altura), 1.dp.toPx())
                val t = medidor.measure("$nota", estilo)
                drawText(t, topLeft = Offset(0f, altura - t.size.height / 2))
            }

            // Mostra só os rótulos que cabem sem encostar um no outro.
            val largura = posicoes.maxOf { medidor.measure(it.rotulo, estilo).size.width } + 6.dp.toPx()
            val salto = kotlin.math.ceil(largura / passo).toInt().coerceAtLeast(1)
            for (i in posicoes.indices step salto) {
                val t = medidor.measure(posicoes[i].rotulo, estilo)
                val inicio = (x(i) - t.size.width / 2).coerceIn(0f, size.width - t.size.width)
                drawText(t, topLeft = Offset(inicio, base + 4.dp.toPx()))
            }

            if (emLinha) {
                val pontos = posicoes.mapIndexedNotNull { i, p -> p.grupo?.let { i to Offset(x(i), y(it.media)) } }
                pontos.zipWithNext().forEach { (a, b) -> drawLine(cores.primary, a.second, b.second, 2.dp.toPx()) }
                pontos.forEach { (i, centro) ->
                    drawCircle(cores.surface, 6.dp.toPx(), centro)
                    drawCircle(cores.primary, (if (i == tocada) 6.dp else 4.dp).toPx(), centro)
                }
            } else {
                val barra = (passo - 2.dp.toPx()).coerceAtMost(24.dp.toPx())
                posicoes.forEachIndexed { i, p ->
                    val grupo = p.grupo ?: return@forEachIndexed
                    // Média zero ainda ganha um traço, para não parecer falta de registros.
                    val alto = y(grupo.media).coerceAtMost(base - 2.dp.toPx())
                    val canto = CornerRadius(4.dp.toPx().coerceAtMost((base - alto) / 2))
                    val forma = Rect(Offset(x(i) - barra / 2, alto), Size(barra, base - alto))
                    drawPath(
                        Path().apply { addRoundRect(RoundRect(forma, topLeft = canto, topRight = canto)) },
                        cores.primary,
                        alpha = if (tocada == -1 || tocada == i) 1f else 0.45f,
                    )
                }
            }
        }
    }
}

@Composable
private fun Distribuicao(resumo: Resumo) {
    val maior = resumo.porNota.max()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Quantidade de EVs por nota", style = MaterialTheme.typography.titleMedium)
        Nota.entries.reversed().forEach { nota ->
            val quantidade = resumo.porNota[nota.valor]
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nota ${nota.valor}", Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall)
                Box(Modifier.weight(1f).height(16.dp)) {
                    if (quantidade > 0) Box(
                        Modifier.fillMaxHeight().fillMaxWidth(quantidade.toFloat() / maior).background(
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                        )
                    )
                }
                Text(
                    "$quantidade (${Math.round(quantidade * 100.0 / resumo.total)}%)",
                    Modifier.width(80.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
