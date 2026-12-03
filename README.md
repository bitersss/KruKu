# KruKu — Native Android App

Real native Android project for KruKu: **Kotlin + Jetpack Compose, Material 3 / Material You**.
This is the actual app codebase (it replaced the earlier web prototype). It follows
`../BLUEPRINT.md`, especially §9 (UI/UX) and §10 (security).

## Status

- **Live since v0.4.0:** screens run on the Worker-backed repositories in
  `data/worker/WorkerBackend.kt` against the production Cloudflare backend
  (Worker + D1 + R2). The owner key is entered once in Settings and stored
  AES/GCM-encrypted with an Android Keystore key (v0.6.0).
- Screens depend only on repository interfaces in
  `data/repository/Repositories.kt`. The fakes in `data/sample/SampleData.kt`
  remain only as a reference for the data shapes — the running app never
  uses them.
- **Builds run in GitHub Actions** (`.github/workflows/build-apk.yml`):
  checkout → JDK 17 → Gradle 8.9 → `assembleRelease`. The release build is
  R8-minified and signed with the in-repo debug keystore so every build
  shares one signature and installs over the previous one. (A sideloaded
  test app, not a Play Store build; moving the signing key into CI
  secrets is a documented follow-up.)
- Current version: see `app/build.gradle.kts` (`versionName`).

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
