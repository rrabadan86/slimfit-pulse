package br.com.slimfit.pulse.nuvem

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.OffsetDateTime

/** Leitura tolerante de JSON: campo ausente ou null vira null. */
internal fun JsonObject.texto(chave: String): String? =
    (this[chave] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

internal fun JsonObject.numero(chave: String): Double? = (this[chave] as? JsonPrimitive)?.doubleOrNull
internal fun JsonObject.inteiro(chave: String): Int? = numero(chave)?.toInt()
internal fun JsonObject.logico(chave: String): Boolean? = (this[chave] as? JsonPrimitive)?.booleanOrNull
internal fun JsonObject.objeto(chave: String): JsonObject? = (this[chave] as? JsonObject)
internal fun JsonObject.lista(chave: String): List<JsonElement> = (this[chave] as? kotlinx.serialization.json.JsonArray) ?: emptyList()

/** timestamptz do Postgres → epoch ms. */
internal fun JsonObject.instante(chave: String): Long? = texto(chave)?.let { paraEpochMs(it) }

internal fun paraEpochMs(t: String): Long =
    runCatching { OffsetDateTime.parse(t.replace(' ', 'T')).toInstant().toEpochMilli() }
        .getOrElse { Instant.parse(t).toEpochMilli() }

internal fun epochParaIso(ms: Long): String = Instant.ofEpochMilli(ms).toString()

internal val JsonElement.obj: JsonObject get() = jsonObject
internal val JsonElement.arr get() = jsonArray
internal val JsonElement.str: String? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
