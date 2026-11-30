# AGENTS.md · smart-admin-web（管理端）

## 职责

Vue 3 + Vite + Ant Design Vue 管理端：活动管理、报名/订单、审核、支付对账、系统管理。
入口 `src/main.js`，路由 `src/router`，请求层 `src/api`，页面 `src/views`，公共组件 `src/components`。

## 边界

- 页面（`src/views`）只能通过 `/@/api/**` 调后端，禁止直接 `import axios`（`boundaries` 门禁强制）。
- `src/api` 不得 import `src/views` 下的任何文件。
- 跨页面复用逻辑放 `src/store` 或 `src/components`，不要从别的 view 里 import。
- 接口字段以 `schemas/openapi.json` 为准；后端字段改了，前端 api 层与页面要同步。

## 验证命令

```powershell
cd smart-admin-web
npm run lint            # ESLint 零 error
scripts\fc.ps1 format:web   # 只检查改动文件的 Prettier（从仓库根执行）
npm run build:prod      # 需要 danger-full-access
```

## 局部禁忌

- 不提交 `dist/`、`node_modules/`。
- 不新增未在 `package.json` 声明的依赖（当前环境无法安装新包）。
- 不一次性格式化全仓库：格式整理单独 PR。
