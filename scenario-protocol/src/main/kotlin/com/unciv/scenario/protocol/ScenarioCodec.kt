package com.unciv.scenario.protocol

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.StringReader

/** Общий формат HTTP. Для входящих команд разрешены только перечисленные скалярные поля. */
object ScenarioCodec {
    const val MAX_REQUEST_BYTES = 4096
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()

    fun encode(request: ScenarioRequest): String {
        val fields = JsonObject()
        fun point(value: ScenarioPoint) {
            fields.addProperty("x", value.x)
            fields.addProperty("y", value.y)
        }
        fields.addProperty("version", request.version)
        fields.addProperty("sequence", request.sequence)
        fields.addProperty("revision", request.expectedRevision)
        when (val action = request.action) {
            ScenarioAction.EndTurn -> fields.addProperty("action", "END_TURN")
            is ScenarioAction.Move -> {
                fields.addProperty("action", "MOVE")
                fields.addProperty("actor", action.actorId)
                point(action.target)
            }
            is ScenarioAction.Attack -> {
                fields.addProperty("action", "ATTACK")
                fields.addProperty("actor", action.actorId)
                point(action.target)
            }
            is ScenarioAction.Visit -> {
                fields.addProperty("action", "VISIT")
                fields.addProperty("actor", action.actorId)
            }
            is ScenarioAction.FoundCity -> {
                fields.addProperty("action", "FOUND_CITY")
                fields.addProperty("actor", action.actorId)
            }
            is ScenarioAction.Answer -> {
                fields.addProperty("action", "ANSWER")
                fields.addProperty("scene", action.sequence)
                fields.addProperty("cinematic", action.cinematic)
                action.choice?.let { fields.addProperty("choice", it) }
            }
            is ScenarioAction.Purchase -> {
                fields.addProperty("action", "PURCHASE")
                fields.addProperty("city", action.cityId)
                fields.addProperty("construction", action.construction)
                fields.addProperty("queue", action.queuePosition)
                fields.addProperty("currency", action.currency)
                fields.addProperty("cost", action.cost)
                action.tile?.let { point(it) }
            }
            is ScenarioAction.Tactic -> {
                fields.addProperty("action", "TACTIC")
                fields.addProperty("troop", action.troopId)
                fields.addProperty("option", action.option)
            }
        }
        return gson.toJson(fields).also { require(it.toByteArray().size <= MAX_REQUEST_BYTES) }
    }

    /** Читаем имена до построения объекта, чтобы повтор ключа не затёр первое значение. */
    fun request(text: String): ScenarioRequest {
        require(text.toByteArray().size <= MAX_REQUEST_BYTES)
        val fields = mutableMapOf<String, Any>()
        try {
            JsonReader(StringReader(text)).use { reader ->
                reader.strictness = Strictness.STRICT
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    require(key !in fields)
                    fields[key] = when (reader.peek()) {
                        JsonToken.NUMBER -> reader.nextString().toLong()
                        JsonToken.STRING -> reader.nextString()
                        JsonToken.BOOLEAN -> reader.nextBoolean()
                        else -> throw IllegalArgumentException("Expected a scalar")
                    }
                }
                reader.endObject()
                require(reader.peek() == JsonToken.END_DOCUMENT)
            }
        } catch (e: java.io.IOException) {
            throw IllegalArgumentException("Malformed scenario request", e)
        } catch (e: IllegalStateException) {
            throw IllegalArgumentException("Invalid scenario request shape", e)
        }
        fun string(key: String) = requireNotNull(fields.remove(key) as? String)
        fun number(key: String) = requireNotNull(fields.remove(key) as? Long)
        fun int(key: String) = number(key).also { require(it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) }.toInt()
        fun point() = ScenarioPoint(int("x"), int("y"))
        val version = int("version")
        val sequence = number("sequence")
        val revision = number("revision")
        require(revision >= 0)
        val action = when (string("action")) {
            "END_TURN" -> ScenarioAction.EndTurn
            "MOVE" -> ScenarioAction.Move(int("actor"), point())
            "ATTACK" -> ScenarioAction.Attack(int("actor"), point())
            "VISIT" -> ScenarioAction.Visit(int("actor"))
            "FOUND_CITY" -> ScenarioAction.FoundCity(int("actor"))
            "ANSWER" -> ScenarioAction.Answer(number("scene"),
                if ("choice" in fields) string("choice") else null,
                requireNotNull(fields.remove("cinematic") as? Boolean))
            "PURCHASE" -> ScenarioAction.Purchase(string("city"), string("construction"), int("queue"),
                string("currency"), int("cost"), if ("x" in fields) point() else null)
            "TACTIC" -> ScenarioAction.Tactic(int("troop"), int("option"))
            else -> throw IllegalArgumentException("Unknown scenario action")
        }
        require(fields.isEmpty())
        return ScenarioRequest(version, sequence, revision, action)
    }

    /** Ответ включает версию и явный признак успеха, чтобы потерянное поле отказа не означало успех. */
    fun encode(reply: ScenarioReply): String = gson.toJson(JsonObject().apply {
        addProperty("version", ScenarioProtocol.VERSION)
        addProperty("sequence", reply.sequence)
        addProperty("revision", reply.revision)
        addProperty("result", reply.rejection?.name ?: "APPLIED")
    })

    fun reply(text: String): ScenarioReply {
        val value = gson.fromJson(text, JsonObject::class.java)
        require(value.get("version").asInt == ScenarioProtocol.VERSION)
        val result = value.get("result").asString
        return ScenarioReply(value.get("sequence").asLong, value.get("revision").asLong,
            if (result == "APPLIED") null else ScenarioRejection.valueOf(result))
    }

    fun encode(snapshot: ScenarioSnapshot): String = gson.toJson(snapshot)

    fun snapshot(text: String): ScenarioSnapshot {
        val value = requireNotNull(gson.fromJson(text, ScenarioSnapshot::class.java))
        require(value.version == ScenarioProtocol.VERSION)
        requireNotNull(value.cursor)
        requireNotNull(value.tiles)
        require(value.cursor.revision >= 0 && value.round >= 0)
        return value
    }
}
