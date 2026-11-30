#requires -Version 5.1
<#
.SYNOPSIS
  DSH 开发工具链自检脚本（以 fun-campus 为例）。
.DESCRIPTION
  检查编译、测试、运行、前端构建、性能压测所需的全部命令行工具与本地服务，
  并报告 DSH 侧的能力缺口。全部检查只读，不会修改项目或启动服务。
.EXAMPLE
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\dsh-toolchain-check.ps1
#>
param(
    [string]$MysqlExe   = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe',
    [string]$MysqlUser  = 'root',
    [string]$MysqlPass  = 'Qw020829@qazwsx',
    [string]$MysqlDb    = 'fc_portal',
    [string]$RedisHome  = 'F:\ideaWorkspace\.tools\redis',
    [int]$BackendPort   = 1024
)

$ErrorActionPreference = 'Continue'
$results = New-Object System.Collections.Generic.List[object]

function Add-Result {
    param([string]$Area, [string]$Item, [bool]$Ok, [string]$Detail)
    $results.Add([pscustomobject]@{ Area = $Area; Item = $Item; Ok = $Ok; Detail = $Detail })
}

function Get-CommandVersion {
    param([string]$Command, [string[]]$Args)
    $cmd = Get-Command $Command -ErrorAction SilentlyContinue
    if (-not $cmd) { return $null }
    try {
        $out = & $Command @Args 2>&1 | Out-String
        return ($out -split "`r?`n" | Where-Object { $_.Trim() } | Select-Object -First 1).Trim()
    } catch { return 'unavailable' }
}

# ---------- 1. 后端编译 ----------
$java = Get-Command java -ErrorAction SilentlyContinue
if ($java) {
    $v = (& java -version 2>&1 | Select-Object -First 1)
    Add-Result '后端编译' 'JDK' $true "$($java.Source) · $v"
} else { Add-Result '后端编译' 'JDK' $false 'java 不在 PATH' }

$mvn = Get-Command mvn -ErrorAction SilentlyContinue
if ($mvn) {
    $v = (& mvn -v 2>&1 | Select-Object -First 1)
    Add-Result '后端编译' 'Maven' $true "$($mvn.Source) · $v"
} else { Add-Result '后端编译' 'Maven' $false 'mvn 不在 PATH' }

$m2 = Join-Path $env:USERPROFILE '.m2\repository'
Add-Result '后端编译' 'Maven 本地仓库' (Test-Path $m2) $m2

$mvnCfg = 'F:\ideaWorkspace\fun-campus\.mvn\maven.config'
Add-Result '后端测试' 'Mockito 自附加配置' (Test-Path $mvnCfg) $mvnCfg

# ---------- 2. 数据库 / 缓存 ----------
$tcp = Test-NetConnection 127.0.0.1 -Port 3306 -WarningAction SilentlyContinue
Add-Result '运行依赖' 'MySQL 3306' ([bool]$tcp.TcpTestSucceeded) 'MySQL80 服务'
if ((Test-Path $MysqlExe) -and $tcp.TcpTestSucceeded) {
    $tables = & $MysqlExe "-u$MysqlUser" "-p$MysqlPass" -N -e "select count(*) from information_schema.tables where table_schema='$MysqlDb';" 2>$null
    Add-Result '运行依赖' "库 $MysqlDb" ([bool]($tables -and [int]$tables -gt 0)) "表数量: $tables"
} else {
    Add-Result '运行依赖' 'MySQL 客户端' (Test-Path $MysqlExe) $MysqlExe
}

$redisCli = Join-Path $RedisHome 'redis-cli.exe'
$pong = $null
if (Test-Path $redisCli) { $pong = (& $redisCli ping 2>$null) }
Add-Result '运行依赖' 'Redis 6379' ($pong -eq 'PONG') "$RedisHome · $pong"

# ---------- 3. 运行态 ----------
$backend = Get-NetTCPConnection -State Listen -LocalPort $BackendPort -ErrorAction SilentlyContinue
$backendOk = [bool]$backend
$backendDetail = if ($backendOk) { "PID=$($backend[0].OwningProcess) http://127.0.0.1:$BackendPort" } else { '未启动（scripts\start-backend.ps1）' }
Add-Result '运行态' "后端 :$BackendPort" $backendOk $backendDetail

if ($backendOk) {
    try {
        $r = Invoke-WebRequest "http://127.0.0.1:$BackendPort/v3/api-docs" -UseBasicParsing -TimeoutSec 10
        Add-Result '运行态' 'OpenAPI' ($r.StatusCode -eq 200) "HTTP $($r.StatusCode)"
    } catch { Add-Result '运行态' 'OpenAPI' $false $_.Exception.Message }
}

# ---------- 4. 前端 ----------
$node = Get-Command node -ErrorAction SilentlyContinue
if ($node) { Add-Result '前端' 'Node' $true "$($node.Source) · $(& node -v)" } else { Add-Result '前端' 'Node' $false '不在 PATH' }
$npm = Get-Command npm -ErrorAction SilentlyContinue
if ($npm) { Add-Result '前端' 'npm' $true "$($npm.Source) · $(& npm -v)" } else { Add-Result '前端' 'npm' $false '不在 PATH' }

$webDir = 'F:\ideaWorkspace\fun-campus\smart-admin-web'
$appDir = 'F:\ideaWorkspace\fun-campus\fun-campus-app'
Add-Result '前端' '管理端依赖' (Test-Path "$webDir\node_modules") $webDir
Add-Result '前端' '学生端依赖' (Test-Path "$appDir\node_modules") $appDir
Add-Result '前端' '管理端产物' (Test-Path "$webDir\dist") "$webDir\dist"
Add-Result '前端' '学生端产物' (Test-Path "$appDir\dist") "$appDir\dist"

# ---------- 5. 测试 / 压测 / 版本控制 ----------
$jmeter = Get-Command jmeter -ErrorAction SilentlyContinue
Add-Result '测试' 'JMeter' ([bool]$jmeter) $(if ($jmeter) { $jmeter.Source } else { '不在 PATH' })
Add-Result '测试' '压测计划' ([bool](Get-ChildItem 'F:\ideaWorkspace\fun-campus\tmp-smoke\*.jmx' -ErrorAction SilentlyContinue)) 'tmp-smoke\*.jmx'

$git = Get-Command git -ErrorAction SilentlyContinue
Add-Result '协作' 'Git' ([bool]$git) $(if ($git) { & git --version } else { '不在 PATH' })

$edge = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
Add-Result 'E2E' 'Edge + puppeteer-core' (Test-Path $edge) "$edge · F:\ideaWorkspace\fun-campus\tmp-smoke\shot\node_modules\puppeteer-core"

# ---------- 6. DSH 能力映射 ----------
Add-Result 'DSH' '代码检索与编辑' $true 'read / write / edit / apply_patch / grep / glob'
Add-Result 'DSH' '命令执行与后台任务' $true 'pwsh（含 run_in_background / job_output）'
Add-Result 'DSH' 'Java LSP 诊断' $true '限制：lsp_diagnostics 无 .java 提供器，用 scripts\java-check.ps1 编译诊断替代'
Add-Result 'DSH' 'Vue LSP 诊断' $true '限制：lsp_diagnostics 无 .vue 提供器，用 npm run lint / vite build 替代'
Add-Result 'DSH' 'Git 提交推送' $true 'git_commit_push 插件'
Add-Result 'DSH' '浏览器截图' $true 'puppeteer-core + Edge（需 danger-full-access）'

# ---------- 输出 ----------
$results | Format-Table -AutoSize -Wrap
$fail = @($results | Where-Object { -not $_.Ok })
Write-Output ''
Write-Output ("总计 {0} 项，失败 {1} 项" -f $results.Count, $fail.Count)
if ($fail.Count -gt 0) {
    Write-Output '失败项：'
    $fail | ForEach-Object { Write-Output (" - [{0}] {1}: {2}" -f $_.Area, $_.Item, $_.Detail) }
    exit 1
}
exit 0
