#requires -Version 5.1
<#
.SYNOPSIS
  Java「诊断」替代方案：用 Maven 编译器代替 LSP（DSH 的 lsp_diagnostics 不支持 .java）。
.DESCRIPTION
  只编译不测试，过滤出 ERROR / 编译错误行；退出码 0 表示通过。
  可指定模块，例如 -Module fun-campus-funcampus；加 -TestCompile 同时编译测试源码。
.EXAMPLE
  pwsh -File scripts\java-check.ps1 -Module fun-campus-admin
  pwsh -File scripts\java-check.ps1 -Module fun-campus-funcampus -TestCompile
#>
param(
    [string]$Module = 'fun-campus-funcampus',
    [switch]$TestCompile,
    [string]$JavaHome = 'F:\java21',
    [string]$Mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
)

$env:JAVA_HOME = $JavaHome
$goal = if ($TestCompile) { 'test-compile' } else { 'compile' }
$mvnArgs = @('-f', 'F:\ideaWorkspace\fun-campus\pom.xml', '-pl', $Module, '-am', '-DskipTests', $goal)

$out = & $Mvn @mvnArgs 2>&1
$lines = $out | ForEach-Object { "$_" }
$problems = $lines | Where-Object { $_ -match '\[ERROR\]|\.java:\d+' }

if ($problems) {
    $problems | Select-Object -First 80
    Write-Output ''
    Write-Output ("编译诊断：发现 {0} 行问题（{1}）" -f @($problems).Count, $goal)
    exit 1
}

$build = $lines | Where-Object { $_ -match 'BUILD SUCCESS|BUILD FAILURE' } | Select-Object -Last 1
Write-Output ("编译诊断通过：{0}" -f $build.Trim())
exit 0
