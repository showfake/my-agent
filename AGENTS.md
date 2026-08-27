# My Agent Project Instructions

## UI Design System

All future UI changes must preserve the current JetBrains IntelliJ IDEA-inspired desktop style. Treat `src/main/resources/com/myagent/myagent/app.css` and `src/main/java/com/myagent/myagent/ui/MainController.java` as the source of truth for the visual system.

### Visual Direction

- Build a quiet, professional desktop IDE-style interface, not a marketing page or decorative app shell.
- Prefer compact density, clear borders, restrained surfaces, and predictable tool-window layout.
- Use low-saturation neutral backgrounds with a single JetBrains-like blue accent.
- Keep both light and dark themes visually equivalent. Any new color must be represented through theme variables in `app.css`.
- Avoid gradients, oversized hero elements, large pill shapes, ornamental decoration, heavy shadows, and one-off colors.

### Layout Rules

- Preserve the current high-level structure:
  - Left sidebar as the primary navigation/tool window.
  - Top page header as a compact toolbar/title area.
  - Main content area as the work surface.
  - Bottom composer for chat input and actions.
- Keep controls aligned on a consistent grid with modest spacing.
- Settings screens should use grouped panels such as `settings-card`, with concise section titles.
- Do not nest decorative cards inside cards. Use cards only for meaningful grouped settings or repeated content.
- Avoid adding explanatory text blocks inside the app unless they are necessary for the workflow.

### Component Rules

- Prefer componentized UI development: extract reusable, stateful, or multi-control UI into small custom components instead of growing large controller methods.
- Reuse existing style classes before adding new ones:
  - `sidebar`, `brand-row`, `nav-button`, `page`, `page-header`
  - `messages-scroll`, `messages`, `message-bubble`
  - `composer`, `composer-actions`, `status-label`
  - `settings-form`, `settings-card`, `setting-row`, `setting-label`
  - `primary-button`, `toolbar-button`
- New buttons should be compact and rectangular with a small radius, matching current `.button` rules.
- Primary actions should use `primary-button`; secondary toolbar actions should use `toolbar-button`.
- Inputs should match the existing text field, password field, combo box, and text area styling.
- Slider or segmented setting controls should keep stable dimensions and custom labels where JavaFX defaults look awkward.

### Icon System

- All UI icons are **self-drawn vector icons** rendered via `SVGPath` inside the centralized factory `src/main/java/com/myagent/myagent/ui/icons/Icons.java`. We no longer depend on Ikonli / Material Design font glyphs (the `ikonli-*` dependencies were removed from `pom.xml`).
- Style contract (IntelliJ IDEA-like UI control icons):
  - 24×24 viewBox, stroke (not fill) style, `stroke-width` 1.75, round caps/joins.
  - **Never hard-code icon color in Java.** Color comes from CSS: `.app-icon` sets the base `-fx-fill` (theme `-app-muted`), and containers flip it on hover/selected (e.g. `.nav-button.selected .app-icon`, `.workspace-directory-row:hover .workspace-project-icon .app-icon`). Because each icon lives inside an `Icons.AppIcon` (a `StackPane`), theme-aware rules must target the inner `.app-icon` SVGPath via a descendant selector (`.container .app-icon`), not the wrapper class directly.
- Add a new icon by: (1) adding a `public static final String NAME = "..."` path constant in `Icons`, and (2) dropping a same-named `NAME.svg` under `src/main/resources/com/myagent/myagent/icons/` (source-of-truth for design review / export). Runtime uses the inlined path data to avoid file IO.
- Consume icons with `Icons.icon(Icons.NAME, size)` (returns an `Icons.AppIcon`). Reusable/animatable icons (e.g. the workspace chevron) keep their rotation state on the `AppIcon` wrapper; sync logic in `WorkspaceTreeView` matches on `instanceof Icons.AppIcon`.

### Code Comments

- Add more helpful comments when changing or adding code, especially around non-obvious business rules, async flows, state transitions, UI wiring, and external integration behavior.
- Prefer concise comments that explain why the code exists or what constraint it protects; avoid comments that merely restate the line of code.
- When touching complex methods with little context, improve nearby comments or extract small helpers with clear names so future maintainers can follow the intent.
- Keep comments current with the implementation. If code behavior changes, update or remove stale comments in the same change.

### CSS Rules

- Add colors as semantic variables under `.theme-light` and `.theme-dark`; do not hard-code colors in component rules unless JavaFX requires it for a specific effect.
- Maintain the current accent family:
  - Light accent: `#3574f0`
  - Dark accent: `#548af7`
- Keep radii around 6-7px for normal controls and grouped panels.
- Keep text at desktop UI scale: default 13px, compact metadata around 11-12px, page title around 15px.
- Make hover, selected, focused, disabled, and dark-mode states explicit for any new interactive component.

### Internationalization

- All visible text must use `I18n` resource keys.
- Update both:
  - `src/main/resources/com/myagent/myagent/messages_zh_CN.properties`
  - `src/main/resources/com/myagent/myagent/messages_en_US.properties`
- Avoid hard-coded Chinese or English UI strings in Java classes except stable product branding such as `My Agent`.

### Verification

- Use the lightest verification that gives useful signal for the actual change. Prefer targeted commands first, then broaden only when risk or failures justify it.
- For Java logic or component changes, run the affected test class with `mvn -Dtest=ClassName test`. Add neighboring tests when a shared contract is touched. Run full `mvn test` only before handoff for broad behavior changes, cross-cutting refactors, dependency/build changes, or when targeted tests cannot cover the risk.
- For CSS-only, i18n-only, Markdown/docs, or small copy changes, do not run Maven tests by default. Instead inspect the changed keys/selectors and, when relevant, compare them against their Java usages with `rg`.
- For UI resource changes that can affect Java compilation or resource loading, run a targeted compile/check such as `mvn -DskipTests test` or one relevant UI test before considering full `mvn test`.
- Run the JavaFX app with `mvn javafx:run` only for substantial visual/layout interaction changes or when the user asks for visual verification. Prefer one focused manual pass over repeated screenshots.
- Screenshots are optional evidence, not the default workflow. Capture the minimum needed to verify the changed surface; check both light and dark themes only when colors, theme variables, layout density, or contrast changed.
- Check that Chinese and English text fit without overlap, especially sidebar labels, buttons, setting rows, and slider labels. For small text-only changes, a resource-key review is enough unless the text is long or appears in a constrained control.
- In final responses, report exactly which verification tier ran and why. If broader verification was intentionally skipped, say so briefly.
