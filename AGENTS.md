# AGENTS.md

## Overview

Petik is an offline-first Android guitar tuner application designed for
beginner to professional guitarists.

Users can tune acoustic and electric guitars using real-time microphone
input, explore alternative tunings, create custom tuning presets, and
customize their tuning experience.

The application supports 50 built-in tuning presets and operates entirely
offline without requiring authentication, advertisements, or a backend server.

## Tech Stack

- Language: Kotlin
- UI Framework: Jetpack Compose
- Design System: Material 3
- Architecture: MVVM with feature-based structure
- Dependency Injection: Hilt
- Asynchronous Programming: Kotlin Coroutines
- State Management: StateFlow
- Local Database: Room
- Preferences: DataStore
- Navigation: Navigation Compose
- Audio Input: AudioRecord
- Audio Output: AudioTrack
- Pitch Detection: YIN Algorithm
- Frequency Spectrum: FFT
- Serialization: Kotlinx Serialization
- Minimum SDK: Android 9 (API 28)
- Build System: Gradle Kotlin DSL

## Project Structure

```text
├── src
│   ├── common
│   │   ├── views
│   │   ├── utils
│   │   └── base
│   ├── core
│   │   ├── audio
│   │   ├── dsp
│   │   ├── tuning
│   │   ├── database
│   │   ├── datastore
│   │   ├── designsystem
│   │   ├── backup
│   │   └── di
│   ├── features
│   │   ├── tuner
│   │   ├── tunings
│   │   ├── custom
│   │   ├── tools
│   │   └── settings
│   └── navigation
```

### `common/`

This directory contains shared components and utilities used across
multiple features.

- `views/`: Reusable Jetpack Compose components.
- `utils/`: Shared utility functions, extensions, and helpers.
- `base/`: Shared abstractions such as BaseViewModel and common UI states,
  when necessary.

Avoid placing feature-specific business logic inside this directory.

### `core/`

This directory contains shared infrastructure, application services,
and core business logic.

- `audio/`: Audio input, output, and microphone management.
- `dsp/`: Digital signal processing and pitch detection algorithms.
- `tuning/`: Tuning calculations, preset management, and tuning sessions.
- `database/`: Local database implementation using Room.
- `datastore/`: Application preferences and persistent settings.
- `designsystem/`: Themes, colors, typography, spacing, and design tokens.
- `backup/`: Import, export, backup, and restore functionality.
- `di/`: Dependency injection modules for core components.

The `core/` directory must not depend on `features/`.

#### `core/audio/`

Responsible for audio capture, playback, and resource management.

- `capture/`: Microphone input using AudioRecord.
- `playback/`: Reference tone generation using AudioTrack.
- `model/`: Audio configuration and audio data models.
- `manager/`: Audio lifecycle and resource management.
- `di/`: Audio dependency injection.

#### `core/dsp/`

Responsible for digital signal processing.

- `detector/`: Pitch detection algorithms such as YIN.
- `filter/`: Signal filtering and noise reduction.
- `fft/`: Frequency spectrum analysis.
- `model/`: Signal processing results and configurations.
- `utils/`: Mathematical and signal processing utilities.

Keep DSP calculations independent of Android UI components and
database implementations.

#### `core/tuning/`

Responsible for guitar tuning logic.

- `model/`: Shared tuning, note, string, and preset models.
- `calculator/`: Frequency, MIDI, cents, and capo calculations.
- `engine/`: Tuning session and string detection logic.
- `data/`: Built-in tuning preset data sources.
- `repository/`: Shared tuning repositories.
- `validator/`: Tuning preset validation.

#### `core/database/`

Responsible for local persistence using Room.

- `entity/`: Room database entities.
- `dao/`: Data Access Objects.
- `converter/`: Room type converters.
- `data/`: Local data sources.
- `repository/`: Database repository implementations.
- `migration/`: Database migrations.
- `di/`: Database dependency injection.

#### `core/datastore/`

Responsible for persistent application preferences.

- `model/`: Preference models.
- `data/`: DataStore implementations.
- `repository/`: Settings repositories.
- `di/`: DataStore dependency injection.

#### `core/designsystem/`

Responsible for maintaining a consistent visual identity across
the application.

- `theme/`: Application theme definitions.
- `color/`: Color palettes and semantic colors.
- `typography/`: Typography definitions.
- `spacing/`: Spacing and dimension tokens.
- `shape/`: Shape definitions.
- `animation/`: Shared animation configurations.
- `components/`: Design system components.

The default theme is Professional Audio.

Supported themes:

- Professional Audio
- Nebula
- Midnight
- Vintage
- Paper

Each theme should define its own accent color.

#### `core/backup/`

Responsible for local data portability.

- `model/`: Backup and export data models.
- `serializer/`: JSON serialization and deserialization.
- `validator/`: Import and backup validation.
- `manager/`: Backup and restore coordination.

### `features/`

This directory contains application features.

Each feature should be self-contained and follow the MVVM architecture.

```text
├── features
│   ├── featureA
│   │   ├── Mapper.kt
│   │   ├── di
│   │   ├── model
│   │   ├── service
│   │   └── presentation
│   │       ├── components
│   │       ├── FeatureScreen.kt
│   │       ├── FeatureViewModel.kt
│   │       ├── FeatureUiState.kt
│   │       └── FeatureUiEvent.kt
```

Each feature may contain:

- `Mapper.kt`: Maps data entities or shared models into feature-specific models.
- `di/`: Dependency injection modules for the feature service layer.
- `model/`: Feature-specific data models.
- `service/`: Feature-specific business logic and coordination.
- `presentation/`: Screens, ViewModels, UI states, UI events, and components.

Only create files and directories when they are needed.

#### `features/tuner/`

Responsible for the main guitar tuning experience.

- Automatic tuning.
- Manual tuning.
- Real-time pitch detection.
- String selection and target locking.
- Tuning progress tracking.
- Tuning meter visualization.
- Guided tuning.
- Reference sound controls.
- Final tuning verification.

#### `features/tunings/`

Responsible for the tuning preset library.

- Built-in tuning presets.
- Tuning categories.
- Search and filtering.
- Favorite presets.
- Tuning details.
- Tuning comparison.
- Quick and guided switching.

#### `features/custom/`

Responsible for custom tuning management.

- Create custom tuning presets.
- Edit and delete custom presets.
- Duplicate existing presets.
- Capture tuning through the microphone.
- Manage preset metadata.
- Import and export individual presets.
- Share custom presets.

#### `features/tools/`

Responsible for additional guitar utilities.

- Chromatic tuner.
- Capo calculator and visualization.
- Reference tone generator.

Future features:

- Metronome.
- Chord library.
- Polyphonic tuning.

Do not implement future features until explicitly requested.

#### `features/settings/`

Responsible for application configuration.

- Theme selection.
- Language preferences.
- Audio sensitivity.
- Frequency calibration.
- Tuning tolerance.
- Stability duration.
- Meter visualization.
- Guitar layout.
- Animation preferences.
- Haptic and sound feedback.
- Performance profiles.
- Backup and restore.

### `navigation/`

This directory contains application navigation configuration.

- Navigation routes.
- Navigation graph.
- Bottom navigation.
- Screen transitions.

The application contains five main navigation destinations:

1. Tuner
2. Tunings
3. Custom
4. Tools
5. Settings

## Architecture Guidelines

- Follow MVVM with a feature-based project structure.
- Use a single-activity architecture.
- Use Jetpack Compose for all UI implementations.
- Use ViewModel to manage feature-level UI state.
- Use StateFlow for observable UI state.
- Use Kotlin Coroutines for asynchronous operations.
- Use Hilt for dependency injection.
- Use constructor injection whenever possible.
- Keep business logic outside Composable functions.
- Keep database entities outside the presentation layer.
- Use repositories to access persistent data.
- Use feature services to coordinate feature-specific business logic.
- Avoid direct dependencies between features.
- Avoid direct dependencies between ViewModels.
- Prefer immutable data models.
- Avoid unnecessary abstraction layers.

## Audio Processing Guidelines

- Use AudioRecord for microphone input.
- Use AudioTrack for reference tone playback.
- Use YIN as the primary pitch detection algorithm.
- Use FFT for frequency spectrum visualization.
- Keep the pitch detection implementation replaceable.
- Perform audio processing outside the main thread.
- Avoid unnecessary memory allocations during audio processing.
- Reuse audio buffers whenever possible.
- Prevent multiple microphone readers from running simultaneously.
- Release microphone resources when no longer needed.
- Automatically pause audio capture when the application enters
  the background.
- Suspend pitch detection during reference tone playback.
- Never store or upload raw microphone recordings.
- Keep audio processing independent of UI rendering.

## Tuning Specifications

- Default tuning: E Standard.
- Default calibration: A4 = 440 Hz.
- Calibration range: 415–466 Hz.
- Default tuning tolerance: ±3 cents.
- Default stability duration: 500 ms.
- Stability duration range: 200–1,000 ms.
- Target detection latency: ≤150 ms (p95).
- Target detection accuracy: ±1 cent on controlled reference signals.
- Supported capo positions: 0–12.
- Supported instruments: Six-string acoustic and electric guitars.
- Detection mode: Monophonic.

Default standard tuning from the thickest to the thinnest string:

```text
String 6: E2
String 5: A2
String 4: D3
String 3: G3
String 2: B3
String 1: E4
```

Always preserve the string order from 6 to 1 in stored tuning data.

## UI Guidelines

- Use Professional Audio as the default theme.
- Use the Circular 180-degree meter as the default tuning indicator.
- Use Guitar Headstock as the default string visualization.
- Support Simple and Advanced display modes.
- Follow the existing design system.
- Avoid hardcoded colors, typography, and spacing.
- Use semantic colors for tuning feedback.
- Support reduced motion preferences.
- Support Indonesian and English.
- Use Android string resources for all user-facing text.
- Keep animations smooth and lightweight.
- Ensure UI rendering does not interfere with audio processing.

## Data Storage

- Use Room for custom tuning presets, favorites, and preset metadata.
- Use DataStore for application settings and preferences.
- Store built-in tuning presets in `assets/tunings.json`.
- Keep built-in tuning definitions immutable.
- Use JSON for import, export, backup, and restore.
- Validate imported data before modifying existing data.
- Preserve existing user data during database migrations.

## Important Constraints

- Do not install unnecessary dependencies.
- Do not modify unrelated files.
- Do not introduce unnecessary architecture layers.
- Do not introduce a backend server.
- Do not introduce authentication.
- Do not introduce advertisements.
- Do not introduce internet-dependent functionality.
- Do not introduce C++ or native audio libraries unless explicitly requested.
- Do not implement features outside the agreed scope.
- Do not change existing business rules without confirmation.
- Do not store microphone recordings.
- Do not perform expensive operations on the main thread.
- Keep code simple, readable, and maintainable.
- Prefer explicit code over magic abstractions.
- Follow existing project conventions.
- Reuse existing components before creating new ones.
- Use appropriate timeouts and cancellation for external resources.
- Properly handle exceptions and resource cleanup.
- Do not implement tests or testing infrastructure until explicitly requested.
