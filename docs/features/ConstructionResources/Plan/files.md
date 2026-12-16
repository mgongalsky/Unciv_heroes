# Перечень файлов

[План](PLAN.md) · [Этапы](STEPS.md)

## Новые файлы реализации и тестов

- `core/src/com/unciv/pure/domain/city/ConstructionResources.kt` — добыча, запас и оплата.
- `tests/src/com/unciv/testing/pure/domain/city/ConstructionResourcesTest.kt` — проверки правил.
- `tests/src/com/unciv/testing/integration/city/ConstructionResourcesIntegrationTest.kt` — игровой ход, копия и сохранения.

## Изменённые файлы

- `core/src/com/unciv/logic/civilization/CivilizationInfo.kt` — сохранённое состояние, прогноз, начисление, оплата и копирование.
- `core/src/com/unciv/ui/worldscreen/WorldScreenTopBar.kt` — индикаторы запаса и прироста.
- `tests/src/com/unciv/testing/pure/CityTestSuite.kt` — регистрация тестов.
- `desktop/src/com/unciv/app/desktop/CityScreenGoldenChecks.kt` — проверка счётчиков на карте.
- `desktop/src/com/unciv/app/desktop/UiGoldenTestRunner.kt` — отдельный сценарий захвата кадра.
- `tests/src/com/unciv/testing/graphics/render/UiRenderTest.kt` — запуск графической проверки из JUnit4.

## Созданная документация

- `docs/features/ConstructionResources/Research/RESEARCH.md` — исследование.
- `docs/features/ConstructionResources/Plan/PLAN.md` — контракты и границы.
- `docs/features/ConstructionResources/Plan/STEPS.md` — порядок и состояние этапов.
- `docs/features/ConstructionResources/Plan/STEP_01_Domain.md` — домен и тесты.
- `docs/features/ConstructionResources/Plan/STEP_02_Game.md` — интеграция.
- `docs/features/ConstructionResources/Plan/STEP_03_UI.md` — интерфейс и приёмка.
- `docs/features/ConstructionResources/Plan/files.md` — перечень изменений.
- `docs/features/ConstructionResources/CODE_GUIDE.md` — путеводитель.
