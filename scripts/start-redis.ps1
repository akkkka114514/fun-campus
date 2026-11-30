#requires -Version 5.1
<#
.SYNOPSIS
  以 DSH 后台任务方式启动本地 Redis（fun-campus 依赖，端口 6379）。
.NOTES
  Redis 为便携版，解压在 F:\ideaWorkspace\.tools\redis。
  在 DSH 中请用 run_in_background 调用：进程会随任务存活，前台 Start-Process 会被回收。
#>
param(
    [string]$RedisHome = 'F:\ideaWorkspace\.tools\redis',
    [string]$Config    = 'redis-funcampus.conf'
)

$exe = Join-Path $RedisHome 'redis-server.exe'
$conf = Join-Path $RedisHome $Config
if (-not (Test-Path $exe))  { throw "找不到 $exe，请先解压 Redis 便携版" }
if (-not (Test-Path $conf)) { throw "找不到 $conf" }

Write-Output "starting redis: $exe $conf"
& $exe $conf
