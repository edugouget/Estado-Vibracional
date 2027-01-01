package app.estadovibracional

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId

/** Só o próximo alarme fica agendado; ao tocar, ele agenda o seguinte. */
object Alarmes {
    const val ACAO_TOCAR = "app.estadovibracional.TOCAR"
    const val EXTRA_NUMERO = "numero"
    const val CANAL = "alarme_ev"
    private const val CANAL_CONTINUO = "alarme_continuo"
    private const val ID_NOTIFICACAO = 1
    const val ID_CONTINUO = 2
    private const val ACAO_DESLIGAR = "app.estadovibracional.DESLIGAR"
    /** Abre o app para registrar e desliga o alarme. */
    const val ACAO_REGISTRAR = "app.estadovibracional.REGISTRAR"

    fun reagendar(context: Context) {
        val gerente = context.getSystemService(AlarmManager::class.java)
        val ajustes = Ajustes(context)
        if (!ajustes.alarmesLigados || !ajustes.plano.valido) {
            gerente.cancel(intentAlarme(context, 0))
            return
        }
        val proximo = ajustes.plano.proximo(LocalDateTime.now())
        val instante = proximo.quando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val alarme = intentAlarme(context, proximo.numero)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || gerente.canScheduleExactAlarms()) {
            gerente.setAlarmClock(AlarmManager.AlarmClockInfo(instante, abrirApp(context)), alarme)
        } else {
            // Android 12 com a permissão de alarmes exatos retirada: toca, mas pode atrasar.
            gerente.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instante, alarme)
        }
    }

    fun criarCanal(context: Context) {
        val canal = NotificationChannel(CANAL, "Alarme do EV", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Lembretes para fazer o estado vibracional"
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 400)
        }
        // No alarme contínuo, quem toca e vibra é o AlarmeService.
        val continuo = NotificationChannel(CANAL_CONTINUO, "Alarme contínuo do EV", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Toca até você desligar"
            setSound(null, null)
            enableVibration(false)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(canal, continuo))
    }

    fun podeNotificar(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Avisa a hora do EV no modo escolhido pelo usuário. */
    fun avisar(context: Context, numero: Int) {
        criarCanal(context)
        if (Ajustes(context).modo == Modo.NOTIFICACAO) return notificar(context, numero)
        // Sem notificações, não haveria como desligar o alarme; a aba Alarmes avisa do bloqueio.
        if (!podeNotificar(context)) return
        try {
            context.startForegroundService(
                Intent(context, AlarmeService::class.java).putExtra(EXTRA_NUMERO, numero)
            )
        } catch (_: IllegalStateException) {
            // Só ocorre no Android 12 sem alarmes exatos: a própria notificação repete o som.
            notificar(context, numero, repetir = true)
        }
    }

    /** Silencia o alarme e retira a notificação. */
    fun desligar(context: Context) {
        context.stopService(Intent(context, AlarmeService::class.java))
        context.getSystemService(NotificationManager::class.java).cancel(ID_NOTIFICACAO)
    }

    fun titulo(context: Context, numero: Int) =
        if (numero == 0) "Teste do alarme" else "Hora do EV ($numero de ${Ajustes(context).plano.total})"

    fun notificacaoContinua(context: Context, numero: Int): Notification {
        val desligar = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, AlarmeReceiver::class.java).setAction(ACAO_DESLIGAR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val telaCheia = PendingIntent.getActivity(
            context, 1,
            Intent(context, AlarmeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(context, CANAL_CONTINUO)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(titulo(context, numero))
            .setContentText("Toque aqui para desligar e registrar a nota.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(abrirApp(context))
            .setFullScreenIntent(telaCheia, true)
            .setDeleteIntent(desligar) // No Android 14, dá para arrastar a notificação para fora.
            .addAction(Notification.Action.Builder(null, "Desligar", desligar).build())
            .build()
    }

    /** O receptor trata como "desligar" a ação do botão da notificação. */
    fun pediuDesligar(intent: Intent) = intent.action == ACAO_DESLIGAR

    fun intentRegistrar(context: Context): Intent =
        Intent(context, MainActivity::class.java).setAction(ACAO_REGISTRAR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    private fun notificar(context: Context, numero: Int, repetir: Boolean = false) {
        val notificacao = Notification.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(titulo(context, numero))
            .setContentText("Faça o estado vibracional e toque aqui para registrar a nota.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(abrirApp(context))
            .setAutoCancel(true)
            .build()
        if (repetir) notificacao.flags = notificacao.flags or Notification.FLAG_INSISTENT
        context.getSystemService(NotificationManager::class.java).notify(ID_NOTIFICACAO, notificacao)
    }

    private fun intentAlarme(context: Context, numero: Int) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, AlarmeReceiver::class.java).setAction(ACAO_TOCAR).putExtra(EXTRA_NUMERO, numero),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun abrirApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        intentRegistrar(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Recebe o alarme e também os avisos de reinício, atualização e mudança de hora ou fuso. */
class AlarmeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Alarmes.pediuDesligar(intent)) return Alarmes.desligar(context)
        if (intent.action == Alarmes.ACAO_TOCAR && Ajustes(context).alarmesLigados) {
            Alarmes.avisar(context, intent.getIntExtra(Alarmes.EXTRA_NUMERO, 1))
        }
        Alarmes.reagendar(context)
    }
}
