package br.com.slimfit.pulse.receiver

/**
 * Decodificadores puros dos protocolos, usados pelas implementações reais.
 * Ficam aqui (sem Android) para poderem ser testados na JVM.
 */
object Protocolos {
    /** Resultado da característica Heart Rate Measurement (0x2A37). */
    data class MedicaoBle(
        val bpm: Int,
        /** null = a pulseira não informa contato com a pele. */
        val contatoComPele: Boolean?,
        val energiaKj: Int?,
        /** Intervalos RR em milissegundos. */
        val rrMs: List<Double>,
    )

    /**
     * Decodifica a característica 0x2A37 do Heart Rate Service (0x180D), conforme a
     * especificação Bluetooth SIG: byte 0 = flags; bit 0 = FC em uint16; bits 1–2 =
     * contato; bit 3 = energia gasta presente; bit 4 = intervalos RR presentes (1/1024 s).
     */
    fun decodificarHeartRateMeasurement(dados: ByteArray): MedicaoBle {
        require(dados.size >= 2) { "pacote 0x2A37 curto demais" }
        val flags = dados[0].toInt() and 0xFF
        var i = 1
        fun u8() = dados[i++].toInt() and 0xFF
        fun u16(): Int {
            require(i + 1 < dados.size) { "pacote 0x2A37 truncado" }
            return u8() or (u8() shl 8)
        }
        val bpm = if (flags and 0x01 != 0) u16() else u8()
        val contato = when ((flags shr 1) and 0x03) {
            0b10 -> false
            0b11 -> true
            else -> null
        }
        val energia = if (flags and 0x08 != 0) u16() else null
        val rr = ArrayList<Double>()
        if (flags and 0x10 != 0) {
            while (i + 1 < dados.size) rr += u16() * 1000.0 / 1024.0
        }
        return MedicaoBle(bpm, contato, energia, rr)
    }

    /** Resultado de uma página de dados ANT+ do perfil Heart Rate (device type 120). */
    data class PaginaAntHrm(val pagina: Int, val bpm: Int, val contagemBatimentos: Int, val bateriaPct: Int?)

    /**
     * Decodifica a carga útil de 8 bytes de uma mensagem broadcast ANT+ HRM.
     * Em toda página: byte 6 = contagem de batimentos, byte 7 = FC calculada.
     * Página 7 (status da bateria): byte 1 = nível em % (0xFF = não informado).
     * O bit 7 do byte 0 é o "page change toggle" e é ignorado.
     */
    fun decodificarAntHrm(carga: ByteArray): PaginaAntHrm {
        require(carga.size == 8) { "carga ANT+ deve ter 8 bytes" }
        val pagina = carga[0].toInt() and 0x7F
        val bateria = if (pagina == 7) (carga[1].toInt() and 0xFF).takeIf { it in 0..100 } else null
        return PaginaAntHrm(
            pagina = pagina,
            bpm = carga[7].toInt() and 0xFF,
            contagemBatimentos = carga[6].toInt() and 0xFF,
            bateriaPct = bateria,
        )
    }
}
