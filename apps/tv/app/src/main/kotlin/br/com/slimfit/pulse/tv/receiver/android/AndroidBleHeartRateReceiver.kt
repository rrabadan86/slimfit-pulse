package br.com.slimfit.pulse.tv.receiver.android

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import br.com.slimfit.pulse.receiver.AnuncioBatimento
import br.com.slimfit.pulse.receiver.BleHeartRateReceiver
import br.com.slimfit.pulse.receiver.ConexoesBle
import br.com.slimfit.pulse.receiver.DescobertaBle
import br.com.slimfit.pulse.receiver.DiagnosticoBle
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.FilaConexoes
import br.com.slimfit.pulse.receiver.HeartRateReceiver
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import br.com.slimfit.pulse.receiver.MedidaAnuncio
import br.com.slimfit.pulse.receiver.Protocolos
import br.com.slimfit.pulse.receiver.RodizioBusca
import br.com.slimfit.pulse.receiver.ResultadoAnuncio
import br.com.slimfit.pulse.receiver.SinalFraco
import br.com.slimfit.pulse.receiver.TesteAnuncio
import br.com.slimfit.pulse.receiver.TipoReceptor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Receptor Bluetooth LE real, perfil padrão Heart Rate (0x180D). Funciona com a
 * Coospo HW9/H9 e qualquer pulseira que siga o padrão (Polar, Garmin HRM-Dual etc.).
 *
 * Como funciona:
 * 1. Busca anúncios BLE sem filtro de hardware e aceita quem anuncia 0x180D ou tem nome
 *    conhecido ([DescobertaBle.pareceMonitorCardiaco]).
 *    Se o próprio anúncio traz o batimento ([AnuncioBatimento], caso da HW807), lê dali e nem conecta: não há limite de pulseiras.
 * 2. As outras: conecta (GATT) em até [maxConexoes] pulseiras, uma por vez ([FilaConexoes]), liga as notificações de 0x2A37 e lê a
 *    bateria (0x180F/0x2A19). Sem o serviço 0x180D ela tenta de novo; só a desconhecida é deixada de lado.
 * 3. Cada notificação vira uma [LeituraPulseira]; o RSSI é lido a cada 5 s.
 * 4. Caiu a conexão: fecha e reconecta quando a pulseira voltar a anunciar. As que têm número ficam com um pedido
 *    aberto no Android, que conecta sozinho no primeiro anúncio que chegar (D71).
 *
 * Bluetooth desligado, sem permissão ou (Android ≤ 11) Localização desligada deixam o
 * receptor [EstadoReceptor.Indisponivel]; ele confere de novo a cada 2 s e começa sozinho
 * quando a situação se resolve.
 *
 * O Flow de [leituras] é frio e cada coleta abre a sua própria busca: compartilhe uma
 * única coleta (ex.: `shareIn`) entre as telas.
 *
 * Observação: a maioria das pulseiras aceita só 1–2 conexões BLE ao mesmo tempo. Se o
 * app do fabricante (ou Strava, relógio etc.) estiver conectado, ela pode nem anunciar.
 */
@SuppressLint("MissingPermission") // toda chamada passa antes por temPermissoes()
class AndroidBleHeartRateReceiver(
    context: Context,
    private val maxConexoes: Int = 12,
    /** Hora das leituras e do último sinal. */
    private val relogio: () -> Long = System::currentTimeMillis,
    /** Prazos da busca e das conexões: não muda quando a TV acerta o relógio. */
    private val tempo: () -> Long = SystemClock::elapsedRealtime,
) : HeartRateReceiver {
    private val ctx = context.applicationContext

    /** Nível de cada endereço em [ConexoesBle]; quem está na aula tira lugar dos outros quando enche. */
    @Volatile var prioridade: (String) -> Int = { ConexoesBle.DESCONHECIDO }

    /** Endereços das pulseiras cadastradas, que a busca dirigida também pede pelo ID (D68). */
    @Volatile var cadastradas: () -> List<String> = { emptyList() }

    private val _diagnostico = MutableStateFlow<DiagnosticoBle?>(null)

    /** O que o rádio ouve agora; null com a busca parada. */
    val diagnostico: StateFlow<DiagnosticoBle?> = _diagnostico.asStateFlow()

    @Volatile private var pedidoTeste: String? = null

    private val _teste = MutableStateFlow<ResultadoAnuncio?>(null)

    /** Teste de leitura sem conectar em andamento (D93). */
    val teste: StateFlow<ResultadoAnuncio?> = _teste.asStateFlow()

    /** Solta esta pulseira e mostra o que ela transmite sozinha; null volta ao normal. Termina só depois de [TesteAnuncio.PRAZO_MS]. */
    fun testarSemConectar(endereco: String?) { pedidoTeste = endereco?.uppercase() }

    override val tipo = TipoReceptor.BLE
    override val nome = "Bluetooth (0x180D)"

    private val _estado = MutableStateFlow<EstadoReceptor>(EstadoReceptor.Parado)
    override val estado: StateFlow<EstadoReceptor> = _estado.asStateFlow()

    private val _dispositivos = MutableStateFlow<List<DispositivoDetectado>>(emptyList())

    /** Pulseiras vistas recentemente (para a tela de teste de sinal), mais fortes primeiro. */
    val dispositivos: StateFlow<List<DispositivoDetectado>> = _dispositivos.asStateFlow()

    private class Info(
        val endereco: String,
        @Volatile var nome: String?,
        @Volatile var rssi: Int?,
        @Volatile var ultimoSinalMs: Long,
    ) {
        @Volatile var bpm: Int? = null
        @Volatile var bateria: Int? = null
        @Volatile var serie: String? = null
        @Volatile var firmware: String? = null
        @Volatile var conectado = false
        @Volatile var semContato = false
        /** Último anúncio com batimento, no [tempo]. */
        @Volatile var lidaMs = -LIDA_MS
        @Volatile var enviadaMs = 0L
        /** Desde quando é ouvida, no [tempo]. */
        @Volatile var desdeMs: Long? = null
        @Volatile var anunciaHr = false
        /** Vezes seguidas que respondeu sem o 0x180D. */
        @Volatile var semPerfil = 0
        /** Até quando fica de lado, no [tempo]: não é monitor cardíaco. */
        @Volatile var ignorarAte = 0L
        /** Conectou ou mandou alguma medição, no [tempo]. */
        @Volatile var vivoMs = 0L
    }

    fun temPermissoes(): Boolean = permissoesNecessarias().all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

    /** O que impede a busca de começar agora. */
    enum class Impedimento(val mensagem: String) {
        SEM_BLE("Este aparelho não tem Bluetooth LE."),
        SEM_PERMISSAO("Falta a permissão de Bluetooth (Dispositivos próximos)."),
        DESLIGADO("O Bluetooth está desligado."),
        LOCALIZACAO("Ligue a Localização do aparelho (o Android 11 ou anterior exige isso para buscar Bluetooth)."),
        LIGANDO("O Bluetooth ainda está ligando…"),
    }

    /** Impedimento atual, ou null se a busca pode começar. */
    fun impedimento(): Impedimento? {
        val adaptador = adaptador() ?: return Impedimento.SEM_BLE
        if (!temPermissoes()) return Impedimento.SEM_PERMISSAO
        if (!adaptador.isEnabled) return Impedimento.DESLIGADO
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (lm != null && !LocationManagerCompat.isLocationEnabled(lm)) return Impedimento.LOCALIZACAO
        }
        if (adaptador.bluetoothLeScanner == null) return Impedimento.LIGANDO
        return null
    }

    private fun adaptador(): BluetoothAdapter? {
        if (!ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) return null
        return (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    override fun leituras(): Flow<LeituraPulseira> = callbackFlow {
        val infos = ConcurrentHashMap<String, Info>()
        val gatts = ConcurrentHashMap<String, BluetoothGatt>()
        /** Pedidos abertos (autoConnect), ainda sem conexão: não contam nos lugares. */
        val esperas = ConcurrentHashMap<String, BluetoothGatt>()
        /** Já ouvidas desde que a busca começou; o objeto do anúncio sabe o tipo do endereço. */
        val ouvidas = ConcurrentHashMap<String, BluetoothDevice>()
        /** Ouvidas agora e sem conexão: até quando valem, no [tempo]. */
        val querem = ConcurrentHashMap<String, Long>()
        val fila = FilaConexoes()
        var teste: TesteAnuncio? = null
        val sinalFraco = SinalFraco()
        val filasLeitura = ConcurrentHashMap<String, ArrayDeque<Pair<UUID, UUID>>>()
        var escaneando = false
        var inicioBuscaMs = 0L
        var proximaBuscaMs = 0L
        val rodizio = RodizioBusca()
        val vizinhos = ConcurrentHashMap<String, Long>()
        var ultimoAnuncioMs = tempo()
        var falhas = 0
        var ultimaFalha: Int? = null

        // A que ganhou número volta na hora, mesmo que antes tenha ficado de lado.
        fun ignorada(i: Info) = tempo() < i.ignorarAte && prioridade(i.endereco) == ConexoesBle.DESCONHECIDO

        fun semConexao(i: Info) = !i.conectado && tempo() - i.lidaMs < LIDA_MS
        fun viva(i: Info) = i.conectado || semConexao(i)

        fun publicar() {
            val agora = relogio()
            // A hora voltou: "daqui a 40 min" não pode contar como sinal de agora.
            infos.values.forEach { if (it.ultimoSinalMs > agora) it.ultimoSinalMs = agora }
            infos.values.forEach { if (!viva(it)) { it.bpm = null; it.semContato = false } }
            infos.values.removeAll { !it.conectado && agora - it.ultimoSinalMs > ESQUECER_APOS_MS }
            _dispositivos.value = infos.values
                .filterNot(::ignorada)
                .map {
                    DispositivoDetectado(
                        sensor = IdSensor.Ble(it.endereco),
                        nome = it.nome,
                        rssiDbm = it.rssi,
                        bpm = it.bpm,
                        bateriaPct = it.bateria,
                        conectado = viva(it),
                        semContato = it.semContato,
                        ultimoSinalMs = it.ultimoSinalMs,
                        falhas = fila.falhas(it.endereco),
                        codigoFalha = fila.codigo(it.endereco),
                        semConexao = semConexao(it),
                    )
                }
                .sortedWith(compareByDescending<DispositivoDetectado> { it.conectado }.thenByDescending { it.rssiDbm ?: -200 })
            if (escaneando) {
                _estado.value = EstadoReceptor.Ativo(infos.values.count { viva(it) && it.bpm != null })
            }
        }

        fun fechar(endereco: String) {
            filasLeitura.remove(endereco)
            gatts.remove(endereco)?.let { g ->
                runCatching { g.disconnect() }
                runCatching { g.close() }
            }
            infos[endereco]?.apply { conectado = false; bpm = null }
        }

        fun falhou(endereco: String, codigo: Int) {
            if (fila.falhou(endereco, codigo, tempo())) { falhas++; ultimaFalha = codigo }
            fechar(endereco)
        }

        fun desistir(endereco: String) {
            esperas.remove(endereco)?.let { g ->
                runCatching { g.disconnect() }
                runCatching { g.close() }
            }
        }

        val callbackGatt = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                val endereco = gatt.device.address
                if (esperas[endereco] === gatt) {
                    val cabe = newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS &&
                        !gatts.containsKey(endereco) && ConexoesBle.decidir(gatts.keys, endereco, maxConexoes, prioridade) == ConexoesBle.Decisao.Conectar
                    if (!cabe) { desistir(endereco); return }
                    val agora = relogio()
                    infos.getOrPut(endereco) { Info(endereco, runCatching { gatt.device.name }.getOrNull(), null, agora) }.ultimoSinalMs = agora
                    gatts[endereco] = gatt
                    esperas.remove(endereco)
                } else if (gatts[endereco] !== gatt) {
                    // Resposta atrasada de uma conexão que já foi trocada por outra.
                    if (gatts.containsKey(endereco)) { runCatching { gatt.close() }; return }
                }
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    infos[endereco]?.let { it.conectado = true; it.vivoMs = tempo() }
                    if (!gatt.discoverServices()) falhou(endereco, FilaConexoes.SEM_RESPOSTA)
                } else {
                    // Desconectou ou falhou (o famoso status 133): fecha e espera novo anúncio.
                    falhou(endereco, status)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val endereco = gatt.device.address
                val hr = gatt.getService(UUID_HR_SERVICE)?.getCharacteristic(UUID_HR_MEASUREMENT)
                if (status != BluetoothGatt.GATT_SUCCESS || hr == null) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        // O Android guarda a lista de serviços, inclusive a que chegou pela metade: sem limpar, a próxima vem igual.
                        limparServicos(gatt)
                        infos[endereco]?.let {
                            it.semPerfil++
                            if (DescobertaBle.podeDescartar(prioridade(endereco) > ConexoesBle.DESCONHECIDO, it.anunciaHr, it.semPerfil)) {
                                it.semPerfil = 0
                                it.ignorarAte = tempo() + IGNORAR_MS
                            }
                        }
                    }
                    falhou(endereco, if (status == BluetoothGatt.GATT_SUCCESS) FilaConexoes.INCOMPLETA else status)
                    return
                }
                infos[endereco]?.semPerfil = 0
                gatt.setCharacteristicNotification(hr, true)
                val cccd = hr.getDescriptor(UUID_CCCD)
                if (cccd == null) {
                    comecarLeituras(gatt)
                    return
                }
                val valor = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, valor)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = valor
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                // Notificações ligadas; agora bateria, nº de série e firmware (uma operação GATT por vez).
                comecarLeituras(gatt)
            }

            private fun comecarLeituras(gatt: BluetoothGatt) {
                fila.conectou(gatt.device.address)
                filasLeitura[gatt.device.address] = ArrayDeque(
                    listOf(UUID_BATTERY_SERVICE to UUID_BATTERY_LEVEL, UUID_INFO_SERVICE to UUID_SERIE, UUID_INFO_SERVICE to UUID_FIRMWARE),
                )
                lerProxima(gatt)
            }

            /** Lê a próxima característica da fila; pula as que a pulseira não tem. */
            private fun lerProxima(gatt: BluetoothGatt) {
                val fila = filasLeitura[gatt.device.address] ?: return
                while (true) {
                    val (servico, caracteristica) = fila.removeFirstOrNull() ?: run {
                        filasLeitura.remove(gatt.device.address)
                        // Um batimento por segundo não precisa do ritmo normal: sobra tempo de rádio para as outras pulseiras.
                        runCatching { gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER) }
                        return
                    }
                    val c = gatt.getService(servico)?.getCharacteristic(caracteristica) ?: continue
                    if (runCatching { gatt.readCharacteristic(c) }.getOrDefault(false)) return
                }
            }

            override fun onCharacteristicRead(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
                tratarLeitura(gatt, c, value, status)
            }

            @Deprecated("API < 33")
            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) tratarLeitura(gatt, c, c.value ?: return, status)
            }

            private fun tratarLeitura(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
                val info = infos[gatt.device.address]
                if (status == BluetoothGatt.GATT_SUCCESS && info != null && value.isNotEmpty()) {
                    when (c.uuid) {
                        UUID_BATTERY_LEVEL -> info.bateria = (value[0].toInt() and 0xFF).takeIf { it in 0..100 }
                        UUID_SERIE -> info.serie = textoBle(value)
                        UUID_FIRMWARE -> info.firmware = textoBle(value)
                    }
                }
                lerProxima(gatt)
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                tratarNotificacao(gatt, c, value)
            }

            @Deprecated("API < 33")
            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, c: BluetoothGattCharacteristic) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) tratarNotificacao(gatt, c, c.value ?: return)
            }

            private fun tratarNotificacao(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                if (c.uuid != UUID_HR_MEASUREMENT) return
                infos[gatt.device.address]?.vivoMs = tempo()
                val medicao = runCatching { Protocolos.decodificarHeartRateMeasurement(value) }.getOrNull() ?: return
                val endereco = gatt.device.address
                val info = infos[endereco] ?: return
                val agora = relogio()
                info.bpm = medicao.bpm
                info.semContato = medicao.contatoComPele == false
                info.ultimoSinalMs = agora
                info.conectado = true
                trySend(
                    LeituraPulseira(
                        sensor = IdSensor.Ble(endereco),
                        bpm = medicao.bpm,
                        timestampMs = agora,
                        bateriaPct = info.bateria,
                        rssiDbm = info.rssi,
                        receptor = nome,
                        serie = info.serie,
                        firmware = info.firmware,
                    ),
                )
            }

            override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) infos[gatt.device.address]?.rssi = rssi
            }
        }

        fun querConectar(device: BluetoothDevice) {
            ouvidas[device.address] = device
            querem[device.address] = tempo() + OUVIDA_MS
        }

        /** Começa, mantém ou encerra o teste sem conexão: durante ele, a pulseira fica solta. */
        fun cuidarDoTeste() {
            val agora = tempo()
            if (teste?.let { agora - it.inicioMs > TesteAnuncio.PRAZO_MS } == true) pedidoTeste = null
            val pedido = pedidoTeste
            if (pedido != teste?.endereco) {
                teste = pedido?.let { TesteAnuncio(it, agora, infos[it]?.bpm?.takeIf { b -> b > 0 }) }
                pedido?.let { e -> if (gatts.containsKey(e)) { fila.falhou(e, FilaConexoes.SEM_RESPOSTA, agora); fechar(e) }; desistir(e); querem.remove(e) }
            }
            _teste.value = teste?.resultado()
        }

        /** Conecta a próxima da fila, se ninguém estiver conectando. */
        fun conectarProxima() {
            val agora = tempo()
            fila.vencida(agora)?.let { falhou(it, FilaConexoes.SEM_RESPOSTA) }
            querem.entries.removeAll { it.value < agora }
            val lugar = { e: String -> ConexoesBle.decidirComFalhas(gatts.keys, e, maxConexoes, fila.falhas(e), prioridade) }
            val candidatas = querem.keys.filter { e ->
                !gatts.containsKey(e) && infos[e]?.let { !ignorada(it) } == true && lugar(e) != ConexoesBle.Decisao.Esperar
            }
            val endereco = fila.proxima(candidatas, agora, prioridade) ?: return
            val device = ouvidas[endereco] ?: return
            (lugar(endereco) as? ConexoesBle.Decisao.Trocar)?.let { fechar(it.sai) }
            desistir(endereco)
            fila.comecou(endereco, agora)
            val gatt = runCatching { device.connectGatt(ctx, false, callbackGatt, BluetoothDevice.TRANSPORT_LE) }.getOrNull()
            // A resposta pode chegar antes desta linha; se já foi de falha, não volta para a lista.
            if (gatt == null) falhou(endereco, FilaConexoes.SEM_RESPOSTA)
            else if (fila.atual == endereco) gatts[endereco] = gatt
            else runCatching { gatt.close() }
        }

        val callbackBusca = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) = tratar(result)
            override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(::tratar)
            override fun onScanFailed(errorCode: Int) {
                escaneando = false
                // O Android recusa quem começa mais de 5 buscas em 30 s.
                proximaBuscaMs = tempo() + 10_000
                _estado.value = EstadoReceptor.Erro("Falha ao buscar pulseiras (código $errorCode). Tentando de novo…")
            }

            private fun tratar(r: ScanResult) {
                val anuncio = r.scanRecord
                ultimoAnuncioMs = tempo()
                vizinhos[r.device.address] = ultimoAnuncioMs
                rodizio.ouviu()
                val nomeAnunciado = anuncio?.deviceName ?: runCatching { r.device.name }.getOrNull()
                val anunciaHr = anuncio?.serviceUuids?.contains(PARCEL_HR) == true
                val endereco = r.device.address
                val info = infos[endereco]
                // Com sinal fraco o anúncio pode chegar sem o nome e sem o perfil: a pulseira com número vale pelo endereço.
                val conhecida = prioridade(endereco) > ConexoesBle.DESCONHECIDO
                if (info == null && !conhecida && !DescobertaBle.pareceMonitorCardiaco(nomeAnunciado, anunciaHr)) return
                val agora = relogio()
                val i = info ?: Info(endereco, nomeAnunciado, r.rssi, agora).also { infos[endereco] = it }
                if (nomeAnunciado != null) i.nome = nomeAnunciado
                i.rssi = r.rssi
                i.ultimoSinalMs = agora
                if (anunciaHr) i.anunciaHr = true
                if (endereco == pedidoTeste) {
                    anuncio?.bytes?.let { b -> teste?.takeIf { it.endereco == endereco }?.receber(b, infos.values.firstOrNull { it !== i && viva(it) && (it.bpm ?: 0) > 0 }?.bpm) }
                    return
                }
                val medida = AnuncioBatimento.ler(i.nome, anuncio?.bytes)
                if (medida != null) {
                    if (i.conectado) return
                    // Estava tentando conectar: não precisa mais, e a vez fica para outra.
                    if (gatts.containsKey(endereco)) { fila.conectou(endereco); fechar(endereco) }
                    querem.remove(endereco)
                    ouvidas.remove(endereco)
                    lerDoAnuncio(i, medida, agora)
                    return
                }
                // O primeiro anúncio pode chegar sem o nome ou sem o batimento: espera os próximos antes de gastar uma conexão.
                val desde = i.desdeMs ?: tempo().also { i.desdeMs = it }
                if (tempo() - desde < CONHECER_MS || tempo() - i.lidaMs < LIDA_MS) return
                querConectar(r.device)
            }

            private fun lerDoAnuncio(i: Info, m: MedidaAnuncio, agora: Long) {
                i.lidaMs = tempo()
                i.bateria = m.bateriaPct
                i.bpm = m.bpm
                i.semContato = m.bpm == null
                // Os anúncios chegam aos montes: um batimento por segundo basta, como na conexão.
                if (m.bpm == null || tempo() - i.enviadaMs < 900) return
                i.enviadaMs = tempo()
                trySend(LeituraPulseira(IdSensor.Ble(i.endereco), m.bpm!!, agora, m.bateriaPct, i.rssi, nome, i.serie, i.firmware))
            }
        }

        fun iniciarBusca(adaptador: BluetoothAdapter) {
            val scanner = adaptador.bluetoothLeScanner ?: return
            val config = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0)
                .build()
            val filtros = if (rodizio.modo == RodizioBusca.Modo.AMPLA) null else buildList<ScanFilter> {
                add(ScanFilter.Builder().setServiceUuid(PARCEL_HR).build())
                cadastradas().map { it.uppercase() }.filter { BluetoothAdapter.checkBluetoothAddress(it) }.take(MAX_FILTROS)
                    .forEach { add(ScanFilter.Builder().setDeviceAddress(it).build()) }
            }
            runCatching { scanner.startScan(filtros, config, callbackBusca) }
                .onSuccess {
                    escaneando = true
                    inicioBuscaMs = tempo()
                    _estado.value = EstadoReceptor.Procurando
                }
                .onFailure { _estado.value = EstadoReceptor.Erro("Não consegui iniciar a busca: ${it.message}") }
        }

        fun pararBusca() {
            if (escaneando) runCatching { adaptador()?.bluetoothLeScanner?.stopScan(callbackBusca) }
            escaneando = false
        }

        /** Pulseira que o próprio aparelho já conectou (pareada nas configurações dele) não anuncia: entra por aqui. */
        fun aproveitarConectadas() {
            val gerente = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
            runCatching { gerente.getConnectedDevices(BluetoothProfile.GATT) }.getOrNull().orEmpty().forEach { d ->
                val endereco = d.address
                if (gatts.containsKey(endereco) || endereco == pedidoTeste) return@forEach
                val nome = runCatching { d.name }.getOrNull()
                val conhecida = cadastradas().any { it.equals(endereco, ignoreCase = true) }
                if (!conhecida && !DescobertaBle.pareceMonitorCardiaco(nome, false)) return@forEach
                val agora = relogio()
                infos.getOrPut(endereco) { Info(endereco, nome, null, agora) }.ultimoSinalMs = agora
                querConectar(d)
            }
        }

        /** Mantém um pedido de conexão aberto para as pulseiras com número que sumiram (D71). */
        fun manterEsperas() {
            val quer = ConexoesBle.aguardar(ouvidas.keys.filter { !querem.containsKey(it) && it != pedidoTeste }, gatts.keys, maxConexoes, prioridade)
            esperas.keys.filter { it !in quer }.forEach(::desistir)
            quer.filter { !esperas.containsKey(it) }.forEach { e ->
                ouvidas[e]?.connectGatt(ctx, true, callbackGatt, BluetoothDevice.TRANSPORT_LE)?.let { esperas[e] = it }
            }
        }

        launch {
            var ultimoRssiMs = -INTERVALO_RSSI_MS
            while (isActive) {
                val motivo = impedimento()
                if (motivo != null) {
                    if (escaneando || gatts.isNotEmpty() || esperas.isNotEmpty()) {
                        pararBusca()
                        esperas.keys.toList().forEach(::desistir)
                        fila.atual?.let { falhou(it, FilaConexoes.SEM_RESPOSTA) }
                        gatts.keys.toList().forEach(::fechar)
                        querem.clear()
                    }
                    _estado.value = EstadoReceptor.Indisponivel(motivo.mensagem)
                    _dispositivos.value = emptyList()
                    _diagnostico.value = null
                    ultimoAnuncioMs = tempo()
                    delay(2_000)
                    continue
                }
                val agora = tempo()
                // Reinicia a busca de tempos em tempos: o Android corta buscas longas.
                if (escaneando && agora - inicioBuscaMs > REINICIAR_BUSCA_MS) pararBusca()
                if (rodizio.passo(agora, infos.values.any { !ignorada(it) }) && escaneando) pararBusca()
                if (!escaneando && agora >= proximaBuscaMs) iniciarBusca(adaptador()!!)
                if (agora - ultimoRssiMs >= INTERVALO_RSSI_MS) {
                    ultimoRssiMs = agora
                    // Conectada e muda ocupa uma conexão à toa: solta, e ela volta pelo anúncio.
                    gatts.keys.filter { e -> infos[e]?.let { it.conectado && agora - it.vivoMs > MUDA_MS } == true }.forEach(::fechar)
                    gatts.values.forEach { runCatching { it.readRemoteRssi() } }
                    aproveitarConectadas()
                    manterEsperas()
                }
                cuidarDoTeste()
                conectarProxima()
                publicar()
                vizinhos.values.removeAll { agora - it > 60_000 }
                val melhor = infos.values.filter { !ignorada(it) && relogio() - it.ultimoSinalMs < 10_000 }.mapNotNull { it.rssi }.maxOrNull()
                _diagnostico.value = DiagnosticoBle(
                    vizinhos.size, rodizio.modo,
                    surdo = infos.values.none(::viva) && agora - ultimoAnuncioMs > DiagnosticoBle.SURDO_MS,
                    falhas = falhas, ultimaFalha = ultimaFalha, melhorSinal = melhor, fraco = sinalFraco.passo(agora, melhor), semConexao = infos.values.count(::semConexao),
                )
                delay(500)
            }
        }

        awaitClose {
            pararBusca()
            esperas.keys.toList().forEach(::desistir)
            gatts.keys.toList().forEach(::fechar)
            infos.clear()
            _dispositivos.value = emptyList()
            _diagnostico.value = null
            _teste.value = null
            _estado.value = EstadoReceptor.Parado
        }
    }

    companion object {
        private val UUID_HR_SERVICE: UUID = UUID.fromString(BleHeartRateReceiver.UUID_HEART_RATE_SERVICE)
        private val UUID_HR_MEASUREMENT: UUID = UUID.fromString(BleHeartRateReceiver.UUID_HEART_RATE_MEASUREMENT)
        private val UUID_BATTERY_SERVICE: UUID = UUID.fromString(BleHeartRateReceiver.UUID_BATTERY_SERVICE)
        private val UUID_BATTERY_LEVEL: UUID = UUID.fromString(BleHeartRateReceiver.UUID_BATTERY_LEVEL)
        private val UUID_CCCD: UUID = UUID.fromString(BleHeartRateReceiver.UUID_CCCD)
        private val UUID_INFO_SERVICE: UUID = UUID.fromString(BleHeartRateReceiver.UUID_DEVICE_INFO_SERVICE)
        private val UUID_SERIE: UUID = UUID.fromString(BleHeartRateReceiver.UUID_SERIAL_NUMBER)
        private val UUID_FIRMWARE: UUID = UUID.fromString(BleHeartRateReceiver.UUID_FIRMWARE_REVISION)

        /** Texto UTF-8 de uma característica BLE, sem zeros e espaços nas pontas. */
        private fun textoBle(v: ByteArray): String? =
            String(v, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }.takeIf { it.isNotEmpty() }?.take(32)
        /** Apaga a lista de serviços que o Android guardou. Não faz parte da API pública: se faltar, segue sem. */
        private fun limparServicos(gatt: BluetoothGatt) {
            runCatching { BluetoothGatt::class.java.getMethod("refresh").invoke(gatt) }
        }

        private val PARCEL_HR = ParcelUuid(UUID_HR_SERVICE)

        private const val MAX_FILTROS = 14
        private const val ESQUECER_APOS_MS = 30_000L
        private const val CONHECER_MS = 3_000L
        private const val LIDA_MS = 10_000L
        private const val OUVIDA_MS = 10_000L
        private const val IGNORAR_MS = 2 * 60_000L
        private const val MUDA_MS = 30_000L
        private const val INTERVALO_RSSI_MS = 5_000L
        private const val REINICIAR_BUSCA_MS = 10 * 60_000L

        /** Permissões de execução que o Android pede para buscar e conectar pulseiras. */
        fun permissoesNecessarias(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            }
    }
}
