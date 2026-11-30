# AGENTS.md · fun-campus-app（学生端）

## 职责

uni-app（Vue 3）学生端：活动浏览、报名、签到、我的活动、AI 助手。可构建 H5 / App / 微信小程序。
入口 `src/pages`，请求层 `src/api`，状态 `src/store`，工具 `src/utils`。

## 边界

- 只调用 `/portal/**` 接口；后台接口（`/backend/**`）不可用。
- 请求统一走 `src/api`，页面不直接拼 URL。
- 学生端没有 ESLint/Prettier 门禁，改动以「构建通过 + 人工 review」为准。
- 与 H5 平台相关的兼容代码放 `src/utils`，不要散落在页面里。

## 验证命令

```powershell
cd fun-campus-app
npm run build:h5      # 需要 danger-full-access，必要时把 TEMP 指到工作区
```

## 局部禁忌

- 不提交 `dist/`、`node_modules/`。
- 不升级 `@dcloudio/*` 版本（需与 HBuilderX/编译器配套）。
