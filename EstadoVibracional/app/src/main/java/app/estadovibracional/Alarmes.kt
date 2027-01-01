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
    private const val CANAL = "alarme_ev"
    private const val ID_NOTIFICACAO = 1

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
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    fun podeNotificar(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun notificar(context: Context, numero: Int) {
        criarCanal(context)
        val notificacao = Notification.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Hora do EV ($numero de ${Plano.TOTAL})")
            .setContentText("Faça o estado vibracional e toque aqui para registrar a nota.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(abrirApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID_NOTIFICACAO, notificacao)
    }

    fun limparNotificacao(context: Context) =
        context.getSystemService(NotificationManager::class.java).cancel(ID_NOTIFICACAO)

    private fun intentAlarme(context: Context, numero: Int) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, AlarmeReceiver::class.java).setAction(ACAO_TOCAR).putExtra(EXTRA_NUMERO, numero),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun abrirApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Recebe o alarme e também os avisos de reinício, atualização e mudança de hora ou fuso. */
class AlarmeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Alarmes.ACAO_TOCAR && Ajustes(context).alarmesLigados) {
            Alarmes.notificar(context, intent.getIntExtra(Alarmes.EXTRA_NUMERO, 1))
        }
        Alarmes.reagendar(context)
    }
}
