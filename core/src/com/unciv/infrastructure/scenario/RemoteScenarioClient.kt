package com.unciv.infrastructure.scenario

import com.unciv.infrastructure.battle.network.BattleHttpTransport
import com.unciv.infrastructure.battle.network.UrlBattleHttpTransport
import com.unciv.scenario.protocol.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Один клиент обслуживает одну назначенную сторону. Неопределённый исход требует повтора того же запроса. */
class RemoteScenarioClient(private val transport: BattleHttpTransport, private val token: String) {
    constructor(url: String, token: String) : this(UrlBattleHttpTransport(url), token)

    private val mutex = Mutex()
    private var pending: ScenarioRequest? = null

    suspend fun read(): ScenarioSnapshot = mutex.withLock {
        ScenarioCodec.snapshot(transport.request("GET", "/v1/scenario/snapshot", token = token))
    }

    /** Ревизия берётся из показанного игроку снимка. Автоматическая замена её на свежую изменила бы намерение. */
    fun prepare(snapshot: ScenarioSnapshot, action: ScenarioAction): ScenarioRequest {
        require(snapshot.version == ScenarioProtocol.VERSION && snapshot.viewer != null)
        val last = snapshot.cursor.lastReply?.sequence ?: 0L
        require(last in 0L until Long.MAX_VALUE - 1)
        return ScenarioRequest(snapshot.version, last + 1, snapshot.cursor.revision, action)
    }

    /** После переподключения можно передать сохранённый запрос новому экземпляру клиента. */
    suspend fun submit(request: ScenarioRequest): ScenarioReply = mutex.withLock {
        check(pending == null || pending == request) { "Retry the outstanding scenario request first" }
        val body = ScenarioCodec.encode(request)
        pending = request
        val reply = ScenarioCodec.reply(transport.request("POST", "/v1/scenario/command", body, token))
        check(reply.sequence == request.sequence)
        pending = null
        reply
    }
}
