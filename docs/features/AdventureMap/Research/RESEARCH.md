# Исследование приключенческой карты

[План](../Plan/PLAN.md) · [Файлы](../Plan/files.md) · [Проверки](../Plan/STEP_05_Verification.md)

## Исходные контракты

- `GameSessionFactory.create` отделяет загрузку файла от генерации по `mapParameters.name`. После `addCivStartingUnits` вызывается `prepareStartingVillages`. Здесь известны фактические позиции основателей. Метки старта очищаются позднее.
- `MapGenerator.generateMap` также используется без участников. `spreadAncientRuins` расставляет `Small village`, если разрешены руины и есть эквивалент руин. `CityFounding.isAvailable` требует деревню. Стартовые деревни подготавливает фабрика игры.
- `MountainZoneGenerationAdapter` сохраняет одноклеточные проходы. Соседство задаёт `TileInfo.neighbors`. `RoadStatus.Road` хранится отдельно от улучшения. `TileInfo.setOwnerTransients` пропускает дорогу без владельца.
- `BaseUnit.getMapUnit` создаёт даже обычного героя с `isMonster = true`. У группы монстров редактора задано положительное `amount`. `TileInfo.setUnitTransients` восстанавливает владельца из участников партии. `MapUnit.setTransients` обновляет защиту клетки и соседей. `BarbarianAutomation.automate` не отдаёт приказов. При `noBarbarians` владелец не создаётся.
- `TileInfo.getEnemyProtectors` проверяет войну. `BattleHelper.containsAttackableEnemy` допускает монстра независимо от объявления войны. Для атаки требуется соседняя позиция. Запрет движения на все соседние клетки исключил бы подход для атаки.
- `hasEnemyProtector` применяется в `WorldMapHolder`. Общая цепочка подбора проходит через `WorldInteraction.visit`, `MapUnit.visitPlace`, `Visitable.visit` и `PickupAdapter.collect`. Проверка в `CollectPickupUseCase` закрывает также прямое посещение без интерфейса.
- `PickupRules.reward` выдаёт 5 золота, для еды при наличии города 20 еды и 20 золота, для производства 40 производства при наличии города, для науки 30 при активном исследовании. `Happiness` даёт пустой результат. Строительные материалы добываются отдельно.
- `NextTurnAutomation` сначала пытается основать столицу. `StrategicAiAdapter.act` даёт приоритет `AiCampaign.advance`. `WorldBattleThreat.assess` оценивает видимую армию по живым отрядам, навыкам и дальности. `BattleHelper.getAttackableEnemies` находит позиции атаки.

## Итоги проверки предположений

Проверены генерация, сохранение и восстановление охраны, свободный подбор рядом с обычным героем, запрет подбора рядом с монстром и сбор после боя. Серия карт подтвердила связность и стартовое развитие на выбранных параметрах. Выводы не распространяются автоматически на произвольные моды и размеры. Субъективный баланс и вид карты требуют ручной оценки.
