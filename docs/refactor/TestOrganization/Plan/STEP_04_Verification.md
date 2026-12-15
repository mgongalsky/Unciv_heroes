# 04. Запуск и приёмка

[Этапы](STEPS.md) · [Путеводитель](../CODE_GUIDE.md) · [Графика и ручные операции](STEP_03_Groups.md)

## Состав исходников

В HEAD найдено 377 исходников Java и Kotlin и 1 639 объявлений тестовых методов. В рабочем дереве — 391 исходник и 1 645 объявлений. При сравнении имён с учётом повторов восемь различий сводятся к замене тире дефисом. Шесть дополнительных методов составляют пять проверок `ManualRunRule` и существовавший локально `restoresWindowAfterFullscreen`. Первоначальные 1 643 текстовых совпадения с `@Test` включали строки вне действующих объявлений. Подсчёт исходников не означает выполнения всех методов.

Проверены соответствие пакетов каталогам, отсутствие классов в корне `testing`, ссылки на перенесённый раннер и состав быстрого набора. `git diff HEAD --check` для проверенных исходников, Gradle и workflow прошёл. В `core/src` изменений нет.

## Результаты IDE

| Проверка | Результат | Время |
| --- | --- | ---: |
| BUILD | Прошла | 7 с |
| `FastRegressionSuite` | 703 из 703 | 30 с |
| `UnitTestSuite` | 113 из 113 | 14 с |
| `CityTestSuite` | 66 из 66 | 14 с |
| `TerrainGenerationTestSuite` | 45 из 45 | 16 с |
| `BattleIntegrationSuite` | 202 из 202 | 16 с |
| `VictoryTestSuite` | 22 из 22 | 20 с |
| `VictoryRegressionSuite` | 11 из 11 | 18 с |

Вложенные наборы не суммируются с общей регрессией. Дополнительные результаты приведены в [этапе 02](STEP_02_Fast.md) и [этапе 03](STEP_03_Groups.md).

## Шесть открытых ошибок

- `BasicTests.baseRulesetHasNoBugs` — в Vanilla есть предупреждения о порядке технологий. В Gods & Kings Norwegian Ski Infantry, Carolean и Mehal Sefari улучшаются в себя. Bowman, Slinger и Skirmisher требуют отсутствующую Archery. Есть предупреждения о Small village и порядке технологий.
- `BasicTests.uniqueTypesHaveNoUnknownParameters` — неизвестны `FoodToHeroBonus[1]` и `SkillBonus[1..3]`. В сообщениях JUnit теперь выводятся имена параметров и диагностика обоих наборов правил. В классе прошли 16 из 18 проверок.
- `TranslationTests.translationsFromJSONsCanBeGenerated` — ошибка чтения `CityEvents.json`. В `TranslationFileWriter` нет сопоставления `CityEvents` с массивом `CityEvent`. Для неизвестных имён возвращается класс Companion, который не совпадает с классом генератора при проверке пропуска. В классе прошли 9 из 10 проверок.
- `FreshWaterTests.isAdjacentToFreshWater` — клетка (−1, −1) не получила ожидаемую пресную воду. В карте есть оазис и речные признаки. `TileInfo.isConnectedByRiver` возвращает `false`. Связь этого поведения с первым расхождением не доказана.
- `UiGoldenTest.cityEditor` — отсутствует `tests/golden/baseline/windows-11/city-editor.png`.
- `UiGoldenTest.battleTroops` — стабильный при повторном захвате кадр отличается от эталона на 2,85 % пикселей. Требуется визуальный разбор.

Ожидания этих проверок сохранены. Полный прогон всех групп не выполнялся. Не проверялись ручная запись, полный графический набор и выполнение GitHub Actions.

## Gradle и CI

В `tests/build.gradle.kts` добавлены `fastRegression` и `graphicsTest`. Общий `test` исключает повторный запуск агрегаторов, графику и ручные операции. Первоначальный безусловный фильтр блокировал явный выбор набора. После исправления проверены выбор через IDE трёх разных пакетов наборов и `UiRenderTest#cityEditorRender`.

MaxVibes отклонил имя задачи `:tests:fastRegression` как область `TESTS`. Через JUnit выполнен тот же класс `FastRegressionSuite`. Отдельный запуск Gradle и обработка XML в `.github/workflows/fast-regression.yml` требуют подтверждения в CI. Существующий процесс публикации не менялся.
