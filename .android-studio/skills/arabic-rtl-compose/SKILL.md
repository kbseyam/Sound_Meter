---
name: arabic-rtl-compose
description: Guidelines for Arabic localization, RTL (Right-to-Left) layouts, bidirectional (BiDi) text, icon mirroring, accessibility strings, and number/time/countdown formatting in Jetpack Compose (API 31+). Use whenever building or updating UI, strings, clocks, timers, numbers, icons, or layouts that support Arabic or RTL languages.
---

# Arabic, RTL & Numeric Formatting Guidelines (Jetpack Compose)

Follow these rules whenever creating or modifying Compose UI, string resources, or formatted display values to ensure clean Arabic localization and proper RTL behavior.

## 1. Localization & String Resources
- Never hardcode user-facing text or accessibility descriptions (`contentDescription`, state/field descriptions) in Kotlin files; place all strings in `res/values/strings.xml` and Arabic translations in `res/values-ar/strings.xml`.
- Always use numbered format specifiers (`%1$s`, `%2$d`) when a string has multiple placeholders, since Arabic word order often differs from English.
- Use `<plurals>` resources for counted nouns rather than conditional `if (count == 1)` logic—Arabic has six plural categories (`zero`, `one`, `two`, `few`, `many`, `other`).
- Ensure `android:supportsRtl="true"` is set in `AndroidManifest.xml`.

## 2. RTL-Safe Layouts & Alignment
- Always use logical directional APIs (`Start` / `End`) instead of physical ones (`Left` / `Right`):
  - Use `Modifier.padding(start = ..., end = ...)`, `Alignment.CenterStart`, `Arrangement.Start`, and `TextAlign.Start`.
  - Reserve `AbsoluteAlignment` or physical `left`/`right` only when an element must remain physically fixed regardless of language (such as physical gauges or time-axis charts when specified by the project).
- Do not manually reverse `Row` item order for Arabic—Compose flips `Row` automatically when `LocalLayoutDirection` is `LayoutDirection.Rtl`.

## 3. Icons & Directional Assets
- **Mirror directional icons** (back arrows, forward arrows, chevrons, list/text-alignment icons):
  - Use `Icons.AutoMirrored.*` in Compose.
  - Set `android:autoMirrored="true"` on custom XML VectorDrawables that represent direction or navigation flow.
- **Never mirror non-directional or physical-world icons**, such as clocks, compasses, Qibla needles, checkmarks, media playback controls (play/pause/skip), or brand logos.

## 4. Clocks, Countdowns & Numbers (BiDi & Jitter Prevention)
- **Tabular figures (`tnum`):** Apply `fontFeatureSettings = "tnum"` on `TextStyle` for live countdowns, timers, clocks, and dynamically updating numeric readouts so digits keep a fixed width and do not jitter on every update.
- **Prevent BiDi reversal on formatted values:** Wrap timers/countdowns (`01:23:45`), time ranges (`05:12 – 06:30`), signed numbers (`+5`, `-2`), percentages, and coordinates in `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr)` or Unicode BiDi isolates (`\u2066...\u2069`) so colons, hyphens, and signs stay in the correct order inside RTL screens.
- **Consistent numeral formatting:** Format times, dates, and numbers using `java.time.format.DateTimeFormatter` / `NumberFormat` with an explicit `Locale` rather than manual string concatenation (`java.time` is natively available on `minSdk >= 31` without core library desugaring). Keep digit style (Western `0-9` vs. Eastern Arabic `٠-٩`) consistent across the app according to each project's locale/settings policy.

## 5. Mixed Arabic & Latin Text (BiDi)
- When interpolating Latin/LTR text (e.g., city names, units, model numbers, or English terms) inside an Arabic sentence, wrap the embedded value with `BidiFormatter.getInstance().unicodeWrap(...)` (or Unicode isolate characters) so punctuation and neighboring words do not jump out of order.

## 6. Previews & Verification
- Add an Arabic RTL preview alongside the default preview for key screens and components:
  ```kotlin
  @Preview(name = "Arabic RTL", locale = "ar", showBackground = true)
  @Composable
  private fun ScreenPreviewRtl() {
      // Render screen or component with fake/sample state
  }
  ```
- Verify both LTR and RTL previews for clipping, alignment, sign ordering, and icon direction before finishing.
