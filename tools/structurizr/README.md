# Structurizr CLI（本地二进制，不入库）

本目录存放 Structurizr CLI 的解压产物，**除本 README 外全部被 `.gitignore` 忽略**（约 104 MB）。

## 为什么在这里而不是依赖管理器

Structurizr CLI 只以 zip + jar 形式发布，没有 npm/Maven 坐标可直接依赖；
且它需要 JVM（本机 `F:\java21`）。放在 `tools/` 下与 `tools/checks/` 同级，不参与 Maven 构建。

## 重新安装（换机器 / 升级）

```powershell
python -c "import urllib.request;urllib.request.urlretrieve('https://github.com/structurizr/cli/releases/download/v2025.11.09/structurizr-cli.zip', 'tmp/structurizr-cli.zip')"
Expand-Archive -Path tmp/structurizr-cli.zip -DestinationPath tools/structurizr -Force
```

> 注意：本机 PowerShell 的 `Invoke-WebRequest` 走 .NET 栈连不上 GitHub，用 Python 的 urllib 可以。
> 若用 git 克隆上游仓库，需要 `git -c http.sslBackend=openssl`（schannel 会报 `SEC_E_NO_CREDENTIALS`）。

## 用法：DSL → Mermaid

```powershell
$env:JAVA_HOME='F:\java21'
.\tools\structurizr\structurizr.bat export `
  -workspace docs\architecture\workspace.dsl `
  -format mermaid -output tmp\c4
```

产出 `tmp\c4\structurizr-*.mmd`，再交给 Mermaid CLI 渲染（见根 `package.json` 的 `diagram` 脚本）。

## 注意

- 导出器会给子图输出 `translate(undefined, NaN)` 告警，属已知无害问题，图形布局正常。
- 许可与完整文档见上游 <https://github.com/structurizr/cli> 与本目录内的 Structurizr 原始 README（被 `.gitignore` 覆盖，重装后恢复）。
