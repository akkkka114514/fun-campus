# 在 DSH 上写代码：fun-campus 全链路工具链

> 2026-11-30 起，日常动作统一走 `scripts/fc.ps1`（`doctor / check / verify / test / build / api:* / dev:*`），
> 见 [AGENTS.md](../AGENTS.md) 与 [quality-gates.md](./quality-gates.md)。本文件保留为环境版本与 DSH 沙箱细节的参考。

> 目标：以 `F:\ideaWorkspace\fun-campus` 为例，把「编译 → 单测 → 集成测试 → 启动 → 前端构建 → E2E → 压测」需要的工具全部落成 DSH 可调用的形态，并记录沙箱约束与替代方案。
>
> 结论：**工具链已跑通**（25 项自检全绿）。Java/Vue 没有 LSP，用「编译诊断 + 构建」替代；Node 构建类命令需要 `danger-full-access`；Redis 已补齐便携版。

---

## 1. 总体结论

| 环节 | 需要的工具 | 当前状态 | 在 DSH 里怎么调 |
|------|-----------|---------|----------------|
| 写代码 | 文件读写 / 搜索 / 补丁 | ✅ | `read` `write` `edit` `apply_patch` `grep` `glob` |
| 后端编译 | JDK 21 + Maven 3.9 | ✅ | `pwsh` 调 `mvn` |
| 单元测试 | JUnit 5 + Mockito | ✅ | `pwsh` 调 `mvn test`（已修 Mockito 自附加） |
| 集成测试 | SpringBootTest + MySQL + Redis | ✅ | 需要 MySQL/Redis 在线 |
| 启动后端 | `java -jar` | ✅ | `pwsh` + `run_in_background` |
| 管理端 | Node 20 + npm + Vite | ✅ 构建通过 | `pwsh`（**danger-full-access**） |
| 学生端 | uni-app + Vite | ✅ H5 构建通过 | `pwsh`（**danger-full-access** + 改 TEMP） |
| E2E / 截图 | Edge + puppeteer-core | ✅ | `pwsh` 跑 Node 脚本（**danger-full-access**） |
| 压测 | JMeter 5.6.3 | ✅ | `pwsh` 调 `jmeter` |
| 数据库运维 | MySQL 8 客户端 | ✅ | `pwsh` 绝对路径调用 |
| 缓存 | Redis | ✅ 便携版已装 | `pwsh` + `run_in_background` |
| 版本控制 | Git 2.54 | ✅ | `git_commit_push` 插件 / `pwsh` |
| 代码智能 | LSP | ⚠️ Java/Vue 缺失 | 用 `scripts\java-check.ps1`、`vite build`、`eslint` 替代 |

---

## 2. 本机实测版本（验证日期 2026-11-29）

| 工具 | 版本 | 路径 |
|------|------|------|
| JDK | 21.0.11 LTS | `F:\java21` |
| Maven | 3.9.16 | `F:\apache-maven-3.9.16` |
| Node | v20.20.2 | `F:\nvm\v20.20.2` |
| npm | 10.8.2 | 随 Node |
| MySQL | 8.0（服务 `MySQL80`，:3306） | `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe` |
| Redis | 5.0.14.1 便携版（:6379） | `F:\ideaWorkspace\.tools\redis` |
| JMeter | 5.6.3 | `F:\apache-jmeter-5.6.3\bin\jmeter.bat` |
| Git | 2.54.0 | `F:\Git\bin\git.exe` |
| 浏览器 | Edge | `C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe` |
| PowerShell | Windows PowerShell 5.1 | DSH `pwsh` 工具的实际后端 |

> 注意：`pwsh`（PowerShell 7）本机没有安装，DSH 的 shell 工具名虽叫 `pwsh`，实际执行的是 Windows PowerShell 5.1。脚本必须存成 **UTF-8 with BOM**，并通过 `powershell.exe -ExecutionPolicy Bypass -File` 调用。

---

## 3. 每条链路的可执行命令

以下命令均在 DSH 的 `pwsh` 工具里原样可用（工作目录 `F:\ideaWorkspace\fun-campus`）。

### 3.1 后端编译 / 打包

```powershell
$env:JAVA_HOME = 'F:\java21'
& 'F:\apache-maven-3.9.16\bin\mvn.cmd' -f pom.xml -B -pl fun-campus-admin -am package -DskipTests
# 产物：fun-campus-admin\target\fun-campus-admin-dev-3.0.0.jar
```

### 3.2 测试

```powershell
# 全量单测 + 集成测试（423 个用例，0 失败，4 个 @Disabled；已实测 BUILD SUCCESS）
& 'F:\apache-maven-3.9.16\bin\mvn.cmd' -f pom.xml -B test

# 只跑集成测试（依赖 MySQL 3306 + Redis 6379，admin 模块 30 个用例）
& 'F:\apache-maven-3.9.16\bin\mvn.cmd' -f pom.xml -B -pl fun-campus-admin -am test '-Dtest=*IntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false'

# 单个测试类
& 'F:\apache-maven-3.9.16\bin\mvn.cmd' -f pom.xml -pl fun-campus-support-pay test '-Dtest=LedgerServiceTest' '-DfailIfNoTests=false'
```

> 关键修复：JDK 21 下 Mockito inline mock-maker 需要自附加。已新增 `.mvn/maven.config`：
> `-DargLine=-Djdk.attach.allowAttachSelf=true`
> 没有它，在 DSH 沙箱里会报 `Could not initialize plugin: MockMaker`（ByteBuddy 另起 JVM 附加被命名管道限制拦截）。

### 3.3 启动后端

```powershell
# 以 DSH 后台任务方式启动（推荐，见 scripts\start-backend.ps1）
& F:\ideaWorkspace\fun-campus\scripts\start-backend.ps1
# 等价命令：
# java -jar fun-campus-admin\target\fun-campus-admin-dev-3.0.0.jar --localPath=F:/ideaWorkspace/fun-campus/data
```

必须传 `--localPath`：项目默认 `project.log-directory=${localPath:/home}/logs/...`，Windows 上会落到 `\home\logs`，被 DSH 沙箱拒绝（`FileNotFoundException / AccessDeniedException`）。

启动成功标志：`Started AdminApplication`、`Tomcat started on port 1024`。冒烟：

```powershell
Invoke-WebRequest http://127.0.0.1:1024/v3/api-docs -UseBasicParsing   # 200
Invoke-WebRequest http://127.0.0.1:1024/backend/login/getCaptcha -UseBasicParsing  # code=0，Redis 写入验证码
```

### 3.4 前端

```powershell
# 管理端（实测 46.6s 构建成功）
cd F:\ideaWorkspace\fun-campus\smart-admin-web
npm run build:prod

# 学生端 H5（实测构建成功）
cd F:\ideaWorkspace\fun-campus\fun-campus-app
npm run build:h5

# 开发服务器
npm run dev          # 管理端
npm run dev:h5       # 学生端
```

这两个命令在 `workspace-write` 沙箱下会报 `spawn EPERM`（Vite/esbuild 用管道启动子进程）。两种办法：

1. 调用 DSH `pwsh` 时指定 `sandbox_permissions: danger-full-access`（实测有效）；
2. 学生端如果仍报 `Access is denied`（esbuild 清理系统 TEMP），把 TEMP 指到工作区：

```powershell
$env:TEMP = 'F:\ideaWorkspace\.tools\tmp'; $env:TMP = $env:TEMP
npm run build:h5
```

### 3.5 E2E / 截图

`tmp-smoke\shot\node_modules` 已有 `puppeteer-core`，驱动系统 Edge 即可（需 `danger-full-access`）：

```javascript
const puppeteer = require('F:/ideaWorkspace/fun-campus/tmp-smoke/shot/node_modules/puppeteer-core');
const browser = await puppeteer.launch({
  executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: 'new'
});
```

### 3.6 压测

```powershell
jmeter --version
jmeter -n -t tmp-smoke\lt-read.jmx -l tmp-smoke\lt-read-result.jtl
```

JMX 计划齐全：`lt-all / lt-read / lt-read2 / lt-enroll / lt-my-enroll / lt-paid / lt-signin / lt-steady / lt-10k`。

### 3.7 数据库 / 缓存

```powershell
# MySQL（客户端不在 PATH，用绝对路径）
& 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -pQw020829@qazwsx -e "use fc_portal; show tables;"

# Redis（以 DSH 后台任务启动，脚本见 scripts\start-redis.ps1）
& F:\ideaWorkspace\fun-campus\scripts\start-redis.ps1
& F:\ideaWorkspace\.tools\redis\redis-cli.exe ping   # PONG
```

已初始化数据：`fc_portal` 共 80 张表，`activity` 约 5 万行。

---

## 4. DSH 侧的四个硬约束（都是实测踩出来的）

### 4.1 沙箱拦截命名管道 → Node 构建 / Mockito 附加失败

`workspace-write` 下，程序无法打开命名管道，`child_process.spawn`（默认 `stdio:'pipe'`）会 `EPERM`。典型报错：

- Vite：`Error: spawn EPERM ... esbuild/lib/main.js`
- Mockito：`Could not self-attach to current VM using external process`

处理：

- Node 构建类命令 → `danger-full-access`；
- JVM 自附加 → `.mvn/maven.config` 里的 `-Djdk.attach.allowAttachSelf=true`（已修，无需再放宽）。

### 4.2 工具调用结束后，`Start-Process` 起的进程会被回收

所以 Redis、后端这类常驻服务要用 DSH 的**后台任务**（`run_in_background: true`），而不是 `Start-Process`。脚本已按前台方式编写，DSH 后台任务即可保活。

### 4.3 工作区外写入被拒绝

日志目录、上传目录、临时目录都必须在 `F:\ideaWorkspace` 内。已用 `--localPath`、`$env:TEMP` 修正。

### 4.4 没有 Java / Vue 的 LSP

`lsp_diagnostics` 的 provider 是闭合目录（TypeScript / Go / Python / C / C++ / Rust），对 `.java`、`.vue` 直接返回：

```
no configured diagnostics provider for extension .java
```

替代方案：

```powershell
# Java：编译即诊断（错误行过滤，退出码 0/1）
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\java-check.ps1 -Module fun-campus-funcampus

# Vue：生产构建 + ESLint
npm run build:prod
npx eslint src --ext .js,.vue
```

---

## 5. 一键自检

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\dsh-toolchain-check.ps1
```

检查 25 项：JDK、Maven、本地仓库、Mockito 配置、MySQL 端口与库表、Redis PING、后端端口与 OpenAPI、Node/npm、两端依赖与产物、JMeter 与压测计划、Git、Edge/puppeteer，以及 DSH 工具能力映射。全绿退出码 0。

可用参数（默认值即本机现状）：

| 参数 | 默认 |
|------|------|
| `-MysqlExe` | `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe` |
| `-MysqlPass` | `Qw020829@qazwsx` |
| `-MysqlDb` | `fc_portal` |
| `-RedisHome` | `F:\ideaWorkspace\.tools\redis` |
| `-BackendPort` | `1024` |

---

## 6. 新增文件

| 文件 | 作用 |
|------|------|
| `.mvn\maven.config` | 固定 Mockito 自附加参数，让裸奔 `mvn test` 在 DSH 沙箱可用 |
| `scripts\dsh-toolchain-check.ps1` | 工具链自检（25 项） |
| `scripts\start-backend.ps1` | 带 `--localPath` 启动后端 |
| `scripts\start-redis.ps1` | 前台启动 Redis，供 DSH 后台任务保活 |
| `scripts\java-check.ps1` | Java 编译诊断，替代缺失的 Java LSP |
| `docs\DSH开发环境工具链.md` | 本文档 |

工具本体（不属于仓库）：`F:\ideaWorkspace\.tools\redis`（便携版 Redis）、`F:\ideaWorkspace\.tools\knife4j.png`（E2E 截图样例）。

---

## 7. 排障速查

| 现象 | 原因 | 处理 |
|------|------|------|
| `spawn EPERM` | 沙箱拦截命名管道 | `sandbox_permissions: danger-full-access` |
| `Could not initialize plugin: MockMaker` | Mockito 无法自附加 | 保留 `.mvn\maven.config`；或命令行加 `-DargLine=-Djdk.attach.allowAttachSelf=true` |
| `Access is denied`（esbuild 临时文件） | 系统 TEMP 清理受限 | `$env:TEMP` 指到工作区 |
| `FileNotFoundException: \home\logs\...` | 日志目录落到工作区外 | 启动加 `--localPath=...` |
| `Unable to connect to Redis ... 6379` | Redis 未启动 / 进程被回收 | 用后台任务运行 `scripts\start-redis.ps1` |
| `no configured diagnostics provider` | DSH LSP 不支持该扩展名 | Java 用 `java-check.ps1`，Vue 用构建/ESLint |
| 脚本报「未对文件进行数字签名」 | 执行策略限制 | `powershell.exe -ExecutionPolicy Bypass -File` |
| 脚本中文乱码 / 解析报错 | PS 5.1 按 ANSI 读无 BOM 文件 | 存成 UTF-8 with BOM |

---

## 8. 让 DSH 开箱即知：AGENTS.md

DSH 启动时会自动注入三层 `AGENTS.md`（首个请求加载，文件变更会刷新）：

| 层级 | 文件 | 作用 |
|------|------|------|
| 用户级 | `C:\Users\Administrator\.dsh\AGENTS.md` | 本机所有工作区通用：JDK/Maven/Node/MySQL/Redis/JMeter 路径、PS 5.1 与沙箱铁律 |
| 工作区级 | `F:\ideaWorkspace\AGENTS.md` | `F:\ideaWorkspace` 下各仓库的速查与入口 |
| 项目级 | `F:\ideaWorkspace\fun-campus\AGENTS.md` | 本仓库命令、模块、5 个项目专属坑 |

规则：`.git` 标记项目根，候选文件为 `AGENTS.md` / `CLAUDE.md`，可用 `AGENTS.local.md` / `CLAUDE.local.md` 做本地覆盖。因此**新增工具只需改这三处之一 + 自检脚本**，新会话与子代理都会直接知道，不用再现场 `where`。

实测：文件写入后当前会话立刻出现注入提示；新建子代理在禁止读文件的前提下，能直接答出 MySQL 路径、`danger-full-access` 原因、`--localPath` 原因。

> PATH 说明：改用户 PATH 对**正在运行**的 DSH 不生效（子进程继承启动时的环境），需重启 DSH。因此项目内统一用绝对路径；若确实想要 `mysql` / `redis-cli` 直接可用，重启前把
> `C:\Program Files\MySQL\MySQL Server 8.0\bin` 与 `F:\ideaWorkspace\.tools\redis` 加入用户 PATH。

---

## 9. 后续可选项

1. **Java LSP**：当前 DSH 的 `lsp-diagnostics` 插件闭源支持范围不含 Java；若要真正的跳转/补全，需要另装支持 Java 的 DSH 插件或外部 LSP 客户端，暂以 `mvn` 编译诊断兜底。
2. **Redis 常驻**：便携版适合「按会话启动」；要做成开机自启，可在管理员 PowerShell 执行 `redis-server --service-install <conf>`（需写系统服务，DSH 会话内不做）。
3. **MySQL 客户端入 PATH**：目前用绝对路径；如需 `mysql` 直接可用，把 `C:\Program Files\MySQL\MySQL Server 8.0\bin` 加进用户 PATH。
4. **Playwright**：本机只有 Firefox 内核；如需 Chromium 多浏览器矩阵，`npx playwright install chromium`（需联网）。
