// 模块边界门禁：依赖矩阵即架构。改矩阵 = 改架构，必须同步改本文件并在 docs/adr 留记录。
// 规则：
//   1. 每个模块 pom 里声明的 fun-campus-* 依赖，必须与下方矩阵完全一致（多一条、少一条都失败）。
//   2. 源码 import 不得越过模块边界（例如 support-* 引用 admin.*，core 引用任何业务/支撑模块）。
//   3. 前端的分层：views 不得绕过 api 层直接 import axios；api 层不得引用 views 组件。
import fs from 'node:fs';
import path from 'node:path';
import { abs, readText, readModules, rel, walk } from './lib.mjs';

/** 唯一权威的模块依赖矩阵（被谁依赖 → 只能依赖谁） */
const MATRIX = {
  'fun-campus-core': [],
  'fun-campus-support-base': ['fun-campus-core'],
  'fun-campus-support-log': ['fun-campus-core', 'fun-campus-support-base'],
  'fun-campus-support-feature': ['fun-campus-support-base'],
  'fun-campus-support-pay': ['fun-campus-core', 'fun-campus-support-feature'],
  'fun-campus-support-pay-mock': ['fun-campus-support-pay'],
  'fun-campus-support-ai': ['fun-campus-support-base'],
  'fun-campus-system': [
    'fun-campus-core',
    'fun-campus-support-base',
    'fun-campus-support-log',
    'fun-campus-support-feature',
  ],
  'fun-campus-funcampus': [
    'fun-campus-core',
    'fun-campus-support-base',
    'fun-campus-support-log',
    'fun-campus-support-feature',
    'fun-campus-system',
    'fun-campus-support-ai',
    'fun-campus-support-pay',
  ],
  'fun-campus-admin': [
    'fun-campus-system',
    'fun-campus-funcampus',
    'fun-campus-core',
    'fun-campus-support-base',
    'fun-campus-support-log',
    'fun-campus-support-feature',
    'fun-campus-support-ai',
    'fun-campus-support-pay',
    'fun-campus-support-pay-mock',
  ],
};

function declaredDeps(moduleDir) {
  const pom = path.join(abs(moduleDir), 'pom.xml');
  if (!fs.existsSync(pom)) return null;
  const xml = fs.readFileSync(pom, 'utf8');
  const deps = new Set();
  for (const block of xml.matchAll(/<dependency>([\s\S]*?)<\/dependency>/g)) {
    const artifact = /<artifactId>([^<]+)<\/artifactId>/.exec(block[1]);
    if (artifact && artifact[1].startsWith('fun-campus-')) deps.add(artifact[1].trim());
  }
  deps.delete(path.basename(moduleDir));
  return [...deps].sort();
}

/** 包前缀 → 只允许哪些模块出现该 import */
const IMPORT_RULES = [
  { prefix: 'com.akkkka.admin.module.business', allowed: ['fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.admin.module.system', allowed: ['fun-campus-system', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.pay', allowed: ['fun-campus-support-pay', 'fun-campus-support-pay-mock', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.ai', allowed: ['fun-campus-support-ai', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.file', allowed: ['fun-campus-support-feature', 'fun-campus-support-pay', 'fun-campus-system', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.message', allowed: ['fun-campus-support-feature', 'fun-campus-support-pay', 'fun-campus-system', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.operatelog', allowed: ['fun-campus-support-log', 'fun-campus-system', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.loginlog', allowed: ['fun-campus-support-log', 'fun-campus-system', 'fun-campus-funcampus', 'fun-campus-admin'] },
  { prefix: 'com.akkkka.module.support.changelog', allowed: ['fun-campus-support-log', 'fun-campus-system', 'fun-campus-funcampus', 'fun-campus-admin'] },
];

export async function run() {
  const failures = [];
  const modules = readModules();
  const unknown = modules.filter((m) => !MATRIX[m]);
  if (unknown.length) {
    failures.push(`pom.xml 新增了未登记依赖规则的模块：${unknown.join(', ')}（请更新 tools/checks/boundaries.mjs 的 MATRIX）`);
  }

  // 1) 声明的模块依赖 == 矩阵
  for (const module of modules) {
    const declared = declaredDeps(module);
    if (!declared) continue;
    const expected = [...(MATRIX[module] || [])].sort();
    const missing = expected.filter((d) => !declared.includes(d));
    const extra = declared.filter((d) => !expected.includes(d));
    if (missing.length) failures.push(`${module}/pom.xml 缺少矩阵要求的依赖：${missing.join(', ')}`);
    if (extra.length) failures.push(`${module}/pom.xml 存在矩阵未允许的模块依赖：${extra.join(', ')}（先在 ADR 里说明，再改 MATRIX）`);
  }

  // 2) import 越界
  for (const module of modules) {
    const src = path.join(abs(module), 'src', 'main', 'java');
    if (!fs.existsSync(src)) continue;
    for (const file of walk(src, (f) => f.endsWith('.java'))) {
      const text = fs.readFileSync(file, 'utf8');
      for (const match of text.matchAll(/^\s*import\s+(?:static\s+)?([\w.]+);/gm)) {
        const imp = match[1];
        for (const rule of IMPORT_RULES) {
          if (!imp.startsWith(rule.prefix)) continue;
          if (!rule.allowed.includes(module)) {
            failures.push(`${rel(file)}: ${module} 不允许 import ${imp}`);
          }
        }
      }
    }
  }

  // 3) 前端分层
  const webSrc = abs('smart-admin-web/src');
  const apiDir = path.join(webSrc, 'api');
  if (fs.existsSync(apiDir)) {
    for (const file of walk(apiDir, (f) => /\.(js|vue)$/.test(f))) {
      const text = fs.readFileSync(file, 'utf8');
      for (const match of text.matchAll(/from\s+['"]([^'"]*\/views\/[^'"]*)['"]/g)) {
        failures.push(`${rel(file)}: api 层不允许反向依赖 views（${match[1]}）`);
      }
    }
    for (const file of walk(webSrc, (f) => f.endsWith('.vue'))) {
      if (!file.includes(`${path.sep}views${path.sep}`)) continue;
      const text = fs.readFileSync(file, 'utf8');
      if (/from\s+['"]axios['"]/.test(text)) {
        failures.push(`${rel(file)}: 页面禁止直接 import axios，请走 /@/api 层`);
      }
    }
  }

  return failures;
}
