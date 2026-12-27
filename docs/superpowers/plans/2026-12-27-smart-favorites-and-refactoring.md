# Turk Cinema 1.5 and 1.6

Approved milestones. Keep API 28, both input modes, Russian and English UI, stable identities, APK signing and the existing update path. No external service or account is required for the library.

## 1.5 Smart favorites

- [x] Exercise an existing single-site favorite, incremental matching, remakes, disabled sites, manual selections, notification inheritance, deletion and restore with JVM regression tests.
- [x] Reuse ShowGroups to match a completed feed against saved shows outside the rendering path. Only apply current results. Preserve per-site progress and episode baselines.
- [x] Persist explicit site exclusions on saved records, honor them on subsequent checks and carry them through backup. Earlier builds stored no distinction between a missing site and a removed one. Explain this in the UI documentation and release notes.
- [x] Install 1.4 on API 28, reproduce discovery and upgrade to the signed 1.5 build. Exercise the checkbox picker and restart on TV and touch. Verify tests, lint, DOM fixtures and publish v1.5.

## 1.6 Architecture and guides

- [ ] Review all application packages for duplicate code, mixed responsibilities and unnecessary repeated work. Record scoped decisions and limitations.
- [ ] Split player orchestration, settings, show actions and storage responsibilities into focused components. Keep one policy for matching and per-site selection. Centralize common constants and provider registration.
- [ ] Expand regression tests and compare representative frame times and process memory on the same Android TV 9 profile, without claiming physical-device performance.
- [ ] Provide Russian and English GitHub entry points, full operating guides, troubleshooting, architecture, building, testing, publishing and adding a provider. Validate relative links.
- [ ] Repeat Android 9 TV and tablet checks, both Gradle test suites, lint and web fixtures. Publish v1.6. Check both GitHub workflows, release notes, APK signatures, hashes and in-app upgrade.

Local QA artifacts and private investigation notes stay outside version control.
