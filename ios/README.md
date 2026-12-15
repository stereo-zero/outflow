# Outflow iOS (Planned — v2)

This directory is reserved for the future native **Swift / SwiftUI** implementation of Outflow.

## Shared Contracts Ready for iOS
All platform-independent specifications, schemas, design tokens, and verification vectors are already maintained under `../shared/`:
- **Design Tokens:** [`../shared/design-tokens/tokens.json`](../shared/design-tokens/tokens.json)
- **Financial Math & Test Vectors:** [`../shared/specifications/financial-math.md`](../shared/specifications/financial-math.md) & [`../shared/test-fixtures/financial-vectors.json`](../shared/test-fixtures/financial-vectors.json)
- **Portable Export & Encrypted Backup Schemas:** [`../shared/schemas/export-v1.schema.json`](../shared/schemas/export-v1.schema.json) & [`../shared/schemas/backup-v1.schema.json`](../shared/schemas/backup-v1.schema.json)
- **Platform Capabilities Matrix:** [`../shared/specifications/platform-capabilities.md`](../shared/specifications/platform-capabilities.md)

## Architecture & Build Plan
See [`../docs/ios-roadmap.md`](../docs/ios-roadmap.md) for the full SwiftUI / `OutflowCore` / GRDB+SQLCipher / Keychain / `LocalAuthentication` architecture, `xtool` (`xtool-org/xtool`) compatibility constraints, iOS-native ingestion channels (Manual, CSV/Statement Import, Share Extension, Shortcuts/App Intents, Vision OCR), and Android-to-iOS encrypted backup migration.
