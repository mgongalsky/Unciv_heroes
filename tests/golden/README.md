# UI golden tests

The desktop runner uses a hidden GLFW window and requires an OpenGL context. Baselines are platform-specific because drivers and font rasterization can differ.

## Run a check

- Compare pixels with `com.unciv.testing.graphics.golden.UiGoldenTest#cityEditor` or `./gradlew desktop:goldenTest --args="--scenario=city-editor"`.
- Capture and check behavior with `com.unciv.testing.graphics.render.UiRenderTest#cityEditorRender`. A successful capture leaves the baseline unverified.
- Run all desktop golden comparisons with `./gradlew desktop:goldenTest`. The broader `./gradlew :tests:graphicsTest` also runs interactions, window tests and video playback.

Inspect `<scenario>-actual.png` and any `<scenario>-diff.png` in `tests/golden/results/<platform>/`. Compare with `tests/golden/baseline/<platform>/<scenario>.png`. A missing baseline fails verification. Keep generated results out of version control.

## Update approved images

Review the actual frame and any diff first. In a direct JUnit configuration select `com.unciv.testing.manual.golden.UiGoldenUpdateTest#cityEditor` and set `-Dgolden.updateMethod=cityEditor` for that run only. JUnit skips methods without an exact match. The `arena`, `networkBattle` and `storyEditors` methods each update several images.

For one approved scenario Gradle also supports `./gradlew desktop:goldenUpdate --args="--scenario=city-editor"`. The desktop task is independent of the JUnit guard. An unfiltered `desktop:goldenUpdate` rewrites all scenarios. Immediately rerun the matching comparison after an update. Commit only reviewed platform baselines with the intended UI change.

See the [scenario list](../../.claude/skills/ui-golden-tests/SKILL.md) and [test guide](../../docs/refactor/TestOrganization/CODE_GUIDE.md).
