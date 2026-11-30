// 提交信息门禁：Conventional Commits。fc.ps1 / CI 先把提交信息写入 tmp/commit-messages.txt
// （多条之间用 NUL 分隔），本检查只做纯文本校验，不依赖 git 子进程。
import fs from 'node:fs';
import { abs } from './lib.mjs';

const TYPES = [
  'feat',
  'fix',
  'docs',
  'style',
  'refactor',
  'perf',
  'test',
  'build',
  'ci',
  'chore',
  'revert',
];
const HEADER = new RegExp(`^(${TYPES.join('|')})(\\([a-z0-9][a-z0-9._-]*\\))?!?: .+$`);
const MAX_SUBJECT = 100;

export const MESSAGE_FILE = abs('tmp/commit-messages.txt');
export const LEGACY_FILE = abs('tools/checks/legacy-commits.json');

export function validate(message) {
  const problems = [];
  const trimmed = message.trim();
  if (!trimmed) return problems;
  const [header, ...rest] = trimmed.split(/\r?\n/);
  if (/^Merge (branch|pull request|remote)/.test(header)) return problems;
  if (/^Revert "/.test(header)) return problems;
  if (!HEADER.test(header)) {
    problems.push(`「${header}」不符合 type(scope): subject（type ∈ ${TYPES.join('/')}，冒号后必须有空格）`);
  }
  if (header.length > MAX_SUBJECT) {
    problems.push(`标题 ${header.length} 字符，超过 ${MAX_SUBJECT}，请压到一句话`);
  }
  if (rest.some((line) => line.length > 150)) {
    problems.push('正文存在超长行（>150 字符），请换行');
  }
  return problems;
}

export async function run() {
  if (!fs.existsSync(MESSAGE_FILE)) {
    console.log('提示：未找到 tmp/commit-messages.txt（仅校验显式传入范围），跳过提交信息检查');
    return [];
  }
  const raw = fs.readFileSync(MESSAGE_FILE, 'utf8').replace(/^\uFEFF/, '');
  const messages = raw.split('\u0000').map((m) => m.trim()).filter(Boolean);
  // 门禁引入前的历史提交：只登记在 legacy-commits.json 里的标题豁免，新增提交必须合规。
  const legacy = new Set(
    fs.existsSync(LEGACY_FILE) ? JSON.parse(fs.readFileSync(LEGACY_FILE, 'utf8')) : [],
  );
  const failures = [];
  for (const message of messages) {
    const header = message.split('\n')[0];
    if (legacy.has(header)) continue;
    const problems = validate(message);
    for (const problem of problems) failures.push(`${header} → ${problem}`);
  }
  return failures;
}
