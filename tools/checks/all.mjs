#!/usr/bin/env node
// 统一门禁入口：node tools/checks/all.mjs [--only=agents,docs] [--json] [--strict-warnings]
// 退出码 0 = 全部门禁通过；1 = 至少一条失败。
import { fileURLToPath, pathToFileURL } from 'node:url';
import path from 'node:path';

const HERE = path.dirname(fileURLToPath(import.meta.url));

const CHECKS = [
  ['agents', 'AGENTS.md 操作手册完整且可发现'],
  ['boundaries', '模块依赖矩阵与跨模块引用'],
  ['java', 'Java 结构 / 错误处理 / 静态禁区'],
  ['docs', '文档与 ADR 完整性、链接有效性'],
  ['contract', 'OpenAPI 契约快照'],
  ['sql', '数据库脚本规范'],
  ['secrets', '配置中的明文凭据'],
  ['commits', '提交信息规范（需 --range=base..head）'],
];

function parseArgs(argv) {
  const opts = { only: null, json: false, range: null, live: false, quiet: false, updateLegacy: false };
  for (const arg of argv) {
    if (arg === '--json') opts.json = true;
    else if (arg === '--live') opts.live = true;
    else if (arg === '--update-legacy') opts.updateLegacy = true;
    else if (arg === '--quiet') opts.quiet = true;
    else if (arg.startsWith('--only=')) opts.only = arg.slice(7).split(',').filter(Boolean);
    else if (arg.startsWith('--range=')) opts.range = arg.slice(8);
    else if (arg === '--help' || arg === '-h') {
      console.log('usage: node tools/checks/all.mjs [--only=agents,docs] [--range=base..head] [--live] [--json]');
      process.exit(0);
    } else {
      console.error(`unknown argument: ${arg}`);
      process.exit(2);
    }
  }
  return opts;
}

const opts = parseArgs(process.argv.slice(2));
const selected = CHECKS.filter(([id]) => !opts.only || opts.only.includes(id));
const results = [];

for (const [id, title] of selected) {
  const started = Date.now();
  const mod = await import(pathToFileURL(path.join(HERE, `${id}.mjs`)).href);
  try {
    const failures = (await mod.run(opts)) || [];
    results.push({ id, title, failures, ms: Date.now() - started });
  } catch (error) {
    results.push({ id, title, failures: [`检查本身崩溃：${error.message}`], ms: Date.now() - started });
  }
}

if (opts.json) {
  console.log(JSON.stringify(results, null, 2));
} else {
  for (const r of results) {
    const ok = r.failures.length === 0;
    console.log(`${ok ? 'PASS' : 'FAIL'}  ${r.id.padEnd(12)} ${r.title}  (${r.ms}ms)`);
    for (const f of r.failures.slice(0, 30)) console.log(`      - ${f}`);
    if (r.failures.length > 30) console.log(`      ... 其余 ${r.failures.length - 30} 条省略`);
  }
  const failed = results.filter((r) => r.failures.length);
  console.log(`\n${results.length - failed.length}/${results.length} 项门禁通过`);
}

process.exit(results.some((r) => r.failures.length) ? 1 : 0);
