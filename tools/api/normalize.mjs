// OpenAPI 归一化：用于生成稳定快照和比对差异（键排序、去掉服务器地址等易变信息）。
export function normalize(value) {
  if (Array.isArray(value)) return value.map(normalize);
  if (value && typeof value === 'object') {
    const out = {};
    for (const key of Object.keys(value).sort()) {
      if (key === 'servers') continue;
      out[key] = normalize(value[key]);
    }
    return out;
  }
  return value;
}

export function stringify(spec) {
  return `${JSON.stringify(normalize(spec), null, 2)}\n`;
}

/** 对比两份 spec，返回人类可读的差异（最多 limit 条） */
export function diffPaths(expected, actual, limit = 20) {
  const failures = [];
  const expectedPaths = expected.paths || {};
  const actualPaths = actual.paths || {};
  for (const [route, methods] of Object.entries(expectedPaths)) {
    if (!actualPaths[route]) {
      failures.push(`快照有、服务端没有：${route}`);
      continue;
    }
    for (const method of Object.keys(methods)) {
      if (!actualPaths[route][method]) failures.push(`快照有、服务端没有：${method.toUpperCase()} ${route}`);
    }
  }
  for (const [route, methods] of Object.entries(actualPaths)) {
    if (!expectedPaths[route]) {
      failures.push(`服务端有、快照没有：${route}（若为有意新增，执行 fc api:update 并提交 schemas/openapi.json）`);
      continue;
    }
    for (const method of Object.keys(methods)) {
      if (!expectedPaths[route][method]) {
        failures.push(`服务端有、快照没有：${method.toUpperCase()} ${route}`);
      }
    }
  }
  return failures.slice(0, limit);
}
