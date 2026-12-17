# Файлы приключенческой карты

[План](PLAN.md) · [Этапы](STEPS.md)

Пути в каждом разделе даны относительно указанного каталога проекта. Переносов и удалений нет.

## Новые документы в docs/features/AdventureMap/

- `Research/RESEARCH.md` — факты о механиках и результаты проверки предположений.
- `Plan/PLAN.md`, `Plan/STEPS.md`, `Plan/files.md` — контракты, этапы и список файлов.
- `Plan/STEP_01_Roads.md`, `Plan/STEP_02_Guards.md`, `Plan/STEP_03_Game.md`, `Plan/STEP_04_AI.md`, `Plan/STEP_05_Verification.md` — решения и проверки этапов.
- `CODE_GUIDE.md` — путь исполнения и запуск проверок.

## Новые файлы в core/src/com/unciv/

- `pure/domain/mapgeneration/AdventureRoads.kt` — соединение целей на графе суши.
- `pure/domain/mapgeneration/AdventureRewards.kt` — ценность находок и размер группы охраны.
- `pure/application/mapgeneration/PlanAdventureMap.kt` — размещение и проверка связности.
- `logic/map/mapgenerator/AdventureMapAdapter.kt` — снимок и применение плана.
- `logic/automation/AdventureAiAdapter.kt` — видимые цели и исполнение.

## Изменённые файлы в core/src/com/unciv/

- `logic/GameStarter.kt` — подключение к запуску.
- `logic/map/PickupAdapter.kt`, `pure/application/visitable/CollectPickupUseCase.kt` — проверка охраны при сборе.
- `logic/automation/StrategicAiAdapter.kt`, `pure/application/ai/PlanAiTurn.kt` — общий выбор цели.

## Новые тесты в tests/src/com/unciv/testing/

- `pure/domain/mapgeneration/AdventureRoadsTest.kt`, `pure/domain/mapgeneration/AdventureRewardsTest.kt` — правила дорог и наград.
- `pure/application/mapgeneration/PlanAdventureMapTest.kt` — размещение и свободная область.
- `mapgeneration/AdventureMapIntegrationTest.kt` — запуск и сохранение.
- `mapgeneration/AdventureMapSeriesTest.kt` — повторяемость и симуляции.
- `characterization/scenario/AdventureAiTest.kt` — сбор и бой в мире.

## Изменённые тесты в tests/src/com/unciv/testing/

- `pure/application/visitable/CollectPickupUseCaseTest.kt` — отказ под охраной.
- `pure/application/ai/PlanAiTurnTest.kt` — приоритеты и пороги риска.
- `characterization/scenario/ResourcePickupRegressionTest.kt` — события и различие между героем и монстром.
