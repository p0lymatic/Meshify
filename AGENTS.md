# Project guidelines

## Material 3 Expressive (UI)

Every screen, sheet, dialog, and control in Meshify must look and behave unmistakably like Material 3 Expressive (M3E) by default.

- **Theme foundation**: Build all UI inside `MeshifyTheme`, which wraps `MaterialExpressiveTheme` (Jetpack Compose Material 3 `1.5.0`). Do not bypass, replace, or duplicate the theme. If an `m3-expressive` skill or reference doc is available in your environment, consult it when designing or updating UI.
- **Color roles & surfaces**: Always use `MaterialTheme.colorScheme` roles (`primary`, `primaryContainer`, `secondary`, `secondaryContainer`, `tertiary`, `error`, `surface`, `surfaceContainerLowest`–`Highest`, `onSurface`, `onSurfaceVariant`, `outline`, `outlineVariant`). Never hardcode raw hex colors for UI chrome, backgrounds, or text (reserve custom color handling for map tiles/data visuals where theme roles do not apply).
- **Typography**: Use `MaterialTheme.typography` consistently with clear hierarchy (display/headline/title/body/label) and emphasized weights such as `emphasizedHeadline` where primary focus helps scannability. Avoid arbitrary fixed font sizes.
- **Expressive shapes & grouping**: Use `MaterialTheme.shapes` and cohesive container grouping (for example, clipped grouped `ListItem` stacks, rounded cards, tonal badges, floating toolbars, and `ModalBottomSheet`s) instead of flat unstyled rows, raw stock popups, or heavy manual dividers/borders.
- **Native M3E components**: Prefer Jetpack Compose Material 3 Expressive components (`MaterialExpressiveTheme`, expressive wavy/linear/circular progress indicators, floating toolbars, `FloatingActionButton` / extended FABs, `ListItem`, `FilterChip`, `Switch`, `NavigationBar` / `NavigationRail`) over custom reimplementations.
- **Motion**: Drive spatial transitions (layout changes, sheet/screen reveals, tab switches, expand/collapse) with expressive spatial springs from `MaterialTheme.motionScheme` (not stiff linear tweens). Use effects springs for opacity, alpha, and color changes.
- **Accessibility & adaptive polish**:
  - Support dark mode and Android 12+ dynamic color (Monet) everywhere.
  - Keep touch targets at least `48.dp`, preserve readable contrast, and provide meaningful `contentDescription` / semantics (`selectableGroup`, `Role.RadioButton`, etc.) for interactive controls.
  - Adapt navigation and layout cleanly across window sizes (`NavigationBar` on compact screens, `NavigationRail` on wider layouts).
- **Visual density & states**: Keep screens cohesive, visually balanced, and appropriately information-dense (compact previews, scannable two-column detail sheets, clear single primary action per step). Verify changes with realistic data across empty, loading, populated, and error states.

## Git & Atomic Commits

Maintain a clean, uniform, linear git history that is easy to review, bisect, and revert.

- **Atomic commits**: One logical change per commit. Separate unrelated UI, protocol, BLE, firmware, build, and docs edits. Never leave broken intermediate states — squash typo/signature fixups into the commit that introduced them, and include unit tests with the behavior they verify.
- **Commit format**: Use Conventional Commits in English:

  ```text
  <type>(<scope>): <description>
  ```

  Omit `(<scope>)` only for repo-wide changes (for example, `docs: ...` or `chore: ...`).
- **Allowed types**: `feat`, `fix`, `refactor`, `style`, `docs`, `test`, `build`, `chore`.
- **Preferred scopes**: `ui`, `theme`, `nav`, `chat`, `channels`, `contacts`, `settings`, `map`, `setup`, `firmware`, `ble`, `protocol`, `icons`, `readme`, `deps`, `app`.
- **Style rules**:
  - Imperative mood, lowercase description, no trailing period.
  - Keep subjects concise (aim for ≤ 72 characters) and specific to what changed.
  - Match the exact style across every commit in a series; do not mix languages or casual sentence-case descriptions.
- **Examples**:
  - `feat(map): cluster nearby nodes by zoom`
  - `fix(ble): timeout stalled address connections`
  - `refactor(settings): group app and device controls`
  - `style(firmware): align flash option list shape`
  - `docs(readme): add quick start and screenshot gallery`
- **History safety**: Never rewrite published history (already pushed to `origin/main`) or force-push shared branches without explicit user authorization. Do not commit local configuration (`local.properties`), caches, or unrelated working-tree changes.

## Verification

- Before pushing code changes, run `./gradlew :app:testDebugUnitTest` (passing `ANDROID_HOME=<sdk>` if `local.properties` is not present).
- Keep diffs tightly scoped to the task and avoid speculative edits outside requested screens or modules.
