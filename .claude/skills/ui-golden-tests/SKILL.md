---
name: ui-golden-tests
description: Run, diagnose, and update deterministic UI golden screenshot tests in Unciv_heroes. Use when changing Scene2D layout, popups, skins, fonts, sprites, tiles, battle presentation, UI Playground scenarios, or when investigating visual regressions.
---

# UI Golden Tests

The runner creates a hidden LWJGL3 OpenGL context, normally at 1280×800, waits for the scenario screen and captures the framebuffer. Golden verification compares every pixel with a platform-specific baseline.

## Select the narrowest relevant check

Use `com.unciv.testing.graphics.golden.UiGoldenTest#battleTroops` for the battle troops comparison. Substitute the method from the table for other scenarios. A method with multiple scenarios runs the entire row.

| JUnit method | Scenarios |
| --- | --- |
| `battleTroops` | `battle-troops` |
| `battleTurnQueue` | `battle-turn-queue` |
| `battleTroopInfo` | `battle-troop-info` |
| `battleThreatPreview` | `battle-threat-preview` |
| `battleResultAttackerVictory` | `battle-result-attacker-victory` |
| `battleTileHighlights` | `battle-tile-highlights` |
| `splitTroopEmpty` | `split-troop-empty` |
| `splitTroopOccupied` | `split-troop-occupied` |
| `armyTroopInfo` | `army-troop-info` |
| `arena` | `arena-start`, `arena-retry`, `arena-complete` |
| `battleFlanking` | `battle-flanking` |
| `networkBattle` | `network-room`, `network-battle` |
| `armySetupLaptop` | `army-setup-laptop` |
| `cityEditor` | `city-editor` |
| `victoryEditor` | `victory-editor` |
| `terrainPlayground` | `terrain-playground` |
| `terrainParameters` | `terrain-parameters` |
| `storyDialogue` | `story-dialogue` |
| `storyEditors` | `hero-editor`, `story-editor` |
| `citySandbox` | `city-sandbox` |

For changes to skins, fonts, atlases, shared popup layout or rendering infrastructure, run the full `com.unciv.testing.graphics.golden.UiGoldenTest` class. Run it before merging a broad UI change. Gradle supports `./gradlew desktop:goldenTest` and `./gradlew desktop:goldenTest --args="--scenario=battle-troops"`.

## Check rendering and interaction

`com.unciv.testing.graphics.render.UiRenderTest` uses `--capture-only`. Its methods check rendering, layout, interaction or consistency between launches. A successful capture leaves the platform baseline unverified. Run `com.unciv.testing.graphics.render.UiRenderTest#cityEditorRender` for the form and `com.unciv.testing.graphics.golden.UiGoldenTest#cityEditor` for pixel comparison. `repeatedLegacyBackgroundRender` compares three captures of `battle-troops`. Preserve portrait and wide window options when reproducing layout checks.

The city editor uses `openScenarioCityEditorPreview` with a fixed city, slot and garrison and no running game. The split scenarios use the production dialog with 35 Archers and either an empty target or 12 target Archers. The army-info scenario covers the persistent statistics window with OK. The factories are shared with UI Playground. The Army interactions preview uses real slot listeners for selection, Shift-splitting, double-left-click inspection and right-button hold.

The tile-highlights scenario covers both movement shading levels, normal and reinforced control markers, pointer exit, appearance changes during hover and removal of stale markers.

## Diagnose a failure

Review `tests/golden/results/<platform>/<scenario>-actual.png` and, when available, `<scenario>-diff.png` in the same directory. Red pixels mark differences. Compare with `tests/golden/baseline/<platform>/<scenario>.png`. A missing baseline is a verification failure. Check artifact timestamps before interpreting a diff from an earlier run.

Distinguish intended visual changes, regressions, platform font or driver differences and unstable rendering. Report unresolved differences explicitly. Never update a baseline merely to make verification green.

## Update approved baselines

Review and approve every affected image first. For a direct IDE JUnit run select `com.unciv.testing.manual.golden.UiGoldenUpdateTest#cityEditor` and set `-Dgolden.updateMethod=cityEditor` in that run's JVM options. Replace both method names with the same entry from the table. JUnit skips methods without an exact match. Keep this option local to the intentional update run. `armySetupLaptop` has no JUnit update method. The `arena`, `networkBattle` and `storyEditors` methods each write multiple images.

The separate Gradle task `./gradlew desktop:goldenUpdate --args="--scenario=battle-troops"` updates one scenario. Use `./gradlew desktop:goldenUpdate` only when every baseline change has been approved. The JUnit guard does not apply to these tasks.

Immediately rerun the matching verification method after each update and require PASS. Include approved platform PNGs with the UI change. Keep generated results out of version control.

## Add a scenario

Add deterministic setup to `UiGoldenTestRunner`, preferably reusing the public UI Playground factory. Use a stable filename-safe name, fixed inputs, controlled animation and a layout that fits the target window. Avoid network, save and uncontrolled random dependencies.

For a golden scenario add matching methods to `UiGoldenTest` and `UiGoldenUpdateTest` and document the row above. Put capture-only checks in `UiRenderTest`. Inspect the actual image before approving a new baseline and verify it through the narrow method scope.

## Completion checklist

- [ ] The affected UI has a deterministic scenario.
- [ ] The narrowest relevant method ran.
- [ ] Broad shared changes ran the full verification class.
- [ ] Every requested comparison printed PASS.
- [ ] Failed actual and diff images were reviewed when available.
- [ ] Only approved baselines were updated and each was verified immediately afterward.
- [ ] Version control includes approved platform PNGs and excludes generated results.
