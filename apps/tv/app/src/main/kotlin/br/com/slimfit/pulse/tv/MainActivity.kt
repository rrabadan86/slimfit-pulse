package br.com.slimfit.pulse.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo

class MainActivity : ComponentActivity() {
    private val vm: AulaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A TV não pode apagar durante a aula.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            val estado by vm.estado.collectAsStateWithLifecycle()
            TelaAulaAoVivo(
                estado = estado,
                titulo = "${estado.tipo.nome} · simulador",
                aoIniciar = vm::iniciar,
                aoFinalizar = vm::finalizar,
                aoNovaTurma = vm::novaTurma,
            )
        }
    }
}
