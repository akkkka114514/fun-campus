// AGENTS.md 门禁：操作手册存在、结构完整、引用的路径真实存在、每个模块都有局部约定。
import fs from 'node:fs';
import path from 'node:path';
import { abs, readModules } from './lib.mjs';

const ROOT_SECTIONS = [
  '## 0. 30 秒上手',
  '## 1. 技术栈与版本',
  '## 2. 目录地图',
  '## 3. 唯一命令入口',
  '## 4. 模块边界',
  '## 5. 编码约定',
  '## 6. 禁区',
  '## 7. 完成定义（DoD）',
  '## 8. 门禁与故障处理',
];

const PATH_TOKEN = /`((?:scripts|docs|tools|schemas|sql_script|\.github)\/[^`\s]+)`/g;

export async function run() {
  const failures = [];
  const rootAgents = abs('AGENTS.md');
  if (!fs.existsSync(rootAgents)) {
    return ['缺少根 AGENTS.md'];
  }
  const text = fs.readFileSync(rootAgents, 'utf8');
  for (const section of ROOT_SECTIONS) {
    if (!text.includes(section)) failures.push(`AGENTS.md: 缺少章节「${section}」`);
  }
  if (!text.includes('node tools/checks/all.mjs')) {
    failures.push('AGENTS.md: 必须包含一条门禁命令（node tools/checks/all.mjs）');
  }

  for (const match of text.matchAll(PATH_TOKEN)) {
    const target = match[1].replace(/[，。；、,.)）]+$/, '');
    if (!fs.existsSync(abs(target))) failures.push(`AGENTS.md: 引用的路径不存在 → ${target}`);
  }

  for (const module of readModules()) {
    const file = path.join(abs(module), 'AGENTS.md');
    if (!fs.existsSync(file)) {
      failures.push(`${module}/AGENTS.md: 缺少模块级 AGENTS.md（职责 / 边界 / 验证命令）`);
      continue;
    }
    const local = fs.readFileSync(file, 'utf8');
    if (!local.includes('## 职责')) failures.push(`${module}/AGENTS.md: 缺少「## 职责」`);
    if (!local.includes('## 边界')) failures.push(`${module}/AGENTS.md: 缺少「## 边界」`);
    if (!local.includes(module)) failures.push(`${module}/AGENTS.md: 未出现模块名 ${module}`);
  }

  return failures;
}
