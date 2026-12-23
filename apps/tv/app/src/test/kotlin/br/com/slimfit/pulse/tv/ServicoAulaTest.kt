package br.com.slimfit.pulse.tv

import android.app.Application
import android.app.Notification
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

/** A aula em segundo plano (D70). Só no Android 14 simulado: do 11 para baixo o tipo de serviço muda e precisa de aparelho. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServicoAulaTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test fun `liga com aviso que volta para o app e mantem o aparelho acordado`() {
        val c = Robolectric.buildService(ServicoAula::class.java, Intent(app, ServicoAula::class.java)).create().startCommand(0, 1)
        val aviso = shadowOf(c.get()).lastForegroundNotification
        assertNotNull(aviso)
        assertTrue(aviso.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals("Aula em andamento", aviso.extras.getString(Notification.EXTRA_TITLE))
        assertNotNull("tocar no aviso abre o app", aviso.contentIntent)
        val trava = ShadowPowerManager.getLatestWakeLock()
        assertTrue(trava.isHeld)
        c.startCommand(0, 2)
        c.destroy()
        assertFalse(trava.isHeld)
    }

    @Test fun `pede para ligar e desligar`() {
        assertTrue(ServicoAula.ligar(app))
        assertEquals(ServicoAula::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        ServicoAula.desligar(app)
        assertNotNull(shadowOf(app).nextStoppedService)
    }
}
