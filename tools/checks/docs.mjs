// 文档门禁：ADR 有编号、有结构、有索引；文档里的相对链接不能指向不存在的文件。
import fs from 'node:fs';
import path from 'node:path';
import { abs, rel, walk } from './lib.mjs';

const REQUIRED_DOCS = [
  'docs/architecture.md',
  'docs/conventions.md',
  'docs/contracts.md',
  'docs/adr/README.md',
];

// 允许中英文章节名：本仓库历史 ADR 是中文，adr-tools 默认模板是英文。
// 成对出现即可，不要求全篇统一（迁移期会出现混写）。
const ADR_SECTIONS = [
  ['## 状态', '## Status'],
  ['## 背景', '## Context'],
  ['## 决策', '## Decision'],
  ['## 后果', '## Consequences'],
];
// adr-tools 写的是裸 `Accepted` 一行；本仓库历史写法是 `已接受（2026-11-30）`。
const ADR_STATUS =
  /^## (?:状态|Status)\s*\n+\s*(?:\*\*|__)?\s*(提议|已接受|已废弃|已取代|Proposed|Accepted|Deprecated|Superseded)/m;
// 命名：YYYYMMDD-NNNN-kebab-case.md
// 日期段给 log4brains 排序，NNNN 段保留决策序列并供本文件校验连续性。
const ADR_FILE = /^(\d{8})-(\d{4})-([a-z0-9][a-z0-9-]*)\.md$/;

const LINK = /!?\[[^\]]*\]\(([^)]+)\)/g;

function localLinks(file) {
  const text = fs.readFileSync(file, 'utf8');
  const base = path.dirname(file);
  const links = [];
  for (const match of text.matchAll(LINK)) {
    let target = match[1].trim();
    if (target.startsWith('<')) target = target.slice(1, target.indexOf('>'));
    if (/^(https?:|mailto:|tel:|data:|#)/i.test(target)) continue;
    target = target.split('#')[0].split('?')[0];
    if (!target || target.includes('{{') || target.includes('*')) continue;
    links.push({ target, resolved: path.resolve(base, decodeURIComponent(target)) });
  }
  return links;
}

export async function run() {
  const failures = [];

  for (const doc of REQUIRED_DOCS) {
    if (!fs.existsSync(abs(doc))) failures.push(`缺少必备文档：${doc}`);
  }

  const adrDir = abs('docs/adr');
  if (fs.existsSync(adrDir)) {
    const files = fs
      .readdirSync(adrDir)
      .filter((f) => f.endsWith('.md') && f.toLowerCase() !== 'readme.md')
      .sort();
    for (const file of files) {
      if (!ADR_FILE.test(file)) {
        failures.push(`docs/adr/${file}: 命名必须是 YYYYMMDD-NNNN-kebab-case.md`);
      }
    }

    // 连续性按 NNNN 判断，而不是按文件名排序——日期前缀变化不应打乱决策序列。
    const numbered = files
      .map((file) => ({ file, match: ADR_FILE.exec(file) }))
      .filter((entry) => entry.match)
      .map(({ file, match }) => ({ file, date: match[1], n: Number(match[2]) }))
      .sort((a, b) => a.n - b.n);

    numbered.forEach(({ file, date, n }, index) => {
      const month = Number(date.slice(4, 6));
      const day = Number(date.slice(6, 8));
      if (month < 1 || month > 12 || day < 1 || day > 31) {
        failures.push(`docs/adr/${file}: 日期段 ${date} 不是合法日期`);
      }
      if (n !== index + 1) {
        failures.push(
          `docs/adr/${file}: ADR 编号必须从 0001 连续递增（期望 ${String(index + 1).padStart(4, '0')}）`
        );
      }
      const text = fs.readFileSync(path.join(adrDir, file), 'utf8');
      for (const aliases of ADR_SECTIONS) {
        if (!aliases.some((section) => text.includes(section))) {
          failures.push(`docs/adr/${file}: 缺少章节「${aliases[0]}」（或英文 ${aliases[1].slice(3)}）`);
        }
      }
      if (!ADR_STATUS.test(text)) {
        failures.push(
          `docs/adr/${file}: 「## 状态」必须是 提议 / 已接受 / 已废弃 / 已取代（或 Proposed / Accepted / Deprecated / Superseded）`
        );
      }
      if (!/^# .+/m.test(text)) failures.push(`docs/adr/${file}: 缺少一级标题`);
    });

    const indexPath = path.join(adrDir, 'README.md');
    if (fs.existsSync(indexPath)) {
      const index = fs.readFileSync(indexPath, 'utf8');
      for (const file of files) {
        if (!index.includes(file)) failures.push(`docs/adr/README.md: 索引缺少 ${file}`);
      }
    }
  }

  // 文档相对链接有效性（README + docs + 根 AGENTS.md）
  const markdownFiles = [
    abs('README.md'),
    abs('AGENTS.md'),
    abs('DEVELOPMENT.md'),
    ...walk('docs', (f) => f.endsWith('.md')),
  ].filter((f) => fs.existsSync(f));
  for (const file of markdownFiles) {
    for (const { target, resolved } of localLinks(file)) {
      if (!fs.existsSync(resolved)) {
        failures.push(`${rel(file)}: 链接目标不存在 → ${target}`);
      }
    }
  }

  return failures;
}
