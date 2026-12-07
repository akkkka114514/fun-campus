# ADR-0008：语义分析下沉到 CI —— SpotBugs / PMD / Error Prone，本地门禁保持零依赖

## 状态

已接受（2026-12-07 起实施 L2）。L1（Error Prone + NullAway）待单模块验证；SARIF 上传 code scanning 待首次 CI 运行确认。

## 背景

[ADR-0004](./20261130-0004-offline-quality-gates.md) 已接受「自研 Node 检查」这一取舍，并写明其代价：
没有完整 AST、没有字节码级分析、没有自动修复。该 ADR 的退出条件是
**「当 CI 能稳定访问 Maven Central/npm 时」**按 Spotless → Checkstyle → ArchUnit 顺序迁移。

现状变化：CI 是 GitHub 托管的 `ubuntu-latest`（见 `.github/workflows/ci.yml`），
可稳定访问 Maven Central；仓库为公开仓库，因此 GitHub code scanning 免费。
即 ADR-0004 的退出条件**在 CI 侧已经成立**，只是尚未动用。

而本地约束**没有变化**，且比 0004 记录时更明确：

- `~/.m2` 在沙箱下不可写（`workspace-write` 只能写工作区）；
- 本机 shell 直连 Maven Central / npm / PyPI / GitHub 全部失败（实测 HEAD 请求断连）；
- 未安装 Docker，无法用镜像方式跑 Qodana / SonarQube；
- 后端 951 个 `.java` 文件，`tools/checks/java.mjs` 现有 5 条正则 + 包路径规则，
  无法发现 NPE、资源泄漏、吞异常、`double` 算钱、事务边界等语义问题。

候选方案：

1. **本地引入 SpotBugs/PMD/Error Prone 并接入 `fc check`** → 不可行：`.m2` 不可写 + 无外网，
   `mvn` 无法解析新插件；且会把 2 秒的离线门禁变成不可执行的门禁。
2. **在 CI 增一个 `static-analysis` job，本地依赖清单不变**（本方案）→ 本地仍然离线可跑，
   CI 拿语义能力。
3. **只上 SaaS AI 评审（CodeRabbit 等）** → 能补语义，但不产出 SARIF、不进 code scanning、
   无法 ratchet 存量，且对公开仓库以外的代码有外发顾虑。作为补充而非替代。
4. 维持现状，只靠人工 review → 与 ADR-0006「机械门禁」相悖。

## 决策

**在 CI 增加独立的 `static-analysis` job，分三层：L1/L2 阻塞「新增」，L3 只评论。**

本地 `fc check` 的规则与耗时**完全不变**，不新增任何 Maven 插件依赖。

### L0 · 保持现状（不动）

`tools/checks/java.mjs` 的正则规则继续作为**本地唯一**门禁。它检查的是「项目特有约定」，
本就不是成熟工具能替代的（如 `controller` 命名、`@Resource` 注入）。

### L1 · 阻塞级：编译期语义检查（需先验证）

Error Prone + NullAway，挂在 `maven-compiler-plugin` 的 `compilerArgs`，**只在 CI 生效**：

```xml
<!-- fun-campus-core/pom.xml 试点，勿直接改根 pom -->
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <compilerArgs>
      <arg>-XDcompilePolicy=simple</arg>
      <arg>-Xplugin:ErrorProne</arg>
      <!-- JDK 21 必须：javac 内部包未导出 -->
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.main=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.model=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.processing=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED</arg>
      <arg>--add-exports=jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED</arg>
    </compilerArgs>
    <annotationProcessorPaths>
      <!-- 保留既有 lombok，见风险 R1 -->
      <path>
        <groupId>com.google.errorprone</groupId>
        <artifactId>error_prone_core</artifactId>
        <version>${error-prone.version}</version>
      </path>
      <path>
        <groupId>com.uber.nullaway</groupId>
        <artifactId>nullaway</artifactId>
        <version>${nullaway.version}</version>
      </path>
    </annotationProcessorPaths>
  </configuration>
</plugin>
```

版本：落地时以 Maven Central 最新稳定为准（CI 可查询），**不在本 ADR 中钉死**，
避免写出无法验证的版本号。

**范围控制**：初始只对 `fun-campus-core` 一个叶子模块开启，用
`-XepDisableAllChecks` + 显式 `-Xep:<Check>:ERROR` 白名单（先只开 NPE/资源/异常类），
避免 951 个文件一次性全红。

### L2 · 报告级：SpotBugs + PMD → SARIF → code scanning

独立 job，`continue-on-error: true`，结果上传 GitHub code scanning（公开仓库免费）：

- SpotBugs + `find-sec-bugs`：字节码级缺陷与安全问题，**不触碰 javac，与 Lombok 无冲突**；
- PMD：源码 AST 规范检查。**p3c 规则集需验证**：`p3c-pmd` 基于 PMD 6 API，
  若与 PMD 7 不兼容则锁定 `PMD 6.55.0 + p3c-pmd 2.1.1`，或用 PMD 7 内置 ruleset 替代。

产生的 SARIF 不进 `fc check`，只在 PR 里展示；等误报率稳定后，把**高频真问题**
转写成 `java.mjs` 或 Semgrep 规则——即「LLM/工具泛化发现 → 人工确认 → 固化为确定性规则」。

### L3 · 增量级：AI 评审（非阻塞）

优先级：CodeRabbit（公开仓库免费、零维护）> 自建 Qodo PR-Agent（可复用现有
`FUN_CAMPUS_AI_CHAT_API_KEY` 走 OpenAI 兼容协议）。只评论、不阻塞。

### 实施记录（2026-12-07）

已落地 **L2**（阻塞「新增」，存量不阻塞）：

- `pom.xml` 新增 opt-in profile `static-analysis`：SpotBugs 4.8.6.6 + find-sec-bugs 1.13.0、
  PMD 3.21.2（PMD 6.55）+ p3c-pmd 2.1.1，绑定 `process-classes`；
  开关 `static-analysis.failOnViolation`（默认 `false`）决定是否阻塞。
- 配置集中在 `tools/static-analysis/`：`spotbugs-exclude.xml`、`pmd-ruleset.xml`、`report.mjs`。
- 入口 `scripts\fc.ps1 static [-UpdateBaseline]`；ratchet 基线 `config/static-analysis-baseline.json`，
  比对逻辑 `tools/checks/static-analysis.mjs`（**不在 `fc check` 内**，保持门禁离线秒级）。
- CI 新增 `static-analysis` job：**已去掉 `continue-on-error`**，ratchet 判定新增即失败并阻塞合并；
  产物归档（两份 XML + SARIF + Markdown 报告）。
- 为让阻塞可持续，2026-12-07 剔除了 6 条纯风格 PMD 规则（javadoc 强制 401、全小写包名 299、
  @author 83、注释格式 55、枚举注释 36、集合容量 33）并豁免 `EI_EXPOSE_REP*`（402 条），
  基线从 PMD 1108 / SpotBugs 556 降到 **201 / 154**。
- 基线必须在 **LF 检出**（CI 同款）环境生成：PMD 的 `RemoveCommentedCodeRule` 对 CRLF 敏感，
  Windows 本地会少报，导致基线偏低。

尚未做：

- **L1**：Error Prone + NullAway（需先验证与 Lombok 1.18.46 的冲突）；
- **SARIF 上传 code scanning**：SpotBugs 已产出 `spotbugs.sarif.json`，但多模块目录如何喂给
  `upload-sarif` 需要一次真实 CI 运行确认，故本版先归档产物、不开 code scanning；
- **L3**：CodeRabbit / Qodo PR-Agent。

### 不做

- 本地引入 Docker 跑 Qodana/SonarQube：本机无 Docker，且 CI 内已通过 `services:`
  隐式使用容器（MySQL/Redis），本地再装一遍是重复投资。
- 容器化/CD：`Dockerfile`、`compose` 当前均不存在。CD 走 GitHub Actions 直出产物
  （jar / 前端 dist）即可，Docker 仅在部署目标确实需要时再引入。
- 替换 `tools/checks/java.mjs`：它承载的是项目特有约定，与 L1/L2 互补。

### 附带修复

`.github/workflows/ci.yml` 中 `MYSQL_ROOT_PASSWORD` 明文写死，且与本机 root 口令相同，
违反 ADR-0007 与第 6 节禁区。改为 `${{ secrets.CI_MYSQL_PASSWORD }}`，CI 内随机密码优先。

## 后果

**好处**

- 本地门禁仍 2 秒、离线、零依赖；CI 获得字节码/编译期语义能力。
- 公开仓库下 code scanning 免费，增量成本仅为 CI 分钟数（约 +2~5 分钟/次）。
- 与 ADR-0004 的退出条件衔接：先在 CI 侧补齐，不推翻已有决策。

**代价 / 风险**

| 编号 | 风险 | 应对 |
|------|------|------|
| R1 | **Lombok 1.18.46 与 Error Prone 冲突**（两者都改 javac 行为，`annotationProcessorPaths` 里已有 lombok） | P0 先在 `fun-campus-core` 单模块验证；崩溃或误报即**放弃 L1**，只保留 L2（SpotBugs/PMD 与 Lombok 无冲突） |
| R2 | 951 文件存量一次性全红 | 白名单 + 单模块试点 + L2 非阻塞；绝不 `--update-legacy` 式掩盖 |
| R3 | `.mvn/maven.config` 已有 `-DargLine=-Djdk.attach.allowAttachSelf=true`（Mockito） | 本方案只动 `compilerArgs`，不碰 `argLine`；**不修改该文件** |
| R4 | 新增 CI 依赖扩大供应链面 | 只用 Apache/LGPL 主流工具；版本统一在根 pom 属性管理 |
| R5 | `mvn test` 在 CI 变慢导致开发者绕过 | L1 只开单模块；L2/L3 永久 `continue-on-error` |

**回滚**

L1/L2 均为新增 job 与新增 plugin 配置，回滚 = 删除 `static-analysis` job 与对应
`<plugin>` 块，`fc check` 不受影响（本地从未依赖它们）。无数据迁移、无契约变更。

**验收（按第 7 节 DoD）**

1. `scripts\fc.ps1 check` 仍然全绿且 ≤2s（本地未引入新依赖）；
2. CI `static-analysis` job 首次运行产出 SARIF 且不阻塞任何 PR；
3. L1 试点模块编译通过，且能对 1 个**人为注入**的 NPE 样例报红（验证真的生效）；
4. `scripts\fc.ps1 verify` 与 `build` 不受影响。

**退出条件**

若 P0 验证发现 Error Prone 与本项目 Lombok/MapStruct 组合不可共存，
则本 ADR 收敛为「只做 L2 + L3」，并把 L1 标记为已废弃，等待 Lombok 上游修复后再评估。
