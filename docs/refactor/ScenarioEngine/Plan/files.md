# Файлы ScenarioEngine

[План](PLAN.md) · [Этапы](STEPS.md) · [Путеводитель](../CODE_GUIDE.md)

Пути указаны относительно корня проекта. В M1-A добавлены 12 документов и два тестовых класса. В M1-B переносов и удалений файлов нет.

## Документы

| Путь | Назначение |
|---|---|
| `docs/refactor/ScenarioEngine/Research/RESEARCH.md` | Исходные вызовы, воспроизведение и выводы M1-B |
| `docs/refactor/ScenarioEngine/Plan/PLAN.md` | Архитектура, совместимость и критерии |
| `docs/refactor/ScenarioEngine/Plan/STEPS.md` | Статус обеих фаз, обновлён в B |
| `docs/refactor/ScenarioEngine/Plan/files.md` | Перечень фактических изменений M1 |
| `docs/refactor/ScenarioEngine/Plan/STEP_01_Collection.md` | Обе фазы, результаты и повторная приёмка |
| `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` | Создание партии |
| `docs/refactor/ScenarioEngine/Plan/STEP_03_Turns.md` | Ходы и ограниченный запуск |
| `docs/refactor/ScenarioEngine/Plan/STEP_04_WorldCommands.md` | Действия мировой карты |
| `docs/refactor/ScenarioEngine/Plan/STEP_05_Battles.md` | Тактическая миграция |
| `docs/refactor/ScenarioEngine/Plan/STEP_06_Simulation.md` | Полные прогоны |
| `docs/refactor/ScenarioEngine/Plan/STEP_07_Network.md` | Серверное исполнение |
| `docs/refactor/ScenarioEngine/CODE_GUIDE.md` | Текущий путь исполнения и проверки M1-B |

## Исправление после M1-A и подключение M1-B

| Путь | Изменение |
|---|---|
| `core/src/com/unciv/logic/map/TileInfo.kt` | Исправление после A. Восстановление типа и связи с клеткой, удаление временных флагов |
| `core/src/com/unciv/logic/map/UnitMovementAlgorithms.kt` | Исправление после A. Посещение после размещения без повторного движения из UI |
| `core/src/com/unciv/ui/tilegroups/TileGroup.kt` | Исправление после A. Отображение улучшения по состоянию карты |
| `core/src/com/unciv/logic/map/MapUnit.kt` | В B убрано глобальное обновление экрана при подборе |
| `core/src/com/unciv/logic/map/Visitable.kt` | В B подключены доменная классификация и адаптер, удалён старый расчёт |
| `core/src/com/unciv/ui/tilegroups/TileGroupIcons.kt` | В B удалено определение подбора по разнице кадров |
| `tests/src/com/unciv/testing/characterization/scenario/ResourceCollectionTest.kt` | Создан в A, при исправлении обновлены подготовка карты и момент проверки наград |
| `tests/src/com/unciv/testing/characterization/scenario/ResourceMovementTest.kt` | Создан в A, добавлены сохранения, в B проверены подписка, изоляция и отсутствие вызова глобального UI |
| `tests/src/com/unciv/testing/characterization/scenario/ResourcePickupRegressionTest.kt` | Создан после A для двух воспроизведённых ошибок |

## Остальные файлы M1-B

| Путь | Изменение |
|---|---|
| `core/src/com/unciv/pure/domain/visitable/PickupRules.kt` | Создан. Типы и правила наград |
| `core/src/com/unciv/pure/application/visitable/CollectPickupUseCase.kt` | Создан. Проверки, выбор города, результат и событие |
| `core/src/com/unciv/logic/map/PickupAdapter.kt` | Создан. Снимок входа и применение к миру |
| `core/src/com/unciv/logic/GameInfo.kt` | Изменён. Временная подписка партии |
| `core/src/com/unciv/ui/worldscreen/PickupPresentation.kt` | Создан. Подписка и изображения клеток |
| `core/src/com/unciv/ui/worldscreen/PickupPresentationQueue.kt` | Создан. Очередь эффектов и отмена |
| `core/src/com/unciv/ui/worldscreen/MovementRequests.kt` | Создан. Проверка актуальности фонового расчёта |
| `core/src/com/unciv/ui/worldscreen/WorldMapHolder.kt` | Изменён. Проверка перед движением и последовательное исполнение группы |
| `core/src/com/unciv/ui/worldscreen/WorldScreen.kt` | Изменён. Жизненный цикл подписки и локальный допуск команд |
| `tests/src/com/unciv/testing/pure/domain/visitable/PickupRulesTest.kt` | Создан. Правила пяти видов добычи |
| `tests/src/com/unciv/testing/pure/application/visitable/CollectPickupUseCaseTest.kt` | Создан. Отказы, выбор города и результат |
| `tests/src/com/unciv/testing/worldscreen/PickupPresentationQueueTest.kt` | Создан. Видимость, порядок и отмена |
| `tests/src/com/unciv/testing/worldscreen/MovementRequestsTest.kt` | Создан. Однократность и устаревшие ответы |

## M2-A. Запуск и изоляция

| Путь | Изменение |
|---|---|
| `tests/src/com/unciv/testing/city/ScenarioGameStarterTest.kt` | Добавлены четыре теста запуска, контроллеров, общих настроек, Koin и ID |
| `tests/src/com/unciv/testing/characterization/scenario/GameIsolationTest.kt` | Создан. Четыре теста копии мира, армии, истории посещений и сохранений |
| `docs/refactor/ScenarioEngine/Plan/STEP_01_Collection.md` | Подтверждение ручной приёмки M1-B |
| `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` | Матрица, результаты, дефекты и сценарий приёмки |
| `docs/refactor/ScenarioEngine/Plan/STEPS.md` | Статусы M1-B и M2-A |
| `docs/refactor/ScenarioEngine/Plan/files.md` | Состав изменений M2-A |
| `docs/refactor/ScenarioEngine/Research/RESEARCH.md` | Установленные зависимости и границы проверок |
| `docs/refactor/ScenarioEngine/CODE_GUIDE.md` | Пути запуска и восстановления, имена тестов |

## M2-B. Запуск и изоляция

Фабрика `GameSessionFactory` находится в `GameStarter.kt`. Список включает новые и изменённые файлы фазы.

- `core/src/com/unciv/di/GameModule.kt`
- `core/src/com/unciv/logic/GameInfo.kt`
- `core/src/com/unciv/logic/GameStarter.kt`
- `core/src/com/unciv/logic/army/ArmyInfo.kt`
- `core/src/com/unciv/logic/army/ArmyManager.kt`
- `core/src/com/unciv/logic/city/CityInfo.kt`
- `core/src/com/unciv/logic/city/InstantiateScenarioCitiesUseCase.kt`
- `core/src/com/unciv/logic/civilization/CivilizationInfo.kt`
- `core/src/com/unciv/logic/map/MapUnit.kt`
- `core/src/com/unciv/logic/map/TileInfo.kt`
- `core/src/com/unciv/logic/map/TileMap.kt`
- `core/src/com/unciv/logic/map/Visitable.kt`
- `core/src/com/unciv/logic/story/StoryWorldEffects.kt`
- `core/src/com/unciv/models/metadata/GameParameters.kt`
- `core/src/com/unciv/models/metadata/Player.kt`
- `core/src/com/unciv/models/ruleset/unit/BaseUnit.kt`
- `core/src/com/unciv/pure/application/army/AddUnitsUseCase.kt`
- `core/src/com/unciv/pure/application/army/FillArmyUseCase.kt`
- `core/src/com/unciv/pure/application/scenario/SessionParticipants.kt`
- `core/src/com/unciv/pure/domain/army/ArmyCopy.kt`
- `core/src/com/unciv/pure/domain/scenario/SessionIds.kt`
- `core/src/com/unciv/pure/domain/troop/TroopFactory.kt`
- `tests/src/com/unciv/testing/characterization/scenario/GameIsolationTest.kt`
- `tests/src/com/unciv/testing/city/CityFixtureIsolationTest.kt`
- `tests/src/com/unciv/testing/city/CityGameMigrationTest.kt`
- `tests/src/com/unciv/testing/city/CityGamePersistenceTest.kt`
- `tests/src/com/unciv/testing/city/CityTestFixture.kt`
- `tests/src/com/unciv/testing/city/ScenarioGameStarterTest.kt`
- `tests/src/com/unciv/testing/pure/application/army/SessionArmyIdsTest.kt`
- `tests/src/com/unciv/testing/pure/application/scenario/SessionParticipantsTest.kt`
- `tests/src/com/unciv/testing/pure/domain/scenario/SessionIdsTest.kt`
- `tests/src/com/unciv/testing/story/StoryWorldEffectsTest.kt`
- `tests/src/com/unciv/testing/victory/ScenarioVictoryStartupTest.kt`
- `docs/refactor/ScenarioEngine/Plan/STEPS.md`
- `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md`
- `docs/refactor/ScenarioEngine/Plan/files.md`
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md`
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md`

## Исправление M2-B после проверки боя с карты

- `core/src/com/unciv/ui/battlescreen/BattleScreen.kt` — выбор правил партии атакующего.
- `tests/src/com/unciv/testing/WorldBattleScreenTest.kt` — новый графический тест открытия боя с карты.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — статус повторной приёмки.
- `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` — результаты проверок и повторная атака.
- `docs/refactor/ScenarioEngine/Plan/files.md` — состав исправления.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — путь сбоя и границы воспроизведения.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — источники правил и запуск проверок.

## M2-B. Совместимость ранних карт кампании

- `core/src/com/unciv/logic/MapFormatMigration.kt` — перенос записей войск при чтении карт версии 0.
- `tests/src/com/unciv/testing/city/HistoricalCampaignMapTest.kt` — новый набор проверок ранней армии, пустых позиций и приоритета записанных слотов.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — подтверждение боя и статус проверки карт.
- `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` — результаты и ручная проверка.
- `docs/refactor/ScenarioEngine/Plan/files.md` — состав исправления.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — различия исторических форматов.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — путь миграции и запуск тестов.

## M2-B. Диагностика загрузки в редакторе

- `core/src/com/unciv/ui/mapeditor/MapEditorLoadTab.kt` — фиксация файла, этапы загрузки и копирование ошибки.
- `tests/src/com/unciv/testing/MapEditorFileLoadTest.kt` — отказ чтения, подтверждение и повторная загрузка.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — статус диагностики.
- `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` — проверки и воспроизведение в интерфейсе.
- `docs/refactor/ScenarioEngine/Plan/files.md` — состав изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — обработчики ошибок и изменение выбора.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — этапы отчёта и запуск теста.

## M2-B. Привязка юнитов редактора

- `core/src/com/unciv/models/ruleset/Ruleset.kt` — копирование итоговых определений после объединения модов.
- `core/src/com/unciv/logic/GameInfo.kt` — устранение повторного копирования.
- `tests/src/com/unciv/testing/city/CityTestFixture.kt` — удаление ручной привязки.
- `tests/src/com/unciv/testing/city/HistoricalCampaignMapTest.kt` — повторное открытие, изоляция и замена юнита модом.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — контракт владения определениями.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — статус M2-B.
- `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` — воспроизведение, проверки и приёмка.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — причина расхождения с тестами.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — точка привязки юнитов.

## M3-A. Характеристизация ходов

- `tests/src/com/unciv/testing/characterization/scenario/TurnFlowTest.kt` — пять интеграционных проверок хода и ограничитель для цепочки ИИ.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — границы M3-A.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — приёмка M2-B и статус M3-A.
- `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` — подтверждение исправления редактора.
- `docs/refactor/ScenarioEngine/Plan/STEP_03_Turns.md` — наблюдения, проверки и ручная приёмка.
- `docs/refactor/ScenarioEngine/Plan/files.md` — состав изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — вызовы, зависимости и превышение лимита.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — запуск и границы тестов управления ходами.

## M3-B. Управление ходами и ограниченная симуляция

- `core/src/com/unciv/pure/application/scenario/TurnSession.kt` — фазы, команда и ограничение цикла.
- `core/src/com/unciv/pure/domain/scenario/TurnEconomy.kt` — содержание и начисления.
- `core/src/com/unciv/logic/GameInfo.kt` — сохранение фазы и входы исполнения.
- `core/src/com/unciv/logic/GameTurnAdapter.kt` — операции над миром.
- `core/src/com/unciv/logic/civilization/CivilizationInfo.kt` — применение начислений.
- `core/src/com/unciv/logic/civilization/CivInfoStats.kt` — условия скидок.
- `core/src/com/unciv/logic/multiplayer/OnlineMultiplayer.kt` — сохранение начатой фазы при смене роли.
- `core/src/com/unciv/ui/worldscreen/WorldScreen.kt` — фиксация команды и проверка копии.
- `core/src/com/unciv/ui/utils/KeyCharAndCode.kt` — проверка клавиатуры по запросу.
- `core/src/com/unciv/models/simulation/Simulation.kt` — запуск независимых миров.
- `core/src/com/unciv/models/simulation/SimulationStep.kt` — результат прогона.
- `tests/src/com/unciv/testing/pure/application/scenario/TurnSessionTest.kt` — переходы фаз.
- `tests/src/com/unciv/testing/pure/domain/scenario/TurnEconomyTest.kt` — формулы экономики.
- `tests/src/com/unciv/testing/characterization/scenario/TurnFlowTest.kt` — передача, паузы и восстановление.
- `tests/src/com/unciv/testing/city/ScenarioGameStarterTest.kt` — прогон активного ИИ.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — границы M3-B.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — приёмка M3-A и статус M3-B.
- `docs/refactor/ScenarioEngine/Plan/STEP_03_Turns.md` — проверки и приёмка.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень файлов.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — исследование и выводы.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — контракты и запуск тестов.

## M4-A. Команды мировой карты

Фактические изменения относительно корня проекта.

- `tests/src/com/unciv/testing/characterization/scenario/WorldMovementTest.kt` — сравнение шагов и недоступные цели.
- `tests/src/com/unciv/testing/story/StoryMovementTest.kt` — загрузка во время выбора и защита от повторного ответа.
- `tests/src/com/unciv/testing/story/StoryBattleEventsTest.kt` — загрузка после решения до продолжения атаки.
- `docs/refactor/ScenarioEngine/Plan/STEP_03_Turns.md` — приёмка M3-B.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — статусы M3-B и M4-A.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — границы характеристизации.
- `docs/refactor/ScenarioEngine/Plan/STEP_04_WorldCommands.md` — проверки и результаты.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — вызовы игрока и ИИ.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — маршрут выполнения и запуск тестов.

## M4-B. Исполнение команд мировой карты

- `core/src/com/unciv/pure/application/scenario/WorldCommands.kt` — команды, проверка и координация.
- `core/src/com/unciv/pure/application/scenario/TurnSession.kt` — активная фаза для назначенного маршрута.
- `core/src/com/unciv/logic/GameInfo.kt` — история команд, копирование и защита от вложенного вызова.
- `core/src/com/unciv/logic/WorldCommandAdapter.kt` — исполнение над миром и единое посещение.
- `core/src/com/unciv/logic/map/UnitMovementAlgorithms.kt` — приближение, точный шаг и обработка прибытия.
- `core/src/com/unciv/logic/automation/unit/UnitAutomation.kt` — выбранные шаги ИИ.
- `core/src/com/unciv/logic/automation/unit/SpecificUnitAutomation.kt` — перемещение специальных юнитов.
- `core/src/com/unciv/logic/automation/unit/BattleHelper.kt` — выход на выбранную позицию.
- `core/src/com/unciv/ui/worldscreen/WorldMapHolder.kt` — применение подготовленного шага.
- `core/src/com/unciv/ui/worldscreen/MovementRequests.kt` — отмена устаревшего предпросмотра.
- `core/src/com/unciv/ui/story/StoryPresentation.kt` — передача ответа и восстановление ожидания.
- `tests/src/com/unciv/testing/pure/application/scenario/WorldCommandsTest.kt` — проверки чистого исполнителя.
- `tests/src/com/unciv/testing/characterization/scenario/WorldMovementTest.kt` — маршруты, посещения, повтор и сохранения.
- `tests/src/com/unciv/testing/story/StoryMovementTest.kt` — восстановление принятого ответа.
- `tests/src/com/unciv/testing/story/StoryBattleEventsTest.kt` — продолжение и отмена атаки.
- `tests/src/com/unciv/testing/worldscreen/MovementRequestsTest.kt` — смена цели и отмена расчёта.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — границы M4-B.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — приёмка M4-A и результат M4-B.
- `docs/refactor/ScenarioEngine/Plan/STEP_04_WorldCommands.md` — проверки и приёмка.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — исследование и выводы.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — исполнитель и запуск проверок.

## M5-A. Характеристизация столкновений

Фактические пути относительно корня проекта.

- `tests/src/com/unciv/testing/characterization/scenario/WorldBattleTest.kt` — проверка границы мировой карты и тактического боя.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — общий порядок приёмки и прогон двух ИИ.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — приёмка M4-B и статусы M5.
- `docs/refactor/ScenarioEngine/Plan/STEP_04_WorldCommands.md` — подтверждение M4-B.
- `docs/refactor/ScenarioEngine/Plan/STEP_05_Battles.md` — наблюдаемое поведение и критерии переноса.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — точки входа, расчёт исхода и совместимость.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — путь запуска проверок.

## M5-B. Общий тактический бой

Пути относительно корня проекта.

- `core/src/com/unciv/ai/AIBattlePolicy.kt` — выбор разрешённой команды ИИ.
- `tests/src/com/unciv/testing/characterization/scenario/BattleApproachTest.kt` — свободный обход, пропуск и согласованность позиции.
- `core/src/com/unciv/pure/application/scenario/WorldBattleLifecycle.kt` — однократная оплата и применение завершённого боя.
- `tests/src/com/unciv/testing/pure/application/scenario/WorldBattleLifecycleTest.kt` — повторные вызовы, порядок, победа, взаимное уничтожение и техническая остановка.
- `core/src/com/unciv/logic/battle/WorldBattleSession.kt` — подготовка поля и связь с армиями партии.
- `core/src/com/unciv/logic/battle/NeutralCityBattleSession.kt` — сохранение контракта нейтрального гарнизона.
- `core/src/com/unciv/logic/battle/Battle.kt` — запуск боя на карте.
- `core/src/com/unciv/logic/battle/BattleWorldOutcomeHandler.kt` — применение результата к участникам.
- `core/src/com/unciv/ui/battlescreen/BattleScreen.kt` — общая сессия для игрока и ИИ.
- `tests/src/com/unciv/testing/characterization/scenario/WorldBattleTest.kt` — проверка нового контракта дуэли на карте.
- `core/src/com/unciv/logic/battle/WorldBattleThreat.kt` — снимки живых армий для ИИ и предварительной оценки.
- `core/src/com/unciv/logic/automation/unit/BattleHelper.kt` — выбор доступной цели и клетки подхода.
- `core/src/com/unciv/logic/automation/unit/UnitAutomation.kt` — подход к противнику и исключение обстрелов городом.
- `core/src/com/unciv/logic/automation/civilization/NextTurnAutomation.kt` — стратегическая оценка и исключение обстрелов.
- `core/src/com/unciv/ui/worldscreen/bottombar/BattleTable.kt` — единая оценка армий и проверка перед нажатием.
- `core/src/com/unciv/ui/worldscreen/WorldMapHolder.kt` — выбор клетки и подсветка доступных подходов.
- `core/src/com/unciv/logic/battle/CityCombatant.kt` — город как защищаемая цель.
- `core/src/com/unciv/logic/city/CityInfo.kt` — исключение команды обстрела.
- `core/src/com/unciv/logic/GameInfo.kt` — уведомления о видимых противниках без предложения обстрела.
- `core/src/com/unciv/logic/WorldCommandAdapter.kt` — проверка доступности каждого шага.
- `core/src/com/unciv/logic/automation/unit/SpecificUnitAutomation.kt` — удаление специальных боевых действий ИИ.
- `core/src/com/unciv/logic/battle/BattleDamage.kt` — удалён прежний расчёт урона на карте.
- `core/src/com/unciv/logic/battle/CombatAction.kt` — сохранён контекст условий правил.
- `core/src/com/unciv/logic/battle/GreatGeneralImplementation.kt` — удалён расчёт бонуса старой формулы.
- `core/src/com/unciv/logic/map/MapUnit.kt` — сброс устаревших режимов при восстановлении.
- `core/src/com/unciv/logic/map/UnitMovementAlgorithms.kt` — движение по доступному маршруту и события на пройденных клетках.
- `core/src/com/unciv/logic/story/StoryBattleEvents.kt` — повторный допуск отложенной атаки.
- `core/src/com/unciv/models/ruleset/unique/UniqueParameterType.kt` — уточнение назначения прежних параметров.
- `core/src/com/unciv/ui/worldscreen/bottombar/BattleThreatPreview.kt` — вывод оценки и численности живых отрядов.
- `core/src/com/unciv/ui/worldscreen/bottombar/StandaloneBattleThreatPreview.kt` — оценка демонстрационных армий.
- `core/src/com/unciv/ui/worldscreen/unit/UnitActions.kt` — удаление специальных действий из меню.
- `core/src/com/unciv/ui/worldscreen/unit/UnitTable.kt` — выбор юнита без блокировки прежним режимом.
- `tests/src/com/unciv/testing/city/NeutralCityTargetTest.kt` — проверка видимости при явном списке целей.
- `tests/src/com/unciv/uniques/TriggeredUniquesTests.kt` — проверка временной политики без графического запуска.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — порядок переноса.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — статус M5-B.
- `docs/refactor/ScenarioEngine/Plan/STEP_05_Battles.md` — решения и проверки.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — условия выбора и исполнения команды.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — запуск и завершение боя.

## M6-A. Исходное поведение симуляции

- `tests/src/com/unciv/testing/characterization/scenario/SimulationFlowTest.kt` — победитель, ограничение раундов, повторный расчёт статистики и малая партия ИИ.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — порядок проверки симуляции.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — коммит M5-B и состояние M6-A.
- `docs/refactor/ScenarioEngine/Plan/STEP_06_Simulation.md` — результаты исходных прогонов.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — путь запуска, случайность и отчёт.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — проверки симуляции.

## M6-B. Автоматическая партия и повтор решений

Файлы реализации и проверок от `d771c5bb4` до `435a9692e` и документация этапа.

- `core/src/com/unciv/pure/application/scenario/WorldCommands.kt` — проверка команды основания.
- `core/src/com/unciv/logic/WorldCommandAdapter.kt` — связь команды с текущим основателем и клеткой.
- `core/src/com/unciv/logic/city/CityFounding.kt` — общие условия доступности и игровые эффекты.
- `core/src/com/unciv/ui/worldscreen/unit/UnitActions.kt` — обучение, подтверждение и обновление экрана.
- `core/src/com/unciv/logic/automation/unit/SpecificUnitAutomation.kt` — основание без графического ввода.
- `core/src/com/unciv/logic/automation/civilization/NextTurnAutomation.kt` — решение о первой столице.
- `tests/src/com/unciv/testing/characterization/scenario/SimulationFlowTest.kt` — развитие обеих сторон на сгенерированной карте.
- `tests/src/com/unciv/testing/pure/application/scenario/WorldCommandsTest.kt` — повтор и отклонение устаревшего действия.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — порядок переноса.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — коммит M6-A и состояние M6-B.
- `docs/refactor/ScenarioEngine/Plan/STEP_06_Simulation.md` — условия проверки и результаты.
- `docs/refactor/ScenarioEngine/Plan/files.md` — перечень изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — правила основания и источники решений.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — запуск и воспроизведение партии.

- `core/src/com/unciv/logic/GameInfo.kt` — Состояние генератора решений, бюджет и журнал текущего прогона.
- `core/src/com/unciv/logic/GameStarter.kt` — Воспроизводимый выбор стартовых позиций.
- `core/src/com/unciv/logic/automation/Automation.kt` — Выбор действий с генератором партии.
- `core/src/com/unciv/logic/automation/civilization/ReligionAutomation.kt` — Покупки за веру через общую операцию.
- `core/src/com/unciv/logic/automation/unit/UnitAutomation.kt` — Воспроизводимые решения юнитов.
- `core/src/com/unciv/logic/battle/WorldBattleSession.kt` — Регистрация исхода и потерь тактического столкновения.
- `core/src/com/unciv/logic/city/CityConstructions.kt` — Проверка цены, запаса, очереди и клетки до покупки.
- `core/src/com/unciv/logic/city/CityInfo.kt` — Воспроизводимые решения города.
- `core/src/com/unciv/logic/civilization/CivilizationInfo.kt` — Изоляция автоматической партии от открытого интерфейса.
- `core/src/com/unciv/logic/civilization/PolicyManager.kt` — Стабильный порядок вариантов политик.
- `core/src/com/unciv/logic/map/TileMap.kt` — Стабильная обработка континентов.
- `core/src/com/unciv/logic/map/mapgenerator/MapGenerator.kt` — Передача генератора карты.
- `core/src/com/unciv/logic/map/mapgenerator/MapRegions.kt` — Региональное распределение по seed и порядок обхода клеток.
- `core/src/com/unciv/logic/map/mapgenerator/TerrainGenerationAdapter.kt` — Стабильное применение правил растительности.
- `core/src/com/unciv/logic/map/mapgenerator/TerrainRuleSnapshotAdapter.kt` — Порядок правил генерации растительности.
- `core/src/com/unciv/logic/trade/TradeLogic.kt` — Дипломатические операции в контексте исполняемой партии.
- `core/src/com/unciv/models/simulation/Simulation.kt` — Последовательная серия, длительность, победы и причины остановки.
- `core/src/com/unciv/models/simulation/SimulationRunner.kt` — Запуск партии и проверка повтора журнала.
- `core/src/com/unciv/models/simulation/SimulationSetup.kt` — Параметры сгенерированной карты для двух ИИ.
- `core/src/com/unciv/models/simulation/SimulationStep.kt` — Результат отдельной партии и её журнал.
- `core/src/com/unciv/pure/application/scenario/SimulationBattle.kt` — Значения исхода столкновения и потерь.
- `core/src/com/unciv/pure/application/scenario/SimulationBudget.kt` — Ограничения команд и последовательных отказов.
- `core/src/com/unciv/pure/application/scenario/SimulationJournal.kt` — Запись решений, попыток покупки, событий и результата.
- `core/src/com/unciv/pure/application/scenario/TurnSession.kt` — Контроль остановок на границах фаз.
- `core/src/com/unciv/pure/domain/scenario/ScenarioRandom.kt` — Воспроизводимый генератор с сохраняемой позицией.
- `core/src/com/unciv/ui/cityscreen/CityConstructionsTable.kt` — Фиксация цены, позиции очереди и клетки до подтверждения.
- `desktop/src/com/unciv/app/desktop/ConsoleLauncher.kt` — Параметры безграфической серии.
- `tests/src/com/unciv/testing/city/CityFoundingActionTest.kt` — Повтор команды основания и порядок уведомлений.
- `tests/src/com/unciv/testing/city/CityPurchaseTest.kt` — Цена, отказ и повтор покупки в настоящем городе.
- `tests/src/com/unciv/testing/mapgeneration/TerrainGenerationCharacterizationTest.kt` — Повторяемость растительности на сгенерированной карте.
- `tests/src/com/unciv/testing/pure/application/scenario/SimulationJournalTest.kt` — Сравнение журналов и отклонённые покупки.
- `tests/src/com/unciv/testing/pure/domain/scenario/ScenarioRandomTest.kt` — Повтор последовательности и восстановление позиции.

- `core/src/com/unciv/logic/automation/city/ConstructionAutomation.kt` — передача выбора в общий обработчик до уведомления и смены задания.

## Предварительные области следующих фаз

- M3–M4. В `core/src/com/unciv/` проверить `logic/GameStarter.kt`, `logic/GameInfo.kt`, `logic/civilization/CivilizationInfo.kt`, `di/GameModule.kt` и `logic/story/StoryRuntime.kt`. Подготовить компоненты сценария и их тесты после исследования каждого контракта.
- M6–M7. Проверить `core/src/com/unciv/models/simulation/Simulation.kt` и `core/src/com/unciv/logic/multiplayer/OnlineMultiplayer.kt`. Предполагаемые новые модули — `scenario-protocol/` и `scenario-server/`.

## M7-A. Характеристические проверки сети

- `tests/src/com/unciv/testing/characterization/scenario/NetworkFlowTest.kt` — шесть проверок файловой передачи, актуальности копии, восстановления и видимости.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md` — границы проверки старого транспорта.
- `docs/refactor/ScenarioEngine/Plan/STEPS.md` — состояние M7-A.
- `docs/refactor/ScenarioEngine/Plan/STEP_07_Network.md` — сценарии и результаты.
- `docs/refactor/ScenarioEngine/Plan/files.md` — состав изменений.
- `docs/refactor/ScenarioEngine/Research/RESEARCH.md` — сопоставление файлового режима и тактической сессии.
- `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — запуск сетевых проверок и ограничения.

## M7-B. Предварительный состав серверной сессии

- `settings.gradle.kts` — регистрация модулей сценария.
- `scenario-protocol/build.gradle.kts` — независимый модуль значений протокола.
- `scenario-protocol/src/main/kotlin/com/unciv/scenario/protocol/ScenarioProtocol.kt` — сообщения и версия контракта.
- `core/build.gradle.kts` и `tests/build.gradle.kts` — зависимости игрового адаптера и тестов.
- `core/src/com/unciv/pure/application/scenario/OrderedScenarioSession.kt` — порядок запросов и восстановление ответа участника.
- `tests/src/com/unciv/testing/pure/application/scenario/OrderedScenarioSessionTest.kt` — повторы, конфликт, права и ревизия.
- `core/src/com/unciv/logic/multiplayer/` — адаптер мира, клиент и доступные снимки. Уточнить файлы при подключении.
- `scenario-server/` — комнаты, транспорт и проверки восстановления. Уточнить файлы после проверки границ зависимостей.
- `docs/refactor/ScenarioEngine/Plan/PLAN.md`, `docs/refactor/ScenarioEngine/Plan/STEPS.md`, `docs/refactor/ScenarioEngine/Plan/STEP_07_Network.md`, `docs/refactor/ScenarioEngine/Plan/files.md`, `docs/refactor/ScenarioEngine/Research/RESEARCH.md` и `docs/refactor/ScenarioEngine/CODE_GUIDE.md` — контракты, реализация и проверки.

### M7-B. Игровой мир, снимки и вложенная тактика

- `core/src/com/unciv/logic/GameInfo.kt` — передача хода без музыки и временный обработчик боя.
- `core/src/com/unciv/logic/battle/Battle.kt` — общий вход в столкновение после проверки сюжета.
- `core/src/com/unciv/logic/multiplayer/ScenarioGameEngine.kt` — исполнение намерений и передача хода через ИИ.
- `core/src/com/unciv/logic/multiplayer/ScenarioGameSession.kt` — согласованное чтение карты и применение команд комнаты.
- `core/src/com/unciv/logic/multiplayer/ScenarioBattle.kt` — тактические ходы, защитник ИИ и завершение боя.
- `scenario-protocol/src/main/kotlin/com/unciv/scenario/protocol/ScenarioSnapshot.kt` — персональные данные карты и сюжетной сцены.
- `scenario-protocol/src/main/kotlin/com/unciv/scenario/protocol/ScenarioBattleView.kt` — доступное участнику состояние боя.
- `tests/src/com/unciv/testing/characterization/scenario/ScenarioGameEngineTest.kt` — смешанная партия и изоляция сведений.
- `tests/src/com/unciv/testing/characterization/scenario/WorldBattleTest.kt` — повтор действий и однократный исход сетевой дуэли.

### M7-B. Предварительные пути транспорта

- `scenario-protocol/src/main/kotlin/com/unciv/scenario/protocol/ScenarioCodec.kt` — однозначная запись и чтение сообщений.
- `scenario-server/build.gradle.kts` и `scenario-server/src/main/kotlin/com/unciv/scenario/server/ScenarioHttpServer.kt` — серверная граница и разрешение доступа.
- `core/src/com/unciv/infrastructure/scenario/RemoteScenarioClient.kt` — чтение снимка, отправка запроса и восстановление ответа.
- `tests/src/com/unciv/testing/characterization/scenario/ScenarioHttpTest.kt` — проверка транспорта на локальном сервере.
