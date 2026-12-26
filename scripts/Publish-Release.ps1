# Push an existing local release tag. Visibility changes are a separate owner decision.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidatePattern('^v[0-9]+(\.[0-9]+){1,2}$')][string] $Tag,
    [switch] $SetupSigning,
    [switch] $CheckOnly
)

$ErrorActionPreference = 'Stop'
$repo = 'IvanShift/TurkCinema'
$environment = "repos/$repo/environments/release"

function Invoke-ReleaseCommand {
    param([string] $Command, [Parameter(ValueFromRemainingArguments)][string[]] $Arguments)
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command failed with code $LASTEXITCODE. See the output above." }
}

Push-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
try {
    $remote = Invoke-ReleaseCommand git remote get-url --push origin
    if ($remote -ne "https://github.com/$repo.git") { throw 'Check the origin push URL.' }
    $head = Invoke-ReleaseCommand git rev-parse refs/heads/main
    $commit = Invoke-ReleaseCommand git rev-parse "refs/tags/$Tag^{commit}"
    if ($head -ne $commit -or $head -ne (Invoke-ReleaseCommand git rev-parse HEAD)) {
        throw 'The release tag, main and HEAD must identify the same commit.'
    }
    if (Invoke-ReleaseCommand git status --porcelain) { throw 'Commit pending work before publishing.' }
    if (!(Test-Path -LiteralPath "docs/releases/$Tag.md" -PathType Leaf)) { throw 'Missing release notes.' }
    if ($SetupSigning) { $key = (Resolve-Path -LiteralPath '.tools/android-home/debug.keystore').Path }
    if ($CheckOnly) {
        Write-Output "Local checks passed for $Tag at $head. No GitHub changes made."
        return
    }

    $info = Invoke-ReleaseCommand gh repo view $repo --json 'nameWithOwner,visibility,viewerPermission' | ConvertFrom-Json
    if ($info.nameWithOwner -ne $repo -or $info.visibility -ne 'PUBLIC' -or $info.viewerPermission -ne 'ADMIN') {
        throw "Expected admin access to the public repository $repo."
    }
    Invoke-ReleaseCommand git push --set-upstream origin main

    # Restrict the signing environment to version tags before transferring the key.
    if ($SetupSigning) {
        $environments = Invoke-ReleaseCommand gh api "repos/$repo/environments" | ConvertFrom-Json
        if ($environments.environments.name -notcontains 'release') {
            $body = '{"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}'
            $body | gh api --method PUT $environment --input - --silent
            if ($LASTEXITCODE -ne 0) { throw 'Could not create the release environment.' }
        }
    }
    $config = Invoke-ReleaseCommand gh api $environment | ConvertFrom-Json
    if (!$config.deployment_branch_policy.custom_branch_policies) { throw 'Require custom deployment rules.' }
    $policyPath = "$environment/deployment-branch-policies"
    $rules = Invoke-ReleaseCommand gh api $policyPath | ConvertFrom-Json
    if ($SetupSigning -and $rules.total_count -eq 0) {
        Invoke-ReleaseCommand gh api --method POST $policyPath -f 'type=tag' -f 'name=v*' --silent
        $rules = Invoke-ReleaseCommand gh api $policyPath | ConvertFrom-Json
    }
    if ($rules.total_count -ne 1 -or $rules.branch_policies[0].type -ne 'tag' -or $rules.branch_policies[0].name -ne 'v*') {
        throw 'The only allowed deployment rule must be the tag pattern v*.'
    }
    if ($SetupSigning) {
        [Convert]::ToBase64String([IO.File]::ReadAllBytes($key)) |
            gh secret set ANDROID_KEYSTORE_BASE64 --repo $repo --env release
        if ($LASTEXITCODE -ne 0) { throw 'Could not configure the signing secret.' }
    }
    $secrets = Invoke-ReleaseCommand gh secret list --repo $repo --env release --json name | ConvertFrom-Json
    if ($secrets.name -notcontains 'ANDROID_KEYSTORE_BASE64') { throw 'Signing secret missing.' }

    Invoke-ReleaseCommand git push origin "refs/tags/$Tag"
    Write-Output "Build status: https://github.com/$repo/actions"
    Write-Output "Release after successful checks: https://github.com/$repo/releases/tag/$Tag"
} finally {
    Pop-Location
}
