#requires -Version 5.1
<#
.SYNOPSIS
  启动 fun-campus 后端（默认 :1024），日志写入工作区内，适配 DSH 沙箱。
.DESCRIPTION
  项目默认 project.log-directory = ${localPath:/home}/logs/...，在 Windows 上会落到
  \home\logs 并被 DSH 沙箱拒绝；这里显式传 --localPath 到工作区目录。
  在 DSH 中请用 run_in_background 调用本脚本。
#>
param(
    [string]$Jar       = 'F:\ideaWorkspace\fun-campus\fun-campus-admin\target\fun-campus-admin-dev-3.0.0.jar',
    [string]$LocalPath = 'F:/ideaWorkspace/fun-campus/data',
    [string]$JavaHome  = 'F:\java21'
)

if (-not (Test-Path $Jar)) { throw "找不到 $Jar，请先执行：mvn -pl fun-campus-admin -am package -DskipTests" }
$java = Join-Path $JavaHome 'bin\java.exe'
if (-not (Test-Path $java)) { $java = (Get-Command java).Source }

Write-Output "starting backend: $Jar (localPath=$LocalPath)"
& $java -jar $Jar "--localPath=$LocalPath"
