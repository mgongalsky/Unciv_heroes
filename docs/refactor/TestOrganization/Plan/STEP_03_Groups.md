# 03. Интеграции, графика и инструменты

[Этапы](STEPS.md) · [Файлы](files.md) · [Проверки](STEP_04_Verification.md)

Корень `tests/src/com/unciv/testing` пуст. Все объявления пакетов совпадают с каталогами. В `integration.support` перемещён `GdxTestRunner.java`, исправлены 12 импортов. При инициализации заглушки GL20 возникал `ExceptionInInitializerError` в Mockito CGLIB. Заглушка теперь использует Java Proxy. Повторно прошли три проверки уроков и `UniqueErrorTests`.

## Графика

| Файл относительно `testing` | Методов | Назначение |
| --- | ---: | --- |
| `graphics/golden/UiGoldenTest.kt` | 20 | Сравнение с платформенными PNG |
| `graphics/render/UiRenderTest.kt` | 32 | Захват, поведение интерфейса и повторяемость |
| `manual/golden/UiGoldenUpdateTest.kt` | 19 | Явное обновление одобренных эталонов |

Сохранены все 52 исходных метода проверки и отдельно 19 методов обновления. `@Before` проверяет точное совпадение имени метода с `golden.updateMethod`. Для `arena`, `networkBattle` и `storyEditors` требуется просмотр каждого кадра группы. Задача `desktop:goldenUpdate` работает независимо от этой защиты. [Инструкция](../../../../tests/golden/README.md).

На Windows 11 прошли `cityEditorRender` и `repeatedLegacyBackgroundRender`. Размеры и пиксели трёх последовательных снимков `battle-troops` совпали между собой. Сравнение с эталоном выявило 29 170 отличающихся пикселей из 1 024 000 (2,85 %) в пределах от (386, 27) до (882, 782). Причина не установлена. Для `city-editor` отсутствует эталон. Изображения не утверждались и не заменялись.

Прошли отдельные проверки `BattleClipboardTest`, `BattleScreenThreadingTest`, `WorldBattleScreenTest`, `MapEditorFileLoadTest`, `ScenarioCityEditorRenderTest`, `ScenarioStoryEditorRenderTest`, `StoryVideoPlaybackTest` и `CitySandboxInteractionTest`. Локальный `DesktopFullscreenTest.kt` перемещён в `graphics.desktop` и остался вне Git.

## Ручные операции

`manual.support.ManualRunRule` проверяет `unciv.manual` до выполнения `@Before`. Точное имя включает класс и метод. Все пять проверок правила в `integration.support.ManualRunRuleTest` прошли без записи файлов.

В `simulations.arena.ArenaRealBattleTest` защищены `peasantArcherBalanceDiagnostic`, `peasantArcherCalibration` и `peasantArcherTierWinRates`. Они проводят 300, 560 и 800 симуляций соответственно и пишут отчёты. Семь остальных методов доступны без параметра. Проверка `retryCreatesIndependentFullStrengthTroops` прошла. Пакет `simulations` также содержит CLI и проверки процессов.

На уровне класса защищены `BattleRecruitmentPricingExperimentTest`, `BattleRepricingSevenStacksTest`, `BattleRepricingValidationTest`, `BattleSimulationSimTest` и `manual.city.NeutralCityManualSaveTest`. Генераторы отчётов и сохранений в ходе проверки не запускались.
