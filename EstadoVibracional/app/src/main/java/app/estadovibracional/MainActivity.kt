package app.estadovibracional

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableIntStateOf

class MainActivity : ComponentActivity() {
    private val aba = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        aba.intValue = savedInstanceState?.getInt("aba") ?: 0
        Alarmes.criarCanal(this)
        Alarmes.reagendar(this)
        setContent {
            val escuro = isSystemInDarkTheme()
            val cores = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    if (escuro) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
                escuro -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = cores) {
                App(aba = aba.intValue, mudarAba = { aba.intValue = it })
            }
        }
    }

    /** Tocar na notificação leva sempre à aba de registro. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        aba.intValue = 0
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("aba", aba.intValue)
    }
}
