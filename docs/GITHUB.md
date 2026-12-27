# Publish Turk Cinema on GitHub

The [workflow](../.github/workflows/android.yml) tests, checks and packages the application on GitHub. Development pushes, pull requests and manual runs produce temporary debug builds in **Actions**. A push of a version tag such as `v0.1` builds the release variant, then signs it on a separate runner. The [Releases page](https://github.com/IvanShift/TurkCinema/releases) hosts the signed APK, its SHA-256 checksum and the matching release notes. Download the APK under **Assets** for TV installation.

## First publication by the owner

Run from the original checkout with Git, PowerShell and GitHub CLI signed in as `IvanShift`. The remote must point to `https://github.com/IvanShift/TurkCinema.git`. Run the local check before making the empty repository public. Making a repository public exposes its committed history, Actions logs and releases. Keep private keys, local SDKs and personal data out of Git.

```powershell
.\scripts\Publish-Release.ps1 -Tag v0.1 -SetupSigning -CheckOnly
gh repo edit IvanShift/TurkCinema --visibility public --accept-visibility-change-consequences
.\scripts\Publish-Release.ps1 -Tag v0.1 -SetupSigning
```

The [publisher](../scripts/Publish-Release.ps1) verifies the local tag and main branch, checks the remote and admin permission, then pushes main. The setup option configures the `release` environment to accept only tags matching `v*`. It passes the project-specific keystore from `.tools/android-home/debug.keystore` to [GitHub CLI](https://cli.github.com/manual/gh_secret_set) through standard input as the encrypted environment secret `ANDROID_KEYSTORE_BASE64`. It checks the environment and secret name before pushing the tag. An ordinary branch or pull request does not receive the signing key.

Keep a separate private backup of the original signing key. Its public certificate fingerprint is pinned in [Sign-Apk.ps1](../scripts/Sign-Apk.ps1) for compatibility with the original installation. The release APK has debugging disabled. Forks should create their own package name, signing identity and publishing configuration.

The release environment assumes a single trusted maintainer. Before granting write access to others, [restrict creation and changes to version tags](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets#restrict-creations) and review signing workflow changes. See [GitHub environment rules](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments).

## Subsequent releases

1. On main, increment `versionCode` and set `versionName` in [app/build.gradle](../app/build.gradle). For example, use the next unused code (24 if the last code was 23) and name `1.1`. The Settings title and the updater read the same value.
2. Write `docs/releases/v1.1.md` using the [bilingual release notes](releases/v0.10.md) as a guide. Commit the changes and create an annotated tag.
3. Publish the tag from a clean checkout. The setup option is only needed when first configuring the original key.

```powershell
git add -- app/build.gradle docs/releases/v1.1.md
git commit -m "Prepare Turk Cinema 1.1"
git tag -a v1.1 -m "Turk Cinema 1.1"
.\scripts\Publish-Release.ps1 -Tag v1.1
```

## Write notes for the TV

The workflow posts the same Markdown file that Gradle packages as `assets/release.md`. Keep the two language headings exactly as shown below. Write each change as a separate, single-line list item. Both sections must contain changes for the release tests to pass. Regular paragraphs are for GitHub readers only.

```markdown
## Русский

- Перечитать список изменений можно в настройках.

## English

- Revisit the list of changes in Settings.
```

The TV selects a section using its own interface language. It renders plain text without active links and limits the list to 6,000 characters per language. Missing translations produce a localized notice and leave the update actions available. Editing the GitHub body later affects update offers. The installed app keeps its offline copy from the build.

## Verify the result

Keep the tag, filenames and release status consistent. The in-app updater reads the latest stable release from `IvanShift/TurkCinema`, expects `v<version>`, `TurkCinema-<version>.apk` and a SHA-256 digest, and validates the APK against the installed app. Forks must update the repository, allowed release asset path and signing identity together.

Open [Actions](https://github.com/IvanShift/TurkCinema/actions) and select the tag run. Both build and publish must succeed. Check the release page and download the APK and checksum. The debug artifact on the branch run has a different signing identity. Do not install it as an update to a release.

```powershell
gh release view v1.1 --repo IvanShift/TurkCinema
gh release download v1.1 --repo IvanShift/TurkCinema --dir .\dist\github-v1.1
$apk = '.\dist\github-v1.1\TurkCinema-1.1.apk'
$expected = (Get-Content -LiteralPath "$apk.sha256" -Raw).Split(' ')[0]
if ((Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash -ne $expected) { throw 'Checksum mismatch.' }
```

A tag that disagrees with the packaged version, missing notes, a mismatched certificate or a failed test stops publication. For a transient failure, rerun the failed job from Actions while its unsigned artifact is available. After the one-day retention period, rerun the entire tag workflow. Use a new version for changes to published code.
