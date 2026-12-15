# Стратегический ИИ в игре

[Исходное исследование](Research/RESEARCH.md) · [План](Plan/PLAN.md) · [Результаты](Plan/STEP_05_Comparison.md) · [Файлы](Plan/files.md)

## Обычная партия

Создать игру с человеком и компьютерным соперником. Крупные цивилизации под управлением компьютера автоматически получают `SCOUT`. Дополнительная настройка не требуется.

`AiStrategy.styleFor` передаёт роль участника в `SelectAiStyle.resolve`. Человек, наблюдатели, варвары и города-государства исключены из назначения. Человек остаётся возможным соперником для дипломатии и походов.

`NextTurnAutomation` подключает принятие решений. `StrategicAiAdapter` собирает цели для `PlanAiTurn`, `AiRecruitment` проверяет найм, `AiCampaign` выполняет подготовку и поход. Движение и основание проходят через `WorldCommandAdapter`. Сражения и смена владельца используют штатные операции.

Общее требование `Small village` применяется при основании города независимо от стратегии и типа участника.

## Наблюдение за соперниками

В параметрах новой локальной игры включить `View entire map`. Галочка располагается под настройкой сетевой игры. Обе раскладки используют `GameOptionsTable`. Для просмотра истории перемещений и атак дополнительно включить отображение перемещений юнитов.

`GameParameters.showEntireMap` хранит выбор в партии и переносит его при копировании настроек. Исходное значение и значение для старых сохранений — `false`. Форма может восстановить выбор из предыдущей настройки игры.

`MapObservation.enabled` проверяет режим партии и роль участника. `MapVisualization.observingMap` передаёт результат представлению. `WorldMapHolder` обновляет группы клеток, `WorldTileGroup` показывает подписи городов, а `TileGroupIcons` добавляет запасной значок армии при отсутствии фигурки. Миникарта и обе карточки клетки используют тот же режим обзора.

Полный обзор не изменяет память разведки, дипломатические контакты, доступность приказов или поведение ИИ. Сетевая игра исключена. Будущие маршруты соперников скрыты. Стрелки отображают уже совершённые действия после обновления мира.

Подробности и ручной сценарий приведены в [этапе 07](Plan/STEP_07_MapVisibility.md).

## Сравнение профилей

`GameInfo.aiStyleOverrides` хранит явные назначения для текущего мира. `GameInfo.aiMatchReport` собирает необязательные события. Отсутствие отчёта не отключает стратегию. Временные назначения и статистика не сериализуются.

В MaxVibes выполнить нативный TESTS для `com.unciv.testing.characterization.scenario.Campaign13SimulationTest`. Обе расстановки запускаются на `android/assets/maps/Campaign01-13`.

Сводки доступны в `tests/build/reports/strategic-ai/Campaign13-EXPAND.txt` и `tests/build/reports/strategic-ai/Campaign13-SCOUT.txt`. Суффикс обозначает профиль Китая. Каждый запуск перезаписывает соответствующий файл.

В итоговой строке `C13` проверять `stop`, `round`, `winner`, `type`, `rivalBattles`, `first` и `counts`. При застое сравнивать `explored`, `noReachableGoal`, `income`, `disband`, `field`, `garrison`, `returnForTroops`, `reinforced` и `advance`. `choices` показывает назначения производства. `captured` включает повторные захваты.

## Проверки

В MaxVibes использовать нативные BUILD и TESTS с конкретным классом.

- `com.unciv.testing.pure.application.ai.SelectAiStyleTest` — назначение профиля и исключённые роли.
- `com.unciv.testing.characterization.scenario.DefaultAiOpponentTest` — развитие компьютера в партии с человеком без отчёта.
- `com.unciv.testing.characterization.scenario.SimulationFlowTest` — обычная симуляция, сохранения и повтор команд.
- `com.unciv.testing.characterization.scenario.Campaign13SimulationTest` — сравнение EXPAND и SCOUT.
- `com.unciv.testing.pure.application.scenario.MapObservationTest` — разрешение полного обзора.
- `com.unciv.testing.characterization.scenario.MapObservationIntegrationTest` — настройки партии, сохранение, игровые знания и одинаковые решения ИИ за 20 раундов.
- `com.unciv.testing.city.NeutralCityTileMarkupTest` — описание клеток нейтрального города.

[Проверки подключения](Plan/STEP_06_DefaultStrategy.md) и автоматические проверки обзора прошли. Ручная визуальная проверка клиента остаётся отдельной. На Campaign01-13 можно выбрать Китай за человека и Грецию за компьютер, включить полный обзор и наблюдать развитие соперника с первого хода.
