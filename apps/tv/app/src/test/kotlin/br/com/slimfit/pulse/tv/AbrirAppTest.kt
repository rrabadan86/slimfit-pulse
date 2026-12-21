package br.com.slimfit.pulse.tv

import android.os.Looper
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Abre o app de verdade (Activity + Compose + ViewModel) numa TV simulada e deixa rodar
 * alguns segundos. Pega erros de inicialização como o da 0.3.2, que fechava o app ao abrir.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land")
class AbrirAppTest {
    @Test fun `abre sem fechar e continua de pe por alguns segundos`() {
        // No aparelho, erro não tratado numa corrotina fecha o app; aqui ele faz o teste falhar.
        val erros = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> erros += e }
        try {
            abrir()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(anterior)
        }
        if (erros.isNotEmpty()) throw AssertionError("o app teria fechado: ${erros.first()}", erros.first())
    }

    private fun abrir() {
        val controle = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        }
        assertFalse(controle.get().isFinishing)
        controle.pause().stop().destroy()
    }
}
