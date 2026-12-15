# Файлы стратегического ИИ

[План](PLAN.md) · [Этапы](STEPS.md) · [Запуск](../CODE_GUIDE.md) · [Исследование](../Research/RESEARCH.md)

## Ядро в `core/src/com/unciv/pure/`

- `domain/city/CityFoundingRules.kt` — требование деревни.
- `domain/ai/AiPlayStyle.kt`, `domain/ai/ArmyBudget.kt`, `domain/ai/CampaignPolicy.kt` — веса, бюджет и поход.
- `application/ai/PlanAiTurn.kt`, `application/ai/AiMatchReport.kt` — ранжирование целей и статистика партии.
- `application/ai/SelectAiStyle.kt` — выбор стандартной стратегии по роли участника.
- `application/scenario/MapObservation.kt` — новая политика доступности полного обзора.

## Игровые адаптеры в `core/src/com/unciv/logic/`

- `GameStarter.kt`, `city/CityFounding.kt`, `automation/unit/SpecificUnitAutomation.kt` — подготовка старта и основание.
- `GameInfo.kt`, `civilization/CivilizationInfo.kt`, `civilization/VictoryManager.kt` — назначения профилей, отчёт, роспуски и захваты.
- `automation/AiStrategy.kt` — связь игровых участников с выбором профиля.
- `automation/StrategicAiAdapter.kt`, `automation/AiRecruitment.kt`, `automation/AiCampaign.kt` — действия армий, найм и поход.
- `automation/civilization/NextTurnAutomation.kt`, `automation/city/ConstructionAutomation.kt` — подключение к ходу и выбор производства.
- `map/MapVisualization.kt` — доступность обзора, совершённых перемещений и атак.

## Настройка и представление в `core/src/com/unciv/`

- `models/metadata/GameParameters.kt` — сохранение и копирование настройки.
- `ui/newgamescreen/GameOptionsTable.kt` — галочка локальной партии.
- `ui/worldscreen/WorldScreen.kt`, `ui/worldscreen/WorldMapHolder.kt` — общее решение об обзоре и обновление групп клеток.
- `ui/tilegroups/TileGroup.kt`, `ui/tilegroups/WorldTileGroup.kt` — актуальные улучшения и подписи городов.
- `ui/tilegroups/TileGroupIcons.kt` — запасной значок армии при отсутствии пиксельной фигурки.
- `ui/worldscreen/minimap/Minimap.kt` — полная миникарта.
- `ui/worldscreen/bottombar/TileInfoTable.kt`, `ui/worldscreen/WorldLandCard.kt` — актуальная карточка клетки в обоих оформлениях.

## Проверки в `tests/src/com/unciv/testing/`

- `pure/CityTestSuite.kt`, `pure/domain/city/CityFoundingRulesTest.kt`, `city/CityFoundingAvailabilityTest.kt` — общее правило основания.
- `pure/domain/ai/ArmyBudgetTest.kt`, `pure/domain/ai/CampaignPolicyTest.kt` — бюджет и условия похода.
- `pure/application/ai/PlanAiTurnTest.kt`, `pure/application/ai/AiMatchReportTest.kt`, `pure/application/ai/SelectAiStyleTest.kt` — цели, события и профили.
- `characterization/scenario/Campaign13SimulationTest.kt` — обе расстановки и запись сводок.
- `characterization/scenario/DefaultAiOpponentTest.kt` — развитие в партии с человеком.
- `characterization/scenario/SimulationFlowTest.kt` — повтор решений, досрочная победа и полный журнал до лимита.
- `pure/application/scenario/MapObservationTest.kt` — новые тесты политики обзора.
- `characterization/scenario/MapObservationIntegrationTest.kt` — новые проверки сохранения, видимости и воспроизводимости решений ИИ.
- Существующие регрессионные проверки — `city/CityFoundingActionTest.kt`, `victory/CaptureCityIntegrationTest.kt`, `characterization/scenario/WorldBattleTest.kt`, `city/NeutralCityTileMarkupTest.kt`.

## Документация в `docs/features/StrategicAI/`

`Research/RESEARCH.md` сохраняет исходные измерения до изменений. `CODE_GUIDE.md` описывает текущий запуск. В `Plan/` находятся `PLAN.md`, `STEPS.md`, `files.md`, `STEP_01_Baseline.md`, `STEP_02_Profiles.md`, `STEP_03_Development.md`, `STEP_04_Campaign.md`, `STEP_05_Comparison.md`, `STEP_06_DefaultStrategy.md` и `STEP_07_MapVisibility.md`.

На этапе 07 добавлен документ `Plan/STEP_07_MapVisibility.md`, обновлены `Plan/PLAN.md`, `Plan/STEPS.md`, `Plan/files.md` и `CODE_GUIDE.md`. Переносов и удалений файлов для обзора карты нет.
