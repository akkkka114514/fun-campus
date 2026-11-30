#!/usr/bin/env node
// 提交信息校验 CLI，供 .githooks/commit-msg 与 CI 使用：
//   node tools/checks/commit-msg.mjs <path-to-message-file>
// 退出码 1 表示不合规，错误信息直接展示给提交者。
import fs from 'node:fs';
import { validate } from './commits.mjs';

const file = process.argv[2];
if (!file) {
  console.error('usage: node tools/checks/commit-msg.mjs <message-file>');
  process.exit(2);
}

const message = fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '');
const problems = validate(message);
if (problems.length) {
  console.error('\n提交信息不符合 Conventional Commits：');
  for (const problem of problems) console.error(`  - ${problem}`);
  console.error('\n格式：type(scope): 中文摘要');
  console.error('type ∈ feat/fix/docs/style/refactor/perf/test/build/ci/chore/revert');
  console.error('示例：fix(activity): 修复报名截止后仍可提交的问题\n');
  process.exit(1);
}
