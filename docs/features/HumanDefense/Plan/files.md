# Файлы ручной защиты

[План](PLAN.md) · [Этапы](STEPS.md) · [Путеводитель](../CODE_GUIDE.md)

## Созданные исходники

- `core/src/com/unciv/pure/application/battle/WorldBattleMode.kt` — выбор управления боем.
- `core/src/com/unciv/ui/worldscreen/LocalDefense.kt` — временное подключение защиты, ожидание и отмена.
- `tests/src/com/unciv/testing/pure/application/battle/WorldBattleModeTest.kt` — четыре чистых теста ролей участников.

## Изменённые исходники

- `core/src/com/unciv/logic/GameInfo.kt` — несериализуемый локальный обработчик.
- `core/src/com/unciv/logic/battle/Battle.kt` — маршрутизация столкновения после проверки цели.
- `core/src/com/unciv/ui/worldscreen/WorldScreen.kt` — подключение защиты к копии мира, обработка отмены и изменения размеров.
- `core/src/com/unciv/ui/battlescreen/BattleScreen.kt` — сигнал закрытия и освобождение ожидания.
- `tests/src/com/unciv/testing/characterization/scenario/WorldBattleTest.kt` — интеграционные проверки обеих целей и отмены ожидания.
- `tests/src/com/unciv/testing/WorldBattleScreenTest.kt` — реальный экран Desktop и проверка управляемой стороны.

## Созданная документация

- `docs/features/HumanDefense/Research/RESEARCH.md` — причины автоматического разрешения боя.
- `docs/features/HumanDefense/Plan/PLAN.md` — цель и границы.
- `docs/features/HumanDefense/Plan/STEPS.md` — состояние этапов.
- `docs/features/HumanDefense/Plan/files.md` — перечень изменений.
- `docs/features/HumanDefense/Plan/STEP_01_Routing.md` — политика управления.
- `docs/features/HumanDefense/Plan/STEP_02_Client.md` — подключение и результаты проверок.
- `docs/features/HumanDefense/CODE_GUIDE.md` — путь выполнения и запуск проверок.

Переносов и удалений файлов нет.
