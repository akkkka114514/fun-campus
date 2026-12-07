#requires -Version 5.1
<#
.SYNOPSIS
  fun-campus 唯一命令入口。所有构建/测试/门禁/启动动作都从这里进。
.DESCRIPTION
  ASCII only on purpose: Windows PowerShell 5.1 needs a BOM for non-ASCII, and a BOM-less
  script with Chinese text would be mojibake. Keep this file ASCII.
.EXAMPLE
  scripts\fc.ps1 check
  scripts\fc.ps1 check -Live
  scripts\fc.ps1 verify
  scripts\fc.ps1 test -Module fun-campus-support-pay
  scripts\fc.ps1 api:update
  scripts\fc.ps1 dev:backend -SkipBuild
#>
[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [string]$Command = 'help',
    [switch]$Live,
    [switch]$SkipBuild,
    [switch]$UpdateBaseline,
    [string]$Module,
    [string]$Range
)

$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

function Write-Step([string]$Text) {
    Write-Host ""
    Write-Host "==> $Text" -ForegroundColor Cyan
}

function Fail([string]$Text) {
    Write-Host "FAIL: $Text" -ForegroundColor Red
    exit 1
}

function Get-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) { return $env:JAVA_HOME }
    if (Test-Path 'F:\java21\bin\java.exe') { return 'F:\java21' }
    $java = Get-Command java -ErrorAction SilentlyContinue
    if ($java) { return (Split-Path -Parent (Split-Path -Parent $java.Source)) }
    return $null
}

function Get-MavenCmd {
    if ($env:MAVEN_HOME -and (Test-Path (Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'))) { return (Join-Path $env:MAVEN_HOME 'bin\mvn.cmd') }
    $mvn = Get-Command mvn -ErrorAction SilentlyContinue
    if ($mvn) { return $mvn.Source }
    if (Test-Path 'F:\apache-maven-3.9.16\bin\mvn.cmd') { return 'F:\apache-maven-3.9.16\bin\mvn.cmd' }
    return $null
}

function Invoke-Maven([string[]]$MavenArgs) {
    $javaHome = Get-JavaHome
    if ($javaHome) { $env:JAVA_HOME = $javaHome }
    $mvn = Get-MavenCmd
    if (-not $mvn) { Fail 'Maven not found. Set MAVEN_HOME or install mvn on PATH.' }
    & $mvn -f (Join-Path $Root 'pom.xml') -B @MavenArgs
    if ($LASTEXITCODE -ne 0) { Fail "maven failed: $($MavenArgs -join ' ')" }
}

function Invoke-NodeCheck([string[]]$CheckArgs) {
    $node = Get-Command node -ErrorAction SilentlyContinue
    if (-not $node) { Fail 'Node 20 is required for quality gates.' }
    & node (Join-Path $Root 'tools/checks/all.mjs') @CheckArgs
    if ($LASTEXITCODE -ne 0) { Fail 'quality gates failed.' }
}

function Test-Port([int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne(800)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Invoke-Doctor {
    Write-Step 'toolchain'
    $javaHome = Get-JavaHome
    $mvn = Get-MavenCmd
    $node = Get-Command node -ErrorAction SilentlyContinue
    Write-Host ("  JAVA_HOME : {0}" -f $(if ($javaHome) { $javaHome } else { 'MISSING' }))
    Write-Host ("  Maven     : {0}" -f $(if ($mvn) { $mvn } else { 'MISSING' }))
    Write-Host ("  Node      : {0}" -f $(if ($node) { "$($node.Source) ($(& node --version))" } else { 'MISSING' }))
    if ($javaHome) {
        $javaExe = Join-Path $javaHome 'bin\java.exe'
        $javaVersion = (& cmd.exe /c "`"$javaExe`" -version 2>&1" | Select-Object -First 1)
        Write-Host ("  Java      : {0}" -f $javaVersion)
    }

    Write-Step 'services'
    Write-Host ("  MySQL 3306: {0}" -f (Test-Port 3306))
    Write-Host ("  Redis 6379: {0}" -f (Test-Port 6379))
    Write-Host ("  Backend 1024: {0}" -f (Test-Port 1024))

    Write-Step 'workspace'
    foreach ($path in 'schemas/openapi.json', 'tools/checks/all.mjs', 'smart-admin-web/node_modules', 'fun-campus-app/node_modules') {
        Write-Host ("  {0,-35} {1}" -f $path, (Test-Path (Join-Path $Root $path)))
    }
}

function Invoke-Check {
    $checkArgs = @()
    if ($Live) { $checkArgs += '--live' }
    $messageFile = Join-Path $Root 'tmp/commit-messages.txt'
    if ($Range) {
        $checkArgs += "--range=$Range"
        Write-CommitMessages $Range
    } elseif (Test-Path $messageFile) {
        # 不带 -Range 时不复用上一次的提交范围，避免门禁行为“粘住”
        Remove-Item $messageFile -Force
    }
    Invoke-NodeCheck $checkArgs
}

function Write-CommitMessages([string]$CommitRange) {
    $tmp = Join-Path $Root 'tmp'
    New-Item -ItemType Directory -Force -Path $tmp | Out-Null
    $lines = & git log "--pretty=format:%x00%B" $CommitRange 2>$null
    if ($LASTEXITCODE -ne 0) { Fail "git log failed for range: $CommitRange" }
    $text = ($lines -join "`n")
    [System.IO.File]::WriteAllText((Join-Path $tmp 'commit-messages.txt'), $text, (New-Object System.Text.UTF8Encoding($false)))
}

function Invoke-Verify {
    Invoke-Check
    Write-Step 'compile (skip tests)'
    Invoke-Maven @('test-compile')
    Write-Step 'unit tests (integration tests excluded)'
    Invoke-Maven @('test', '-Dtest=!*IntegrationTest', '-Dsurefire.failIfNoSpecifiedTests=false')
}

function Invoke-Test {
    $mavenArgs = @('test')
    if ($Module) { $mavenArgs = @('-pl', $Module, '-am') + $mavenArgs }
    Invoke-Maven $mavenArgs
}

function Invoke-Build {
    if (Test-Port 1024) {
        Fail 'backend is already running on :1024 and locks the jar (Windows). Stop it first, then run build/dev:backend again.'
    }
    Invoke-Maven @('-pl', 'fun-campus-admin', '-am', 'package', '-DskipTests')
}

function Invoke-ApiUpdate {
    $node = Get-Command node -ErrorAction SilentlyContinue
    if (-not $node) { Fail 'Node is required.' }
    & node (Join-Path $Root 'tools/api/export.mjs')
    if ($LASTEXITCODE -ne 0) { Fail 'OpenAPI export failed.' }
}

function Invoke-ApiCheck {
    Invoke-NodeCheck @('--only=contract', '--live')
}

function Invoke-DevBackend {
    if (-not $SkipBuild) { Invoke-Build }
    $script = Join-Path $Root 'scripts/start-backend.ps1'
    if (-not (Test-Path $script)) { Fail 'scripts/start-backend.ps1 is missing.' }
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $script
}

function Invoke-DevRedis {
    $script = Join-Path $Root 'scripts/start-redis.ps1'
    if (-not (Test-Path $script)) { Fail 'scripts/start-redis.ps1 is missing.' }
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $script
}

function Get-WebNodeModules { Join-Path $Root 'smart-admin-web/node_modules' }

function Invoke-LintWeb {
    if (-not (Test-Path (Join-Path (Get-WebNodeModules) '.bin\eslint.cmd'))) { Fail 'smart-admin-web/node_modules is missing. Run npm ci there first.' }
    Push-Location (Join-Path $Root 'smart-admin-web')
    try {
        & npm.cmd run lint
        if ($LASTEXITCODE -ne 0) { Fail 'ESLint reported errors.' }
    } finally { Pop-Location }
}

function Invoke-FormatWeb {
    $prettier = Join-Path (Get-WebNodeModules) '.bin\prettier.cmd'
    if (-not (Test-Path $prettier)) { Fail 'Prettier is not installed in smart-admin-web/node_modules.' }
    $changed = & git -C $Root diff --name-only --diff-filter=ACMR HEAD -- 'smart-admin-web/src'
    if ($LASTEXITCODE -ne 0) { $changed = @() }
    $files = @()
    foreach ($file in $changed) {
        $relative = $file -replace '^smart-admin-web/', ''
        if ($relative -match '\.(js|vue|css|less)$') { $files += $relative }
    }
    if ($files.Count -eq 0) { Write-Host '  no changed frontend files to format-check.'; return }
    Push-Location (Join-Path $Root 'smart-admin-web')
    try {
        & $prettier --check @files
        if ($LASTEXITCODE -ne 0) { Fail 'Prettier check failed. Run npx prettier --write on the listed files.' }
    } finally { Pop-Location }
}

function Invoke-BuildWeb {
    Push-Location (Join-Path $Root 'smart-admin-web')
    try {
        & npm.cmd run build:prod
        if ($LASTEXITCODE -ne 0) { Fail 'Admin web build failed.' }
    } finally { Pop-Location }
}

function Invoke-BuildApp {
    Push-Location (Join-Path $Root 'fun-campus-app')
    try {
        & npm.cmd run build:h5
        if ($LASTEXITCODE -ne 0) { Fail 'Student app build failed.' }
    } finally { Pop-Location }
}

function Invoke-Hooks {
    & git -C $Root config core.hooksPath .githooks
    if ($LASTEXITCODE -ne 0) { Fail 'git config failed.' }
    Write-Host '  core.hooksPath = .githooks (commit-msg validation enabled)'
}

function Invoke-StaticAnalysis {
    # Opt-in Maven profile (ADR-0008 L2): SpotBugs + find-sec-bugs, PMD + alibaba p3c.
    # Report only by default; -Dstatic-analysis.failOnViolation=true makes it blocking.
    Write-Step 'static analysis (spotbugs + find-sec-bugs / pmd + p3c)'
    $mavenArgs = @('-ntp', '-P', 'static-analysis', 'process-classes')
    if ($Module) { $mavenArgs = @('-pl', $Module, '-am') + $mavenArgs }
    Invoke-Maven $mavenArgs
    & node (Join-Path $Root 'tools/static-analysis/report.mjs')
    if ($LASTEXITCODE -ne 0) { Fail 'static analysis report failed.' }
    $gateArgs = @((Join-Path $Root 'tools/checks/static-analysis.mjs'))
    if ($UpdateBaseline) { $gateArgs += '--update-baseline' }
    & node @gateArgs
    if ($LASTEXITCODE -ne 0) { Fail 'static analysis ratchet failed: new violations vs baseline.' }
}

switch ($Command.ToLowerInvariant()) {
    'help' {
        Write-Host @'
fun-campus task runner
  doctor          environment / ports / workspace self-check
  check           run all quality gates (offline)   [-Live]
  verify          check + compile + unit tests
  test            backend tests                      [-Module <name>]
  build           package fun-campus-admin jar
  api:update      export schemas/openapi.json from the running backend
  api:check       contract check against the running backend
  dev:backend     start backend on :1024             [-SkipBuild]
  dev:redis       start local redis
  lint:web        eslint for smart-admin-web
  format:web      prettier check for changed frontend files
  build:web       production build for smart-admin-web
  build:app       h5 build for fun-campus-app
  hooks           install git commit-msg hook (core.hooksPath=.githooks)
  static          spotbugs + find-sec-bugs / pmd + p3c   [-Module <name>] [-UpdateBaseline]
'@
    }
    'doctor' { Invoke-Doctor }
    'check' { Invoke-Check }
    'verify' { Invoke-Verify }
    'test' { Invoke-Test }
    'build' { Invoke-Build }
    'api:update' { Invoke-ApiUpdate }
    'api:check' { Invoke-ApiCheck }
    'dev:backend' { Invoke-DevBackend }
    'dev:redis' { Invoke-DevRedis }
    'lint:web' { Invoke-LintWeb }
    'format:web' { Invoke-FormatWeb }
    'build:web' { Invoke-BuildWeb }
    'build:app' { Invoke-BuildApp }
    'hooks' { Invoke-Hooks }
    'static' { Invoke-StaticAnalysis }
    default { Fail "unknown command '$Command'. Run: scripts\fc.ps1 help" }
}
