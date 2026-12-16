# Этапы

[План](PLAN.md) · [Файлы](files.md)

1. Реализованы [условия и экономика](STEP_01_Rules.md).
2. Реализованы [решения ИИ и интерфейс](STEP_02_Consumers.md).

## Проверка

Сборка прошла. В `FastRegressionSuite` прошли 720 проверок. Отдельно успешно выполнены `HappinessRulesTest` (3), `HappinessIntegrationTest` (5), `GlobalUniquesTests` (33) и `ConstructionResourcesIntegrationTest` (8). Числа по наборам не суммируются из-за возможного пересечения.

В режиме `--capture-only` прошли `constructionResourcesRender` и `compactCityScreenRender`. Сравнение изображений с эталонами не проводилось.

Два графических сценария остановились до проверки статистики. В `empireOverviewStatsRender` проверка попадания в кнопку атаки после прокрутки завершилась ошибкой в `WorldHeroInspectionChecks.kt:73`. В `cityScreenRender` поиск карточки строительства вернул пустой список в `CityScreenGoldenChecks.kt:112`. Визуальная проверка этих двух экранов остаётся неполной.
