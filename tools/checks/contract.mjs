// 契约门禁：schemas/openapi.json 是接口的机器可读事实来源。
// 默认离线校验快照本身；--live 时与运行中的 /v3/api-docs 做全量比对。
import fs from 'node:fs';
import { abs } from './lib.mjs';
import { diffPaths, stringify } from '../api/normalize.mjs';

const SNAPSHOT = 'schemas/openapi.json';
const LIVE_URL = process.env.API_DOCS_URL || 'http://127.0.0.1:1024/v3/api-docs';

export async function run(opts = {}) {
  const failures = [];
  const file = abs(SNAPSHOT);
  if (!fs.existsSync(file)) {
    return [`缺少契约快照 ${SNAPSHOT}（启动后端后执行 fc api:update）`];
  }

  let spec;
  try {
    spec = JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch (error) {
    return [`${SNAPSHOT} 不是合法 JSON：${error.message}`];
  }

  if (!/^3\./.test(String(spec.openapi))) failures.push(`${SNAPSHOT}: openapi 版本必须是 3.x`);
  const paths = Object.keys(spec.paths || {});
  if (paths.length < 20) failures.push(`${SNAPSHOT}: 只有 ${paths.length} 个 path，疑似被截断`);
  for (const [route, operations] of Object.entries(spec.paths || {})) {
    if (!route.startsWith('/')) failures.push(`${SNAPSHOT}: path 必须以 / 开头 → ${route}`);
    for (const [method, operation] of Object.entries(operations)) {
      if (!['get', 'post', 'put', 'patch', 'delete', 'head', 'options', 'trace'].includes(method)) continue;
      if (!operation.responses || Object.keys(operation.responses).length === 0) {
        failures.push(`${SNAPSHOT}: ${method.toUpperCase()} ${route} 没有 responses`);
      }
    }
  }

  if (opts.live) {
    try {
      const response = await fetch(LIVE_URL, { signal: AbortSignal.timeout(8000) });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const live = await response.json();
      fs.writeFileSync(abs('tmp/openapi-live.json'), stringify(live), 'utf8');
      if (stringify(live) !== stringify(spec)) {
        failures.push(...diffPaths(spec, live));
        if (failures.length === 0) failures.push('接口契约与服务端不一致：请执行 fc api:update 后提交 schemas/openapi.json');
      }
    } catch (error) {
      failures.push(`无法读取运行中的接口文档（${LIVE_URL}）：${error.message}`);
    }
  }

  return failures;
}
