# Запуск и добавление тестов

[Скилл run-tests](../../../.claude/skills/run-tests/SKILL.md) · [Автоматический поиск](Plan/STEP_06_Discovery.md) · [Покрытие механик](Plan/STEP_05_Coverage.md) · [Этапы](Plan/STEPS.md) · [Файлы](Plan/files.md) · [Результаты и ограничения](Plan/STEP_04_Verification.md) · [Исходное состояние](Research/RESEARCH.md)

## Быстрая регрессия

Для всех быстрых юнит-тестов запустите `com.unciv.testing.suites.FastRegressionSuite`. Для изолированных проверок вне чистого ядра используйте `com.unciv.testing.suites.UnitTestSuite`. В [run-tests](../../../.claude/skills/run-tests/SKILL.md) собраны инструкции для IDE, MaxVibes и Gradle и таблица выбора дополнительных проверок.

[PackageTestSuite](../../../tests/src/com/unciv/testing/suites/PackageTestSuite.kt) при запуске обходит скомпилированные классы Java и Kotlin в заданных пакетах и подпакетах. `FastRegressionSuite` выбирает `com.unciv.testing.pure` и `com.unciv.testing.unit`, `UnitTestSuite` выбирает только второй пакет. Новые классы и методы JUnit 4 попадают в наборы автоматически. При сверке отчёта прошли 593 метода `pure` и 115 методов `unit` без дублей и пропусков.

## Выбор пакета

Пути указаны относительно `tests/src/com/unciv/testing`. Корень оставляем свободным от отдельных классов.

| Пакет | Что в него входит |
| --- | --- |
| `pure.domain.<область>` | Значения, формулы, инварианты и детерминированные генераторы чистого ядра |
| `pure.application.<область>` | Операции ядра с данными и портами в памяти |
| `unit.<область>` | Изолированные проверки вне ядра, например контрольные цифры, граф диалога и кэш видео на байтовых потоках |
| `integration.<область>` | Движок, правила из ресурсов, сериализация, миграции, DI, системные свойства, сеть и файловая система |
| `graphics.render`, `graphics.golden` | Захват и поведение интерфейса, отдельно сравнение с эталонными PNG |
| `graphics.battle`, `graphics.editor`, `graphics.desktop`, `graphics.video` | Реальные экраны, окна, ввод и декодер с графическим контекстом |
| `simulations` | Серии прогонов, процессы, баланс и точки входа экспериментов |
| `manual` | Генерация сохранений, утверждение эталонов и защита ручных операций |
| `suites` | Агрегирующие классы JUnit 4 |

Существующие `city`, `victory`, `story`, `mapgeneration`, `worldscreen` и `characterization.scenario` содержат тематические проверки вне быстрой регрессии. Пакеты `com.unciv.logic`, `com.unciv.integration.maps` и `com.unciv.uniques` также входят в исходники модуля `tests`. `com.unciv.dev` содержит вспомогательный запуск интерфейса. Тесты других модулей запускаются в своих модулях.

## Добавление проверки

1. Выберите пакет по зависимостям, включая конструкторы и `@Before`. Разделите класс, если часть методов требует ресурсов или настоящего приложения. Поиск доверяет объявленному `package` и не анализирует зависимости теста.
2. Для `pure` и `unit` задайте данные, дату и случайность явно. Исключите диск, сеть, реальные часы, запуск графики и глобальный DI. В `pure` используйте только ядро и порты. В `unit` допустимы объекты в памяти, например `Vector2` или подставной плеер без обращения к UI.
3. Поместите общие фикстуры в `pure.fakes`, `unit.support` или `integration.support` по уровню зависимостей. `GdxTestRunner` запускает headless-приложение и относится к интеграциям.
4. Используйте обычный конкретный класс с публичными методами `org.junit.Test` без аргументов и проверки JUnit 4. Регистрировать класс в `FastRegressionSuite` и `UnitTestSuite` не нужно. Имена файлов и суффиксы классов для этих двух наборов значения не имеют.
5. Для отдельного тематического запуска поддерживайте списки `CityTestSuite` и `TerrainGenerationTestSuite`. Общий запуск пропускает агрегаторы и находит тесты напрямую. Сохраняйте суффикс `Suite` для агрегаторов, чтобы обычная задача Gradle исключала их из общего поиска.
6. Запустите изменённый класс и `FastRegressionSuite`. Проверьте присутствие новых методов в отчёте. CI сверяет наличие обеих групп, отсутствие посторонних классов и повторяющихся пар класса и метода в XML.

## Gradle и CI

Обычный прогон `:tests:test` работает из `android/assets`. Для точечного запуска через `--tests` указывайте полное имя класса. Отдельные запуски из IDE проверены для наборов и графического метода.

[Fast regression](../../../.github/workflows/fast-regression.yml) использует JDK 17 и `:tests:fastRegression` при push в ветку, pull request и ручном запуске. Задача запускает тот же `FastRegressionSuite`. Отчёты расположены в `tests/build/test-results/fastRegression/` и `tests/build/reports/tests/fastRegression/`. Существующий процесс публикации `buildAndDeploy.yml` не менялся. В этой работе проверены сборка и JUnit через IDE. Отдельный запуск новой задачи и выполнение workflow на GitHub не подтверждены.

## Графика и ручные операции

`:tests:graphicsTest` требует рабочего OpenGL и запускает графические классы последовательно в отдельных JVM. [Правила работы со снимками](../../../tests/golden/README.md).

Для ручной записи запустите конкретный метод через прямую конфигурацию JUnit с параметром JVM `-Dunciv.manual=полное.ИмяКласса#метод`. Удалите параметр из конфигурации после запуска. Например, `com.unciv.testing.manual.city.NeutralCityManualSaveTest#prepareLoadableSaveWithEmptyAndDefendedNeutralCities` перезаписывает `tests/resources/manual/neutral-cities.json`. `com.unciv.testing.simulations.arena.ArenaRealBattleTest#peasantArcherCalibration` записывает отчёт в `tests/balance-results`. Без точного совпадения защищённый метод пропускается. Для эталонов предусмотрен отдельный параметр `golden.updateMethod`.

Точки входа `:tests:runBattleBalance`, `:tests:runBattleBalanceCli` и `:tests:runTerrainExperimentCli` сохранены. Они запускаются явно. Не включайте генераторы в быстрые наборы.
