package com.unciv.scenario.server

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.headless.HeadlessFiles
import com.unciv.UncivGame
import com.unciv.UncivGameParameters
import com.unciv.di.gameModule
import com.unciv.infrastructure.scenario.RemoteScenarioClient
import com.unciv.logic.UncivFiles
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.multiplayer.ScenarioGameSession
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.scenario.protocol.ScenarioCodec
import kotlinx.coroutines.runBlocking
import org.koin.core.context.startKoin
import java.io.File
import java.net.InetSocketAddress

/** Одна JVM обслуживает одно доверенное сохранение из каталога ресурсов игры. */
object ScenarioServerMain {
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.firstOrNull() == "client") {
            require(args.size in 2..3) { "client <url> [request.json]" }
            val client =
                    RemoteScenarioClient(args[1], requireNotNull(System.getenv("SCENARIO_TOKEN")))
            runBlocking {
                val result = if (args.size == 2) ScenarioCodec.encode(client.read()) else {
                    val request = ScenarioCodec.request(File(args[2]).readText())
                    ScenarioCodec.encode(client.submit(request))
                }
                println(result)
            }
            return
        }
        require(args.size in 3..4 && args[0] == "serve") { "serve <save> <access-file> [port]" }
        val port = args.getOrNull(3)?.toInt() ?: 8082
        require(port in 0..65535)
        val access = readAccess(File(args[2]))
        require(File("jsons/gameConstants.json").isFile) { "Start in the game assets directory" }
        Gdx.files = HeadlessFiles()
        startKoin { modules(gameModule) }
        UncivGame.Current = UncivGame(UncivGameParameters(consoleMode = true))
        UncivGame.Current.settings = GameSettings().apply { showTutorials = false }
        RulesetCache.loadRulesets(consoleMode = true)
        val game = UncivFiles.gameInfoFromString(File(args[1]).readText())
        val humans = game.civilizations.filter {
            it.playerType == PlayerType.Human && !it.isSpectator() && !it.isDefeated()
        }.map { it.civName }.toSet()
        require(humans.isNotEmpty() && access.values.filterNotNull().toSet() == humans) {
            "Assign one token to each living human participant"
        }
        require(
            game.turnPhase == com.unciv.pure.application.scenario.TurnPhase.ACTIVE &&
                    game.currentPlayer in humans && !game.shouldStopForVictory
        ) { "Save must be on an active human turn" }
        val server = ScenarioHttpServer(
            InetSocketAddress("127.0.0.1", port),
            ScenarioGameSession(game),
            access
        )
        Runtime.getRuntime().addShutdownHook(Thread { server.close() })
        server.start()
        println("SCENARIO_READY ${server.port}")
    }

    /** Строка token=имя назначает сторону. Пустое имя оставляет только права наблюдателя. */
    private fun readAccess(file: File): Map<String, String?> {
        val seats = mutableMapOf<String, String?>()
        for (line in file.readLines().filter { it.isNotBlank() }) {
            val token = line.substringBefore('=')
            require('=' in line && token !in seats) { "Invalid or duplicate access entry" }
            seats[token] = line.substringAfter('=').trim().ifEmpty { null }
        }
        return seats
    }
}
