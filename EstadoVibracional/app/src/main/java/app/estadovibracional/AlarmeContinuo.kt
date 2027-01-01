package app.estadovibracional

import android.app.KeyguardManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.ServiceCompat
import androidx.core.net.toUri

/** Toca e vibra sem parar, até que o usuário desligue. */
class AlarmeService : Service() {
    private var som: MediaPlayer? = null
    private val vibrador by lazy { getSystemService(Vibrator::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val numero = intent?.getIntExtra(Alarmes.EXTRA_NUMERO, 0) ?: 0
        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0
        ServiceCompat.startForeground(
            this, Alarmes.ID_CONTINUO, Alarmes.notificacaoContinua(this, numero), tipo
        )
        // Se o alarme seguinte chegar com este ainda tocando, só o número muda.
        if (tocando == null) {
            // Se o som escolhido sumiu ou não abre, toca o padrão: o alarme nunca fica mudo.
            som = Ajustes(this).somUri?.toUri()?.let { Som.abrir(this, it) }
                ?: Som.padrao(this, RingtoneManager.TYPE_ALARM)
                ?: Som.padrao(this, RingtoneManager.TYPE_NOTIFICATION)
            som?.start()
            @Suppress("DEPRECATION") // A forma nova só existe a partir do Android 13.
            vibrador.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 600), 0), Som.ATRIBUTOS)
        }
        tocando = numero
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        som?.release()
        vibrador.cancel()
        tocando = null
    }

    companion object {
        /** Número do EV que está tocando (0 no teste), ou nulo. */
        var tocando: Int? by mutableStateOf(null)
            private set
    }
}

/** Ocupa a tela quando o alarme toca com o celular bloqueado. */
class AlarmeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val numero = AlarmeService.tocando
            LaunchedEffect(numero) { if (numero == null) finish() }
            Tema {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(Alarmes.titulo(this@AlarmeActivity, numero ?: 0), style = MaterialTheme.typography.headlineMedium)
                        Text("Faça o estado vibracional.")
                        Button({ Alarmes.desligar(this@AlarmeActivity) }, Modifier.fillMaxWidth()) { Text("Desligar") }
                        OutlinedButton(::registrar, Modifier.fillMaxWidth()) { Text("Desligar e registrar") }
                    }
                }
            }
        }
    }

    private fun registrar() {
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
        startActivity(Alarmes.intentRegistrar(this))
        finish()
    }
}
