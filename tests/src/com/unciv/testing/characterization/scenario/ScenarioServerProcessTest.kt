package com.unciv.testing.characterization.scenario

import com.unciv.infrastructure.scenario.RemoteScenarioClient
import com.unciv.logic.GameStarter
import com.unciv.logic.UncivFiles
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.multiplayer.ScenarioGameSession
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.scenario.protocol.ScenarioAction
import com.unciv.scenario.protocol.ScenarioReply
import com.unciv.scenario.server.ScenarioHttpServer
import com.unciv.scenario.server.ScenarioServerMain
import com.unciv.testing.city.CityTestFixture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URLClassLoader
import java.util.concurrent.TimeUnit
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/** Дочерняя JVM загружает сохранение и правила самостоятельно, без глобального состояния фикстуры. */
class ScenarioServerProcessTest {
    @get:Rule val directory = TemporaryFolder()

    /** Короткая командная строка для Windows, включая пути загрузчика тестов Gradle. */
    private fun classpathJar(): File {
        val urls = generateSequence(javaClass.classLoader) { it.parent }
            .filterIsInstance<URLClassLoader>().flatMap { it.urLs.asSequence() }
            .map { it.toExternalForm() }.toList()
        val paths = System.getProperty("java.class.path").split(File.pathSeparator)
            .map { File(it).absoluteFile.toURI().toASCIIString() }
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainAttributes[Attributes.Name.CLASS_PATH] = (urls + paths).distinct().joinToString(" ")
        }
        return directory.newFile("classpath.jar").also { JarOutputStream(it.outputStream(), manifest).use { } }
    }

    /** Две передачи через ИИ и повтор каждой команды дают те же квитанции и снимки, что локально. */
    @Test(timeout = 150000)
    fun standaloneServerMatchesLocalGameAfterReload() {
        CityTestFixture().use {
            val game = GameStarter.startNewGame(SimulationSetup.twoAi()) { }
            val human = game.civilizations.first { it.isMajorCiv() }
            human.playerType = PlayerType.Human
            game.currentPlayerCiv = human
            game.currentPlayer = human.civName
            game.turnPhase = TurnPhase.ACTIVE
            val save = directory.newFile("world.json")
            save.writeText(UncivFiles.gameInfoToString(game, false))
            val local = ScenarioGameSession(UncivFiles.gameInfoFromString(save.readText()))
            val token = ScenarioHttpServer.newToken()
            val access = directory.newFile("access.txt").apply { writeText("$token=${human.civName}\n") }
            val log = directory.newFile("server.log")
            val executable = File(System.getProperty("java.home"), if (File.separatorChar == '\\') "bin/java.exe" else "bin/java")
            val child = ProcessBuilder(executable.absolutePath, "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8",
                "-cp", classpathJar().absolutePath, ScenarioServerMain::class.java.name, "serve",
                save.absolutePath, access.absolutePath, "0").redirectErrorStream(true).redirectOutput(log).start()
            try {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
                var port: Int? = null
                while (child.isAlive && port == null && System.nanoTime() < deadline) {
                    port = log.readLines().firstOrNull { it.startsWith("SCENARIO_READY ") }?.substringAfter(' ')?.toIntOrNull()
                    if (port == null) Thread.sleep(100)
                }
                assertNotNull(log.readText(), port)
                val client = RemoteScenarioClient("http://127.0.0.1:$port", token)
                runBlocking {
                    repeat(2) { index ->
                        val before = client.read()
                        assertEquals(local.read(human.civName), before)
                        val request = client.prepare(before, ScenarioAction.EndTurn)
                        val reply = local.submit(human.civName, request)
                        assertEquals(ScenarioReply(index + 1L, index + 1L), reply)
                        assertEquals(reply, client.submit(request))
                        assertEquals(reply, client.submit(request))
                        val after = client.read()
                        assertEquals(before.round + 1, after.round)
                        assertEquals(local.read(human.civName), after)
                    }
                }
            } catch (error: Throwable) {
                System.err.println(log.readText().replace(token, "[token]"))
                throw error
            } finally {
                child.destroy()
                if (!child.waitFor(5, TimeUnit.SECONDS)) child.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
            }
        }
    }
}
