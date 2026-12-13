# Файлы ScenarioEngine

[План](PLAN.md) · [Этапы](STEPS.md) · [Путеводитель](../CODE_GUIDE.md)

Пути указаны относительно корня проекта. В M1-A добавлены 12 документов и два тестовых класса. Изменений игрового кода, переносов и удалений нет.

## Документы M1-A

| Путь | Назначение |
|---|---|
| `docs/refactor/ScenarioEngine/Research/RESEARCH.md` | Исходные вызовы и границы исследования |
| `docs/refactor/ScenarioEngine/Plan/PLAN.md` | Архитектура, совместимость и критерии |
| `docs/refactor/ScenarioEngine/Plan/STEPS.md` | Статус двух фаз каждого этапа |
| `docs/refactor/ScenarioEngine/Plan/files.md` | Перечень изменений |
| `docs/refactor/ScenarioEngine/Plan/STEP_01_Collection.md` | Подбор, события и результаты проверок |
| `docs/refactor/ScenarioEngine/Plan/STEP_02_Startup.md` | Создание партии |
| `docs/refactor/ScenarioEngine/Plan/STEP_03_Turns.md` | Ходы и ограниченный запуск |
| `docs/refactor/ScenarioEngine/Plan/STEP_04_WorldCommands.md` | Действия мировой карты |
| `docs/refactor/ScenarioEngine/Plan/STEP_05_Battles.md` | Тактическая миграция |
| `docs/refactor/ScenarioEngine/Plan/STEP_06_Simulation.md` | Полные прогоны |
| `docs/refactor/ScenarioEngine/Plan/STEP_07_Network.md` | Серверное исполнение |
| `docs/refactor/ScenarioEngine/CODE_GUIDE.md` | Текущий путь исполнения и проверки |

## Тесты M1-A

- `tests/src/com/unciv/testing/characterization/scenario/ResourceCollectionTest.kt` — проверка наград и отложенного завершения, общая подготовка карты и ресурсов.
- `tests/src/com/unciv/testing/characterization/scenario/ResourceMovementTest.kt` — обычное и сюжетное движение к объекту, в том числе с остановкой до цели.

## Предварительные области следующих фаз

- M1-B. В `core/src/com/unciv/` предполагаются изменения `logic/map/Visitable.kt`, `logic/map/UnitMovementAlgorithms.kt`, `logic/map/TileInfo.kt`, `ui/tilegroups/TileGroupIcons.kt`, `ui/tilegroups/TileGroup.kt`, `ui/worldscreen/WorldScreen.kt`, `ui/worldscreen/WorldMapHolder.kt`. Новые операции и тесты планируются в `pure/application/visitable`, `pure/domain/visitable` и соответствующих пакетах `tests/src/com/unciv/testing/pure/`.
- M2–M4. В `core/src/com/unciv/` проверить `logic/GameStarter.kt`, `logic/GameInfo.kt`, `logic/civilization/CivilizationInfo.kt`, `di/GameModule.kt` и `logic/story/StoryRuntime.kt`. Подготовить компоненты сценария и их тесты после исследования каждого контракта.
- M5. Предварительный кандидат на удаление — `core/src/com/unciv/logic/battle/BattleDamage.kt`. Обязательно повторить USAGES и проверить все использующие классы перед удалением.
- M6–M7. Проверить `core/src/com/unciv/models/simulation/Simulation.kt` и `core/src/com/unciv/logic/multiplayer/OnlineMultiplayer.kt`. Предполагаемые новые модули — `scenario-protocol/` и `scenario-server/`.

Перечень уточняется в начале каждой фазы и сверяется с фактическим diff перед её завершением.
