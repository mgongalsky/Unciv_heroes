# ScenarioEngine — путеводитель по текущему коду

[История M1–M7 для обсуждения с языковой моделью](M1_M7_OVERVIEW.md) — самостоятельный разбор решений, игровых примеров и ограничений.

[План](Plan/PLAN.md) · [Этапы](Plan/STEPS.md) · [Исследование](Research/RESEARCH.md) · [Файлы](Plan/files.md)

## Подбор ресурса

Пути ниже относительно `core/src/com/unciv/`. Владельцем мира остаётся `logic/GameInfo.kt`.

1. `logic/map/TileInfo.kt` в `setTerrainTransients` связывает `Visitable` с клеткой и восстанавливает тип. Добыча хранится в `improvement`. Постоянный `resource` клетки не затрагивается.
2. `logic/map/UnitMovementAlgorithms.kt` размещает героя. Сюжет публикует `ObjectVisited` до удаления объекта. `MapUnit.visitPlace` проверяет цивилизацию и наличие объекта. Ветка `Visitability.takeable` в `Visitable.visit` вызывает `PickupAdapter.collect`.
3. `pure/domain/visitable/PickupRules.kt` содержит `PickupKind`, значения награды и правила. `pure/application/visitable/CollectPickupUseCase.kt` получает снимок фактов и функцию выбора индекса города. Отказ возвращает `null`. Пустая награда при успешном решении всё равно означает удаление объекта.
4. `logic/map/PickupAdapter.kt` передаёт индекс из `Random(position.toString().hashCode())` с прежним порядком городов. Результат применяется в текущем вызове без ожидания UI. Адаптер отвечает за уведомления, включая старое расхождение Science, очистку объекта и публикацию `PickupCollected` после изменений.
5. `GameInfo.observePickups` подключает один экран и возвращает закрываемую подписку. Подписчик не сериализуется и не копируется. Без него игрок, автоматические действия и тесты исполняют тот же путь.

## Ввод и показ

`ui/worldscreen/WorldScreen.kt` подключает `PickupPresentation` при показе, отключает при скрытии и освобождении. Каждая подписка имеет собственную `PickupPresentationQueue`. События ставятся в потокобезопасную очередь. Создание и удаление изображений выполняется в потоке интерфейса. Копии клетки на зацикленной карте используют один интервал затухания в одну секунду. При скрытой клетке, отсутствии текстуры или отмене игровой результат сохраняется. `TileGroupIcons` рисует обычный значок.

`WorldMapHolder` передаёт фоновому расчёту одноразовый запрос `MovementRequests`. Его завершение сверяет право движения, идентичность мира, активный экран и снимок героя. `canChangeState` блокирует новые команды на время расчёта и очереди. `canContinueMovement` позволяет уже принятой группе продолжать последовательные расчёты при сохранении права хода. Фоновый расчёт всё ещё читает существующую карту. Полная версионность состояния относится к последующим этапам.

## Проверки через MaxVibes

Запустить BUILD и отдельные TESTS по полным именам классов. Групповой счётчик IDE ранее расходился с числом методов.

- `com.unciv.testing.pure.domain.visitable.PickupRulesTest` — классификация, величины и доступность получателей.
- `com.unciv.testing.pure.application.visitable.CollectPickupUseCaseTest` — отказы, выбор города и результат.
- `com.unciv.testing.worldscreen.PickupPresentationQueueTest` — очередь, отмена и видимость без GL.
- `com.unciv.testing.worldscreen.MovementRequestsTest` — устаревшие ответы и повторный ввод.
- `com.unciv.testing.characterization.scenario.ResourcePickupRegressionTest` — подготовка клеток и повторный вход.
- `com.unciv.testing.characterization.scenario.ResourceCollectionTest` — размеры наград и сообщения, общая фикстура `withResourceMap`.
- `com.unciv.testing.characterization.scenario.ResourceMovementTest` — движение, сюжет, сохранения, события, копия партии и отсутствие глобального запроса UI для добычи.
- `com.unciv.testing.pure.logic.mapunit.MapUnitVisitPlaceTest` — обычные посещения с Koin.
- `com.unciv.testing.story.StoryMovementTest` — сюжетное движение.
- `com.unciv.testing.city.NeutralCityMovementTest` — вход в нейтральный город.

Проверки модели используют тестовый мир. Анимацию в игровом окне и ввод проверяем по [сценарию M1](Plan/STEP_01_Collection.md).

## Запуск и восстановление мира

1. Обе перегрузки `GameStarter.startNewGame` в `logic/GameStarter.kt` создают `GameSessionFactory` на один запуск. Фабрика копирует `GameSetupInfo` и явно сохраняет `mapFile`. В тестах передавайте обработчик `saveSetup`, чтобы исключить запись настроек пользователя. Он получает отдельный снимок после вступлений.
2. `pure/application/scenario/SessionParticipants.kt` связывает слоты с выбранными нациями и определяет активного участника. `GameInfo.setTransients()` восстанавливает нации перед выбором. Сохранённый ход имеет приоритет, затем человек, затем крупный ИИ. Загрузка не запускает выдачу стартовых бонусов.
3. `RulesetCache.getComplexRuleset()` в `models/ruleset/Ruleset.kt` после слияния модов вызывает `BaseUnit.copyForRuleset` для каждого итогового определения. Редактор и `GameInfo.loadRulesetForMap()` получают собственные определения с привязкой к составному набору. Не изменяйте `ruleset` у объектов из общего кэша. Повторное открытие и замену юнита модом проверяет `com.unciv.testing.city.HistoricalCampaignMapTest`. При добавлении новых полей определения проверяйте их перенос. Снабжение регистрируется в `di/GameModule.kt`. Привязанные армии читают определения мира владельца или нейтрального города. В редакторе монстр получает правила клетки. Для автономных объектов остаются зависимости приложения.
4. `pure/domain/scenario/SessionIds.kt` хранит два последних выданных номера. Сопоставляйте числовой ID с конкретной партией. Временный юнит из `BaseUnit.getMapUnit` получает номер при первой регистрации в `MapUnit.assignOwner`. Сюжетные объекты получают номера при применении эффекта. Разделение и пополнение армий используют счётчик мира.
5. Для продолжения расчёта используйте `GameInfo.clone().apply { setTransients() }`. `GameInfo.restoreSessionIds()` учитывает сохранённые границы, юнитов, историю посещений и все активные армии. `ArmyInfo.restoreSlots()` дополняет старые записи после загрузки правил. `UncivFiles.gameInfoFromString` восстанавливает связи и для обычного, и для сжатого JSON.

### Проверки M2-B

В MaxVibes запустите BUILD и отдельные TESTS по полным именам. `CityTestFixture` требует свободного контекста Koin и закрывается через `use`. [Матрица, ограничения и ручная проверка](Plan/STEP_02_Startup.md) включают известный отказ арены.

- `com.unciv.testing.pure.application.scenario.SessionParticipantsTest`, `com.unciv.testing.pure.domain.scenario.SessionIdsTest`, `com.unciv.testing.pure.application.army.SessionArmyIdsTest` — участники и выдача номеров.
- `com.unciv.testing.city.ScenarioGameStarterTest` — реальная карта, смешанный состав, старт без человека, повторное использование запроса и раздельные правила.
- `com.unciv.testing.characterization.scenario.GameIsolationTest` — копирование, оба формата сохранения, история посещений, разделение отрядов и монстр редактора.
- `com.unciv.testing.city.CityGameMigrationTest`, `com.unciv.testing.city.CityGamePersistenceTest`, `com.unciv.testing.story.StoryWorldEffectsTest` — старые слоты, связи и выдача наград.
- `com.unciv.testing.pure.CityTestSuite`, `com.unciv.testing.city.ScenarioPlayerBindingsTest`, `com.unciv.testing.victory.ScenarioVictoryStartupTest` — правила, назначения и сценарные победы.

### Правила поля боя

`logic/battle/Battle.kt` открывает `ui/battlescreen/BattleScreen.kt` через `fromCombatants`. Экран использует `attacker.getCivInfo().gameInfo.ruleSet` для генератора поля и стоимости отрядов. У нейтрального города владелец может отсутствовать. Его поле создаёт `NeutralCityBattleSession` по правилам города. `forArena` и `forTesting` используют `ArenaBattleSetup.ruleset()`.

В MaxVibes запустите отдельно `com.unciv.testing.WorldBattleScreenTest` для боя из партии и `com.unciv.testing.BattleScreenThreadingTest` для автономного боя. Обе проверки требуют Desktop с графическим контекстом. [Повторная приёмка M2-B](Plan/STEP_02_Startup.md) охватывает кнопку атаки и возврат на карту.

### Чтение ранних армий карт

`logic/MapSaver.kt` передаёт JSON карты и превью в `logic/MapFormatMigration.kt`. Для версии 0, в том числе без номера, `migrateLegacyArmies` переносит массив `troops` в `army.slots` до создания `MapUnit`. Порядок и пустые позиции сохраняются. Уже заданная армия имеет приоритет. Характеристики коротких записей восстанавливает `ArmyInfo.restoreSlots` при привязке к правилам редактора или партии. Номер формата остаётся 5.

В MaxVibes запустить `com.unciv.testing.city.HistoricalCampaignMapTest` и `com.unciv.testing.city.ScenarioCityMapFormatTest`. Для `com.unciv.integration.maps.MapCompatibilityTests` нужны местные карты `Campaign01` и `ArmyTest` в каталоге `maps`. [Проверка кампании](Plan/STEP_02_Startup.md).

### Диагностика загрузки редактора

`ui/mapeditor/MapEditorLoadTab.kt` фиксирует файл перед подтверждением, читает его через `MapSaver` в `MapLoader` и передаёт карту в поток интерфейса. Этапы отчёта `Map file`, `Rulesets`, `Map Options` и `Map editor` обозначают чтение, подготовку правил, проверку совместимости и отображение. При исключении пользователь может скопировать контекст и стек из окна ошибки. Отсутствующие моды по-прежнему перечисляются отдельно.

В MaxVibes запустить `com.unciv.testing.MapEditorFileLoadTest` с графическим контекстом Desktop. [Приёмка на локальной карте](Plan/STEP_02_Startup.md).

### M3-B. Передача хода и симуляция

`WorldScreen.nextTurn()` получает `GameInfo.endTurnCommand()` до фонового копирования. На копии `GameInfo.nextTurn(command)` вызывает `GameTurnAdapter` и `pure/application/scenario/TurnSession.kt`. Команда проверяет индекс участника, раунд и фазу. Для обычного вызова без доступного человека после полного обхода возвращается `NO_HUMAN`. `HUMAN` означает передачу человеку, `VICTORY` — остановку на результате, `STORY` — блокировку сюжетом, `STALE` — устаревшую команду.

`GameInfo.simulateUntil(roundLimit)` принимает абсолютный номер раунда. `LIMIT` возвращается до начала следующего участника после обновления нейтральных городов. Состояние хранится в мире. `turnPhase` переносится в копию и JSON. `READY` ожидает начала, `ACTIVE` означает начатый ход, `AFTER_ACTIONS` позволяет завершить ход без повторной автоматизации. Правила чтения старых сохранений описаны в [этапе M3](Plan/STEP_03_Turns.md).

`pure/domain/scenario/TurnEconomy.kt` рассчитывает содержание, целые начисления и число расформирований по долгу. `CivInfoStats` выбирает применимые скидки, `CivilizationInfo` применяет изменения. `Simulation` копирует подготовленный сценарий и заново создаёт генерируемые карты. `SimulationStep` читает результат без повторной проверки победы. Для расчётов без экрана клавиатура проверяется только при запросе `KeyCharAndCode.keyboardAvailable`.

В MaxVibes запустить TESTS для `com.unciv.testing.pure.application.scenario.TurnSessionTest`, `com.unciv.testing.pure.domain.scenario.TurnEconomyTest`, `com.unciv.testing.characterization.scenario.TurnFlowTest` и `com.unciv.testing.city.ScenarioGameStarterTest`. Полный перечень проверок и ограничения приведены в [результатах M3-B](Plan/STEP_03_Turns.md).

### M4-B. Команды мировой карты

`pure/application/scenario/WorldCommands.kt` содержит команды и проверку допуска. `logic/WorldCommandAdapter.kt` связывает их с `GameInfo`. Участник передаётся в `execute` из доверенного контекста. Вызов `movement(hero, target)` создаёт запрос до расчёта маршрута. Для синхронного выполнения использовать `execute(player, command)`, для фонового расчёта — `prepareMove(command)` и затем `PreparedMove.execute(player)` на игровом потоке. Команда сохраняет идентификатор героя, исходную позицию, движение, действие и цель. `ROUTE` сохраняет дальнюю цель, `APPROACH` используется в `headTowards`, `STEP` проверяет выбранную автоматизацией клетку в пределах одного хода.

`WorldMapHolder` проверяет экран, группу и актуальность предпросмотра через `MovementRequests`. Движение одним нажатием и кнопка используют общий путь. `WorldInteraction.visit` обрабатывает прибытие и явное посещение. Сюжет видит объект до его удаления. Выдачу добычи выполняет существующий `PickupAdapter`.

`StoryPresentation` формирует `WorldAction.Answer` для выбора, линейной реплики или ролика. Перед боем запрос передаётся после закрытия окна. Немодальная реплика допускает движение при сохранении номера сцены и её ревизии. После ответа `WorldCommands` проверяет завершение очереди. `StoryBattleEvents.resume` проверяет владельца, героя и цель. Для старого ожидания без реплики доступен `WorldCommandAdapter.resumePending(player)`. Автоматические ответы внутри исходного события обрабатывает `StoryRuntime.drain`.

Размер `GameInfo.worldCommandHistory` задаёт ревизию. Номер следующей команды равен ревизии плюс один. Сохранённый запрос с тем же номером и содержимым возвращает `APPLIED` без повторного эффекта. `STALE` означает несовпадение состояния или повтор номера с другими данными, `FORBIDDEN` — отсутствие прав, `BLOCKED` — временную блокировку, `INVALID` — недопустимое действие. Список копируется вместе с миром и растёт на протяжении партии.

В MaxVibes запустить TESTS для `com.unciv.testing.pure.application.scenario.WorldCommandsTest`, `com.unciv.testing.characterization.scenario.WorldMovementTest`, `com.unciv.testing.worldscreen.MovementRequestsTest`, `com.unciv.testing.story.StoryMovementTest` и `com.unciv.testing.story.StoryBattleEventsTest`. [Регрессия и ручная приёмка](Plan/STEP_04_WorldCommands.md) · [Исследование](Research/RESEARCH.md).

### M5-A. Исходные проверки столкновений

В MaxVibes запустить TESTS для `com.unciv.testing.characterization.scenario.WorldBattleTest`. Проверки дуэли ИИ, взаимного уничтожения и лимита выполняются без графики. `com.unciv.testing.WorldBattleScreenTest` открывает настоящий экран Desktop. `com.unciv.testing.ArenaRealBattleTest` сравнивает самостоятельный бой и игровой адаптер. [Результаты и известные сбои](Plan/STEP_05_Battles.md) · [Границы исполнения](Research/RESEARCH.md).

### M5-B. Бой на мировой карте

Для выбора подхода используйте `BattleHelper.getAttackableEnemies`. Явный перечень клеток ограничивает текущий обзор. `WorldBattleThreat.assess` получает численность живых отрядов, навыки героев и дальность по правилам партии. `BattleTable` показывает этот результат и повторно проверяет выбор перед нажатием. Для пустого нейтрального города действует `NeutralCityEntry.enterThisTurn`.

ИИ вызывает `Battle.moveAndAttack`. Экран разделяет `movePreparingAttack` и `attackPrepared` для звукового сопровождения. В `Battle.attack` допуск проверяется до и после `StoryBattleEvents.beforeAttack`. Атакующий ИИ вызывает `WorldBattleSession.resolveAutomated`, атакующий игрок открывает `BattleScreen`. Обе ветки используют настоящие армии. `runAutomated` выполняет только тактику, для применения исхода нужен `finish`. При обычном автоматическом запуске оба шага уже выполняет `resolveAutomated`.

Экран формирует отчёт до очистки армий и применяет исход до показа окна результата. При досрочном выходе `interrupt` фиксирует потери и расход атаки. Повторно вызывать `manager.finishBattle` или обработчик карты из окна результата нельзя. Самостоятельная арена не применяет последствия к карте. [Результаты проверок](Plan/STEP_05_Battles.md).

### M6-A. Диагностика автоматических партий

`SimulationFlowTest` проверяет сводку и запускает `GameStarter` с генерацией карты без открытого экрана. `CityTestFixture` предоставляет правила и тестовые зависимости войск. Тест отключает `Gdx.input` и восстанавливает его в `finally`. В выводе `M6-A` записаны начальные позиции, причина остановки, номер раунда, число принятых команд и координаты сторон. Позиции копируются по идентификаторам юнитов.

`TurnFlowTest` проверяет приоритет победы и продолжение с сохранённой фазы. `ScenarioGameStarterTest` проверяет независимые копии сценария. [Параметры и результаты](Plan/STEP_06_Simulation.md). Короткий прогон с отключёнными условиями победы проверяет движение и остановку по границе раунда. Прогон с включёнными условиями победы описан в M6-B. Один seed не даёт оценки баланса.

### M6-B. Запуск и повтор партии двух ИИ

`SimulationSetup.twoAi()` готовит карту Tiny Pangaea для Китая и Греции. `Simulation` последовательно запускает партии. Для Desktop предусмотрен `ConsoleLauncher [seed [roundLimit [repetitions]]]` со значениями по умолчанию 42, 100 и 1. Автоматическая интеграционная проверка использует игровой путь симуляции без графического ввода. Отдельный процесс Desktop в этой проверке не запускается.

`SimulationRunner.run` подключает временный журнал к `GameInfo`. `TurnSession` проверяет ограничения на границах фаз, `SimulationBudget` ограничивает команды и последовательные отказы. При остановке внутри фазы автоматизации продолжение начинается с сохранённой границы фазы. `ScenarioRandom` хранит seed и позицию. Копия партии получает независимое состояние генератора.

`WorldCommands` проверяет участника, состояние хода и ревизию. `WorldCommandAdapter` связывает команду с объектами текущего мира. При основании интерфейс запоминает команду до дипломатического подтверждения. Покупка фиксирует цену, город, позицию очереди и выбранную клетку. Отказ сохраняет ревизию, а повтор принятой команды не списывает средства повторно.

`SimulationRunner.replay` повторно исполняет решения ИИ в подготовленной партии и проверяет журнал. `SimulationTrace` в версии 2 сравнивает команды, попытки покупки, решения о производстве, результаты боёв и итог. `CityConstructions.assignAutomatedProduction` сверяет выбор до уведомления и записи в очередь. Вложенный выбор сохраняет номер внешней команды. Случайные идентификаторы партии и города исключаются из сравнения независимых прогонов. В истории игры исходные идентификаторы сохраняются. `WorldBattleSession` фиксирует потери до восстановления армии. Статистика учитывает победы среди завершённых партий и отдельно показывает причины технических остановок.

Для проверки в MaxVibes запустить `com.unciv.testing.pure.domain.scenario.ScenarioRandomTest`, `com.unciv.testing.pure.application.scenario.WorldCommandsTest`, `com.unciv.testing.pure.application.scenario.SimulationJournalTest`, `com.unciv.testing.city.CityPurchaseTest` и `com.unciv.testing.characterization.scenario.SimulationFlowTest`. [Результаты и ограничения](Plan/STEP_06_Simulation.md) · [Файлы](Plan/files.md).

### M7-A. Проверка совместимости сетевого режима

В MaxVibes запустить `com.unciv.testing.characterization.scenario.NetworkFlowTest`, `com.unciv.testing.pure.application.battle.session.OrderedBattleSessionTest` и `com.unciv.battle.server.BattleHttpRecoveryTest`. Первый класс использует временный HTTP-сервер на `127.0.0.1` со свободным портом и хранилищем в памяти. Проверка `OnlineMultiplayer.hasLatestGameState` сразу останавливает фоновый опрос через обработчик жизненного цикла.

`OnlineMultiplayerFiles` передаёт полное сохранение и отдельно заголовок партии. При одинаковом ходе и игроке старый клиент считает копию актуальной. Туман войны ограничивает отображение, но полное сохранение содержит скрытые объекты. [Сценарии и ограничения](Plan/STEP_07_Network.md).

### M7-B. Исполнение команд комнаты

`ScenarioGameSession` владеет подготовленной партией. Адаптер транспорта передаёт ей проверенную сторону или `null` для наблюдателя. `OrderedScenarioSession` хранит последнюю квитанцию каждой стороны. У клиента допускается один незавершённый запрос. Для повтора нужно сохранить номер, ожидаемую ревизию и действие. После более нового запроса старый номер отклоняется. Квитанция не содержит карты.

`ScenarioGameSession.read` собирает снимок под той же блокировкой, что и `submit`. Неисследованные клетки исключены. Под туманом остаются координаты и последнее известное улучшение. Сюжетная сцена показывается адресату. Активный участник боя выбирает вариант из текущего списка по индексу и идентификатору отряда. Внешняя ревизия защищает выбор от устаревшего снимка. Прерывание соединения сохраняет бой в памяти комнаты.

Проверки MaxVibes — `com.unciv.testing.pure.application.scenario.OrderedScenarioSessionTest`, `com.unciv.testing.characterization.scenario.ScenarioGameEngineTest` и `com.unciv.testing.characterization.scenario.WorldBattleTest`. [Порядок реализации и результаты](Plan/STEP_07_Network.md).

### Запуск сценарной комнаты

Запускайте `com.unciv.scenario.server.ScenarioServerMain` с путём классов модуля `scenario-server` и рабочим каталогом `android/assets`. Режим `serve` слушает `127.0.0.1`, по умолчанию порт 8082. Порт 0 позволяет системе выбрать свободный порт. Строка `SCENARIO_READY` сообщает фактический порт.

1. Подготовьте доверенное сохранение в фазе `ACTIVE` на ходу живого человека до завершения партии. Сервер использует локальные правила и моды. Сохранение и файл доступа храните вне репозитория и общедоступных каталогов.
2. В закрытом файле UTF-8 укажите по строке `токен=имя цивилизации` для каждого живого человека. Имя должно точно совпадать с `civName`. Строка `токен=` даёт доступ наблюдателю. Каждый токен создайте отдельно через `ScenarioHttpServer.newToken()` либо закодируйте 32 криптографически случайных байта в Base64 URL без заполнения. Длина составляет 43 символа. Передайте каждому участнику только его токен.
3. Укажите аргументы `serve <путь-к-сохранению> <путь-к-файлу-доступа> 8082`. Для доступа извне используйте защищённый канал, например обратный прокси с TLS. Не передавайте токены открытым HTTP за пределами локального компьютера.
4. В отдельном процессе задайте `SCENARIO_TOKEN` для нужной стороны. Аргументы `client http://127.0.0.1:8082` выводят персональный снимок. Аргументы `client http://127.0.0.1:8082 <путь-к-запросу.json>` отправляют команду и выводят квитанцию. Используйте абсолютные пути к файлам.

Для первой передачи хода при ревизии 0 и отсутствии квитанции используйте такой файл.

```json
{"version":1,"sequence":1,"revision":0,"action":"END_TURN"}
```

Для следующего запроса возьмите `cursor.revision` из показанного снимка и прибавьте единицу к `cursor.lastReply.sequence` своей стороны. При отсутствии квитанции начните с 1. При потере ответа сохраните исходный файл, прочитайте снимок и повторите тот же запрос без изменения полей. После перезапуска сервера загрузится исходное сохранение. Прогресс комнаты не записывается на диск. Для новой комнаты выдайте новые токены и заново прочитайте снимок.

### Ручная приёмка M5–M7

1. На карте начните дуэль соседних героев, завершите её и проверьте потери, расход одной атаки и удаление проигравшего. Отдельно проверьте захват нейтрального города после победы над гарнизоном.
2. Для безграфической проверки запустите `SimulationFlowTest` через IDE. На Tiny с seed 42 Китай и Греция достигли лимита 100 раундов без победителя. Повтор совпал по 105 командам, 37 решениям о производстве и 6 боям. Покупок в этой партии не было. Их покрывает `CityPurchaseTest`.
3. Откройте комнату с двумя людьми и ИИ между ними. Прочитайте снимки обеих сторон и наблюдателя. Передайте ход, закройте клиент и повторите исходный файл тем же токеном. Проверьте неизменность квитанции и ревизии, право хода второго человека и отсутствие карты у наблюдателя.
4. Для существующей файловой партии проверьте загрузку игры и превью обычным клиентом. Новый транспорт доступен через `RemoteScenarioClient` и консоль. Графический файловый клиент автоматически на него не переключается.
