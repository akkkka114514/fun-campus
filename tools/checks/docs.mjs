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

const ADR_SECTIONS = ['## 状态', '## 背景', '## 决策', '## 后果'];
const ADR_STATUS = /^## 状态\s*\n+\s*(提议|已接受|已废弃|已取代|Proposed|Accepted|Deprecated|Superseded)/m;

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
      .filter((f) => f.endsWith('.md') && f !== 'README.md')
      .sort();
    const numbers = files.map((f) => Number(/^(\d{4})-/.exec(f)?.[1] ?? NaN));
    files.forEach((file, index) => {
      if (!/^\d{4}-[a-z0-9][a-z0-9-]*\.md$/.test(file)) {
        failures.push(`docs/adr/${file}: 命名必须是 NNNN-kebab-case.md`);
      }
      if (numbers[index] !== index + 1) {
        failures.push(`docs/adr/${file}: ADR 编号必须从 0001 连续递增（期望 ${String(index + 1).padStart(4, '0')}）`);
      }
      const text = fs.readFileSync(path.join(adrDir, file), 'utf8');
      for (const section of ADR_SECTIONS) {
        if (!text.includes(section)) failures.push(`docs/adr/${file}: 缺少章节「${section}」`);
      }
      if (!ADR_STATUS.test(text)) {
        failures.push(`docs/adr/${file}: 「## 状态」必须是 提议 / 已接受 / 已废弃 / 已取代 之一`);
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
