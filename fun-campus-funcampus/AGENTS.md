# AGENTS.md · fun-campus-funcampus

## 职责

校园业务主模块（`com.akkkka.admin.module.business.funcampus`）：
活动与排期、报名、订单/退款、签到、审核、评价、评论、收藏、分享、社团、学分申请、
门户用户与门户登录、AI 查询端口实现、支付业务端口实现。

## 边界

- 允许依赖：`fun-campus-core`、`fun-campus-support-base`、`fun-campus-support-log`、
  `fun-campus-support-feature`、`fun-campus-system`、`fun-campus-support-ai`、`fun-campus-support-pay`。
- 禁止：引用 `fun-campus-support-pay-mock`；直接操作支付/账本表；把技术能力写进业务 service（走 support 模块）。
- 每个子域固定五层：`controller / service / manager / dao / domain`；校验逻辑放 `XxxValidator`。
- `@Transactional` 只标 service 的 public 方法；回调/签到/报名入口必须幂等（唯一键或 CAS）。
- 新增业务子域时：建包 → 写 `controller/service/manager/dao/domain` → 补测试 → 若暴露 HTTP 则更新契约快照。

## 关键入口

- 活动状态：`activityWithSchedule/job`（Scan/Update 两个任务）与 `ActivityStatusCacheManager`。
- 付费报名：`activityOrder/service` + `activityOrder/port/*Impl`（对接支付模块的端口）。
- 门户登录：`portalLogin`；学生端接口统一 `/portal/**`。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-funcampus -am test
```
