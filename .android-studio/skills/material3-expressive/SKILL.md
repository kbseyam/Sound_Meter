---
name: material3-expressive
description: Guidelines for Material 3 Expressive in Jetpack Compose (API 31+ with always-on Dynamic Color). Use whenever creating, styling, or updating any Compose UI, screens, components, buttons, toolbars, loading indicators, themes, colors, typography, shapes, design systems, or animations.
---

# Material 3 Expressive Guidelines (Jetpack Compose)

Apply **Material 3 Expressive** principles when building or updating Jetpack Compose UI without hardcoding library versions, project details, or unverified API names.

## 1. Source-of-Truth & Discovery Order
1. **Official docs / web first (when tools are available):** Check official Android Developers and Material 3 sources (release notes, migration guides, and API references) first to identify what is current, experimental, renamed, deprecated, or promoted to stable.
2. **Project fallback (if offline or web lookup fails):** Inspect `gradle/libs.versions.toml`, Gradle build files, theme setup, and existing imports to verify what is already installed and compiling in the repository.
3. **Anti-hallucination rule:** Never invent composable names, motion specs, or opt-in annotations from memory. If web lookup is unavailable and a symbol is missing or unconfirmed in the project, state the limitation and use the closest verified alternative in the codebase.
4. **Scoped opt-ins:** Restrict any experimental annotations to the smallest possible scope (function or file) where verified symbols require them.

## 2. Theme, Color & Dynamic Adaptation (API 31+)
- Target `minSdk >= 31` (Android 12+) with **Dynamic Color always enabled** for both light and dark modes—do not add `Build.VERSION.SDK_INT` checks, static fallback `lightColorScheme` / `darkColorScheme` palettes, or redundant default color files unless a project explicitly overrides this policy.
- Keep light / dark / system mode switching cleanly tied to the dynamic color schemes.
- Keep theming centralized and token-driven rather than scattering literal color values across screens or components.
- Isolate domain-specific semantic colors (such as status, severity, or alert indicators) in centralized theme tokens or a `CompositionLocal` within the theme package so they remain legible regardless of the user's wallpaper palette.
- Maintain clear contrast, hierarchy, and readability across surfaces and states.

## 3. Motion & Expressive Hierarchy
- Prefer physics-driven, spring-based motion and contextual hierarchy over rigid, uniform transitions for UI chrome, controls, navigation, and state changes.
- Use expressive typography emphasis and shape morphing intentionally to clarify focus and state, not as decoration.
- Keep animations responsive and mindful of frame pacing, especially inside scrolling containers.
- **Real-time data exception:** Avoid spring overshoot or sluggish decorative smoothing on live telemetry, gauges, meters, or continuously streaming plots where timing and measurement accuracy matter.

## 4. Component Selection Discipline
- Prefer the latest verified Material 3 Expressive equivalents—including alpha or experimental components when they exist in the verified dependency set and fit the UX—rather than defaulting to legacy patterns.
- Wrap experimental or rapidly evolving components inside thin, reusable wrappers in a shared components package so future API changes stay isolated to one place.
- Do not sacrifice accessibility, semantics, or clarity just to force a component where it harms usability.

## 5. Verification
- Confirm the project builds and passes relevant checks/tests for the modified UI layer.
- Explicitly note whether APIs/versions were verified from the web, from local project files, or left unverified as a fallback.
