package com.unciv.testing.graphics.editor

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.unciv.UncivGame
import com.unciv.UncivGameParameters
import com.unciv.app.desktop.NativeFontDesktop
import com.unciv.di.gameModule
import com.unciv.logic.MapFormatMigration
import com.unciv.logic.MapSaver
import com.unciv.logic.UncivFiles
import com.unciv.logic.map.TileMap
import com.unciv.models.translations.tr
import com.unciv.ui.mapeditor.MapEditorScreen
import com.unciv.ui.popup.ConfirmPopup
import com.unciv.ui.popup.Popup
import com.unciv.ui.utils.Fonts
import com.unciv.ui.utils.extensions.activate
import org.junit.Test
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.io.File

/** Проверка фонового чтения, подтверждения и повторной загрузки через вкладку редактора Desktop. */
class MapEditorFileLoadTest {
    private fun Actor.tree(): Sequence<Actor> = sequence {
        yield(this@tree)
        if (this@tree is Group) for (child in children) yieldAll(child.tree())
    }

    private fun Actor.button(title: String) = tree().filterIsInstance<TextButton>().first { it.text.toString() == title.tr() }

    /** После отказа сохраняются черновик и ввод. Подтверждение относится к первоначально выбранному файлу. */
    @Test
    fun failedReadKeepsDraftAndAllowsRetry() {
        check(GlobalContext.getOrNull() == null)
        val invalid = File.createTempFile("unciv-future-map-", ".json")
        val valid = File.createTempFile("unciv-editor-map-", ".json")
        var failure: Throwable? = null
        var phase = 0
        startKoin { modules(gameModule) }
        try {
            invalid.writeText("""{mapParameters:{mapFormatVersion:${MapFormatMigration.currentVersion + 1}},tileList:[]}""")
            Lwjgl3Application(object : ApplicationAdapter() {
                lateinit var game: UncivGame
                lateinit var draft: TileMap
                val started = System.nanoTime()
                private fun fail(e: Throwable) {
                    if (failure == null) failure = e
                    Gdx.app.exit()
                }

                override fun create() {
                    try {
                        val settings = UncivFiles.getSettingsForPlatformLaunchers()
                        game = UncivGame(
                            UncivGameParameters(
                                fontImplementation = NativeFontDesktop(
                                    Fonts.ORIGINAL_FONT_SIZE.toInt(),
                                    settings.fontFamily
                                ),
                                initialScreenFactory = { MapEditorScreen(persistGenerationDefaults = {}) }
                            ))
                        game.create()
                    } catch (e: Throwable) {
                        fail(e)
                    }
                }

                override fun render() {
                    if (failure != null || phase == 5) return
                    try {
                        Gdx.graphics.isContinuousRendering = true
                        game.render()
                        check(System.nanoTime() - started < 35_000_000_000L) { "Timeout in phase $phase" }
                        val editor = game.screen as? MapEditorScreen ?: return
                        val tab = editor.tabs.load
                        val popup = editor.stage.actors.filterIsInstance<Popup>()
                            .firstOrNull { it.isVisible }
                        when (phase) {
                            0 -> {
                                draft = editor.tileMap
                                val copy = editor.getMapCloneForSave()
                                copy.mapParameters.name = "Retry"
                                valid.writeText(MapSaver.mapToSavedString(copy))
                                // Передаём временные файлы напрямую, не добавляя их в пользовательский каталог карт.
                                editor.tabs.selectPage("Load")
                                editor.isDirty = true
                                tab.selectFile(FileHandle(invalid))
                                tab.button("Load map").activate()
                                tab.selectFile(null)
                            }

                            1, 3 -> {
                                if (popup !is ConfirmPopup) return
                                popup.button("Load map").activate()
                            }

                            2 -> {
                                if (popup == null || popup is ConfirmPopup) return
                                val text = popup.tree().filterIsInstance<Label>()
                                    .joinToString { it.text.toString() }
                                if (!text.contains("Error loading map!".tr())) return
                                check(
                                    text.contains(invalid.name) && text.contains("Map file".tr()) && text.contains(
                                        "UncivShowableException"
                                    )
                                ) { text }
                                check(popup.button("Copy to clipboard").isVisible)
                                check(editor.tileMap === draft && editor.isDirty && editor.mapHolder.stage === editor.stage)
                                check(Gdx.input.inputProcessor === editor.stage)
                                popup.button("Close").activate()
                                tab.selectFile(FileHandle(valid))
                                tab.button("Load map").activate()
                            }

                            4 -> {
                                if (popup != null || editor.tileMap === draft) return
                                check(editor.tileMap.mapParameters.name == "Retry")
                                check(editor.tileMap.values.size == draft.values.size)
                                check(!editor.isDirty && editor.mapHolder.stage === editor.stage)
                                check(Gdx.input.inputProcessor === editor.stage)
                                Gdx.app.exit()
                            }
                        }
                        phase++
                    } catch (e: Throwable) {
                        fail(e)
                    }
                }

                override fun dispose() {
                    if (::game.isInitialized) game.dispose()
                }
            }, Lwjgl3ApplicationConfiguration().apply {
                setWindowedMode(1280, 800)
                setInitialVisible(false)
                disableAudio(true)
            })
        } finally {
            stopKoin()
            invalid.delete()
            valid.delete()
        }
        failure?.let { throw AssertionError("Editor load phase $phase: ${it.message}", it) }
        check(phase == 5)
    }
}
