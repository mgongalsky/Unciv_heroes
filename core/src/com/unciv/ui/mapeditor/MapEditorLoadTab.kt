package com.unciv.ui.mapeditor

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.Constants
import com.unciv.logic.MapSaver
import com.unciv.logic.UncivShowableException
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.translations.tr
import com.unciv.ui.popup.Popup
import com.unciv.ui.popup.ToastPopup
import com.unciv.ui.popup.ConfirmPopup
import com.unciv.ui.utils.AutoScrollPane
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.KeyCharAndCode
import com.unciv.ui.utils.TabbedPager
import com.unciv.ui.utils.extensions.isEnabled
import com.unciv.ui.utils.extensions.keyShortcuts
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.utils.Log
import kotlin.concurrent.thread

class MapEditorLoadTab(
    private val editorScreen: MapEditorScreen,
    headerHeight: Float
): Table(BaseScreen.skin), TabbedPager.IPageExtensions {
    private val mapFiles = MapEditorFilesTable(
        initWidth = editorScreen.getToolsWidth() - 20f,
        includeMods = true,
        this::selectFile)

    private val loadButton = "Load map".toTextButton()
    private val deleteButton = "Delete map".toTextButton()

    private var chosenMap: FileHandle? = null

    init {
        val buttonTable = Table(skin)
        buttonTable.defaults().pad(10f).fillX()
        loadButton.onActivation { loadHandler() }
        loadButton.keyShortcuts.add(KeyCharAndCode.RETURN)
        buttonTable.add(loadButton)
        deleteButton.onActivation { deleteHandler() }
        deleteButton.keyShortcuts.add(KeyCharAndCode.DEL)
        buttonTable.add(deleteButton)
        buttonTable.pack()

        val fileTableHeight = editorScreen.stage.height - headerHeight - buttonTable.height - 2f
        val scrollPane = AutoScrollPane(mapFiles, skin)
        scrollPane.setOverscroll(false, true)
        add(scrollPane).height(fileTableHeight).width(editorScreen.getToolsWidth() - 20f).row()
        add(buttonTable).row()
    }

    /** Фиксируем выбор до подтверждения. При повторном открытии вкладки список сбрасывает выбранный файл. */
    private fun loadHandler() {
        val file = chosenMap ?: return
        editorScreen.askIfDirty(
            "Do you want to load another map without saving the recent changes?",
            "Load map"
        ) {
            val progress = Popup(editorScreen).apply {
                addGoodSizedLabel(Constants.loading)
                open()
            }
            thread(name = "MapLoader", isDaemon = true) { loaderThread(file, progress) }
        }
    }

    private fun deleteHandler() {
        if (chosenMap == null) return
        ConfirmPopup(
            editorScreen,
            "Are you sure you want to delete this map?",
            "Delete map",
        ) {
            chosenMap!!.delete()
            mapFiles.update()
        }.open()
    }

    override fun activated(index: Int, caption: String, pager: TabbedPager) {
        pager.setScrollDisabled(true)
        mapFiles.update()
        selectFile(null)
    }

    override fun deactivated(index: Int, caption: String, pager: TabbedPager) {
        pager.setScrollDisabled(false)
    }

    fun selectFile(file: FileHandle?) {
        chosenMap = file
        loadButton.isEnabled = (file != null)
        deleteButton.isEnabled = (file != null)
        deleteButton.color = if (file != null) Color.SCARLET else Color.BROWN
    }

    /** В фоне читаем только файл. Проверку правил и изменение сцены выполняем в потоке интерфейса. */
    private fun loaderThread(file: FileHandle, progress: Popup) {
        val map = try {
            MapSaver.loadMap(file, checkSizeErrors = false)
        } catch (error: Exception) {
            Gdx.app.postRunnable {
                progress.close()
                showLoadFailure(file, "Map file", error)
            }
            return
        }
        Gdx.app.postRunnable {
            progress.close()
            if (com.unciv.UncivGame.Current.screen !== editorScreen) return@postRunnable
            var phase = "Rulesets"
            try {
                val parameters = map.mapParameters
                // В ранних картах базовый набор мог быть записан среди модов.
                val base =
                        parameters.mods.firstOrNull { RulesetCache[it]?.modOptions?.isBaseRuleset == true }
                if (base != null) {
                    parameters.baseRuleset = base
                    parameters.mods.remove(base)
                }
                val missing =
                        (parameters.mods + parameters.baseRuleset).filter { it !in RulesetCache }
                if (missing.isNotEmpty()) {
                    ToastPopup("Missing mods: [${missing.joinToString()}]", editorScreen)
                    return@postRunnable
                }
                val ruleset = RulesetCache.getComplexRuleset(parameters)
                phase = "Map Options"
                val errors = map.getRulesetIncompatibility(ruleset)
                if (errors.isNotEmpty()) map.removeMissingTerrainModReferences(ruleset)
                phase = "Map editor"
                editorScreen.loadMap(map, ruleset)
                if (errors.isNotEmpty()) {
                    val message = "{This map has errors:}\n\n" + errors.sorted()
                        .joinToString("\n") { it.tr() } +
                            "\n\n{The incompatible elements have been removed.}"
                    ToastPopup(message, editorScreen, 4000L)
                }
            } catch (error: Exception) {
                Gdx.input.inputProcessor = editorScreen.stage
                showLoadFailure(file, phase, error)
            }
        }
    }

    fun noMapsAvailable() = mapFiles.noMapsAvailable()

    /** Оставляем причину на экране до закрытия. Подробный отчёт копируется только по нажатию пользователя. */
    private fun showLoadFailure(file: FileHandle, phase: String, error: Exception) {
        val context = "MapEditor / $phase / ${file.name()}"
        Log.error(context, error)
        if (com.unciv.UncivGame.Current.screen !== editorScreen) return
        val root = generateSequence<Throwable>(error) { it.cause }.take(16).last()
        val reason = if (error is UncivShowableException) error.message.orEmpty().tr()
        else root.message.orEmpty().lineSequence().firstOrNull().orEmpty().take(240)
        val summary = "${file.name()} • ${phase.tr()}\n${root.javaClass.simpleName}\n$reason"
        Popup(editorScreen).apply {
            addGoodSizedLabel("Error loading map!").row()
            // Имя файла и сообщение исключения не должны интерпретироваться как ключи перевода.
            addGoodSizedLabel("").apply { actor.setText(summary) }.row()
            addButton("Copy to clipboard") {
                Gdx.app.clipboard.contents = "$context\n${error.stackTraceToString()}"
            }.row()
            addCloseButton()
            open()
        }
    }
}
