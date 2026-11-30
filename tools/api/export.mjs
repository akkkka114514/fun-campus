#!/usr/bin/env node
// 从运行中的后端导出 OpenAPI 快照：
//   node tools/api/export.mjs [url] [out]
//   node tools/api/export.mjs --from <openapi.json> [out]   # 离线：用测试导出的接口文档
// 快照只保留稳定信息（键排序、去掉 servers），以便在 CI 中做漂移检测。
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { normalize, stringify } from './normalize.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(HERE, '..', '..');
const args = process.argv.slice(2);
const fromIndex = args.indexOf('--from');
const fromFile = fromIndex >= 0 ? args[fromIndex + 1] : null;
if (fromIndex >= 0) args.splice(fromIndex, 2);
const url = args[0] || process.env.API_DOCS_URL || 'http://127.0.0.1:1024/v3/api-docs';
const out = args[1] || path.join(ROOT, 'schemas', 'openapi.json');

try {
  let spec;
  if (fromFile) {
    spec = JSON.parse(fs.readFileSync(path.resolve(ROOT, fromFile), 'utf8'));
  } else {
    const response = await fetch(url, { signal: AbortSignal.timeout(15000) });
    if (!response.ok) throw new Error(`HTTP ${response.status} ${response.statusText}`);
    spec = await response.json();
  }
  if (!spec.paths || Object.keys(spec.paths).length === 0) throw new Error('接口文档里没有任何 path');
  fs.mkdirSync(path.dirname(out), { recursive: true });
  fs.writeFileSync(out, stringify(normalize(spec)), 'utf8');
  const count = Object.keys(spec.paths).length;
  const operations = Object.values(spec.paths).reduce(
    (sum, methods) => sum + Object.keys(methods).filter((m) => m !== 'parameters').length,
    0,
  );
  console.log(`已写入 ${path.relative(ROOT, out)}：${count} 个 path / ${operations} 个接口`);
} catch (error) {
  console.error(`导出失败：${error.message}`);
  console.error(`请先启动后端（scripts/fc.ps1 dev:backend），或传入自定义地址：node tools/api/export.mjs <url>`);
  process.exit(1);
}
