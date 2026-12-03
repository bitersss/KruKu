# KruKu — Native Android App (Skeleton)

Real native Android project for KruKu: **Kotlin + Jetpack Compose, Material 3 / Material You**.
This replaces the earlier web prototype as the actual app codebase. It follows
`../BLUEPRINT.md`, especially §9 (UI/UX) and §10 (security).

## Status

- UI skeleton complete with **sample data** (clearly marked in
  `data/sample/SampleData.kt` — representative values only, e.g. 37/100 agents,
  one 60-segment project and one 9-segment project).
- **Backend is NOT wired yet.** Screens depend only on repository interfaces in
  `data/repository/Repositories.kt`; the Cloudflare Worker implementation will
  slot in behind the same interfaces.
- **Not compiled in the authoring environment** — no JDK/Android SDK was
  available there. Verified by structure/XML/syntax inspection only.
  First build on a dev machine: open in Android Studio (it can generate the
  Gradle wrapper) or run `gradle wrapper --gradle-version 8.9` once, then
  `./gradlew assembleDebug`.

## Versions

AGP 8.7.3 · Kotlin 2.0.21 · Compose BOM 2024.12.01 · Navigation Compose 2.8.5 ·
Biometric 1.1.0 · compileSdk/targetSdk 35 · minSdk 26 · Java 17.

## Structure

```
app/src/main/java/id/kruku/app/
├── MainActivity.kt            FragmentActivity (BiometricPrompt host)
├── ui/
│   ├── KruKuApp.kt            NavHost, 5 bottom tabs, approvals bell, lock gate
│   ├── theme/
│   │   ├── Color.kt           Accent + neutrals + FIXED status & role colours
│   │   ├── Type.kt            One type scale (+ stat style for big figures)
│   │   ├── Dimens.kt          8dp grid, 16dp margins, uniform card/row specs
│   │   └── Theme.kt           Light / Dark / Follow System (default: System)
│   ├── components/
│   │   ├── Components.kt      Card, StatusChip, AgentAvatar, InfoTooltipIcon…
│   │   └── InfoBottomSheet.kt Long explanations (QC rejection, errors)
│   └── screens/               Home, MainRoom, SegmentDetail, Agents,
│                              Results, Approvals, Settings, NewProject
├── data/
│   ├── model/Models.kt        Role, Agent, Project, Segment, …
│   ├── repository/            Interfaces + SharedPreferences settings impl
│   └── sample/SampleData.kt   SAMPLE data + fake repositories
└── security/BiometricLock.kt  Lock on app open + inactivity auto-lock only
```

## Blueprint rules implemented

- **Design tokens only**: screens take spacing/radii from `KruKuDimens`,
  colours from `Color.kt`; status colours (grey waiting, yellow/blue working,
  green done/QC-pass, red failed, purple waiting-on-owner) and role colours
  are fixed across themes and always paired with text.
- **Theme**: Light / Dark / Follow System in Settings → Tampilan, default
  Follow System, applied instantly, persisted in SharedPreferences.
- **UI text discipline (§9)**: screens carry labels/status/actions only.
  Short explanations sit behind `InfoTooltipIcon` (tooltip); long ones
  (QC rejection reason, error detail) open `KruKuInfoSheet` — demonstrated
  on the QC-rejected segment 23 in Segment Detail.
- **Dynamic segment map**: tile count is generated from the project's
  duration ÷ segment length (never hardcoded); >120 segments are grouped
  per minute. Tap a tile → Segment Detail (preview, timeline, renderer,
  Render Ulang / Alihkan / Terima Paksa).
- **Biometric (§10)**: `AppLockManager` locks on first open and after the
  configured inactivity interval only — never per screen.
- **Icon**: adaptive icon redraws the chosen segment-grid logo as a vector
  (3×3 rounded tiles + centre play triangle on deep navy); legacy PNG
  mipmaps were generated from the concept art file.

## Next steps

1. First real build in Android Studio; fix any compile findings.
2. Add-agent wizard (3 steps, §5) and agent detail screen.
3. Cloudflare workstream: Worker-backed repositories, patrol/relay.
4. Full script viewer (§7A) and production player for segment previews.
