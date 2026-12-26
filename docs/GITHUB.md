# Build Turk Cinema on GitHub

The [Android TV workflow](../.github/workflows/android.yml) runs on every branch push, pull request and manual dispatch. It uses Java 17 and Android SDK 35. A successful run provides the `TurkCinema-debug` artifact with `app-debug.apk`. Failed runs collect any available test and lint reports under `TurkCinema-reports`. Artifacts expire after 14 days.

## Create the private repository

Run these commands in PowerShell on the development PC. Use `gh auth login` if needed. Check that the active GitHub account is `IvanShift`, the branch is `feature/turk-cinema` and the app and workflow are committed. Git pushes only committed files.

```powershell
Set-Location -LiteralPath 'E:\TurkSeries'
$repo = 'IvanShift/TurkCinema'
$branch = 'feature/turk-cinema'
gh auth status
git status --short --branch
git remote -v
git log -1 --oneline
```

For a **new repository** with no existing `origin`, [create the private repository](https://cli.github.com/manual/gh_repo_create) and register the remote. The first push is a separate step below.

```powershell
gh repo create $repo --private --source=. --remote=origin
```

If the private repository already exists and `origin` is missing, use `git remote add origin https://github.com/IvanShift/TurkCinema.git` instead. Verify both the destination and visibility before uploading anything.

```powershell
git remote get-url origin
gh repo view $repo --json nameWithOwner,visibility
```

## Optional signing key for family updates

A test build works without any secrets. For the family TV, configure the matching key **before the first push** if you want GitHub builds to update the locally installed APK in place. Android checks the app ID, signing identity and version code when accepting an update. Changing keys can force a reinstall and cost the TV's local history and favorites. See [Android app signing](https://developer.android.com/studio/publish/app-signing).

This project used `.tools\android-home\debug.keystore` on the original development PC. Keep a private backup. Run this only on that PC after confirming the private repository. The pipeline sends the Base64 value to [GitHub CLI through standard input](https://cli.github.com/manual/gh_secret_set). It does not print the value or write a Base64 file.

```powershell
$keyPath = (Resolve-Path -LiteralPath '.tools\android-home\debug.keystore' -ErrorAction Stop).Path
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keyPath)) |
    gh secret set ANDROID_DEBUG_KEYSTORE_BASE64 --repo $repo
if ($LASTEXITCODE -ne 0) { throw 'Could not save the signing secret.' }
gh secret list --repo $repo
```

The workflow restores this standard Android debug keystore only for pushes and manual runs on `feature/turk-cinema` and `main`. Pull request runs and other branches use a temporary key. Check the run summary before installing an update. Treat everyone with write access as trusted and review workflow changes. Keep the key and its Base64 text out of Git, logs and issues. These debug builds are intended for private testing. Use a dedicated release key for public distribution.

## Push and download the APK

```powershell
git push --set-upstream origin $branch
gh run list --repo $repo --branch $branch --limit 5
```

Open [GitHub Actions](https://github.com/IvanShift/TurkCinema/actions), select the matching commit and download **TurkCinema-debug** from the run's **Artifacts** section. Extract the archive to get `app-debug.apk`.

For a command-line download, copy the matching run ID from the list above. If the run has just started, the list may take a few seconds to update.

```powershell
$runId = Read-Host 'GitHub Actions run ID'
gh run watch $runId --repo $repo --exit-status
if ($LASTEXITCODE -ne 0) { throw 'Check the run log and available reports.' }
gh run download $runId --repo $repo --name TurkCinema-debug --dir ".\dist\$runId"
```

Future commits on the tracked branch only need `git push`. To rebuild without a new commit, use the following command once the workflow exists on the repository's [default branch](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_dispatch).

```powershell
gh workflow run android.yml --repo $repo --ref $branch
```

## Reproduce the checks locally

With JDK 17 and Android SDK 35 configured, run the same Gradle tasks in PowerShell. Set `ANDROID_USER_HOME` to the original project-local directory to keep using its signing key.

```powershell
$env:ANDROID_USER_HOME = Join-Path $PWD.Path '.tools\android-home'
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --continue --no-daemon
```

The local APK is `app\build\outputs\apk\debug\app-debug.apk`. The automated checks cover unit tests, lint and packaging. Verify remote control navigation and playback separately on Android TV.
