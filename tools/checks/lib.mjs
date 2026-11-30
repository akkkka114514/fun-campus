// 门禁公共工具：路径、遍历、简单断言。
// 设计原则：只用 Node 内置模块，零依赖、跨平台、离线可跑。
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');

/** 永远跳过的目录（构建产物/依赖/本地数据/临时压测） */
export const SKIP_DIRS = new Set([
  '.git',
  'node_modules',
  'target',
  'dist',
  'build',
  'data',
  'tmp-smoke',
  'temp',
  '.idea',
  '.vscode',
  '.mvn',
  '.qoder',
]);

export function abs(p) {
  return path.resolve(ROOT, p);
}

export function exists(p) {
  return fs.existsSync(abs(p));
}

export function readText(p) {
  return fs.readFileSync(abs(p), 'utf8');
}

export function readJson(p) {
  return JSON.parse(readText(p));
}

export function listDirs(p) {
  const dir = abs(p);
  if (!fs.existsSync(dir)) return [];
  return fs
    .readdirSync(dir, { withFileTypes: true })
    .filter((d) => d.isDirectory())
    .map((d) => path.join(dir, d.name));
}

/**
 * 递归遍历文件。predicate 接收绝对路径，返回 true 表示收录。
 * 跳过的目录见 SKIP_DIRS，另外忽略以 . 开头的目录。
 */
export function walk(p, predicate = () => true) {
  const start = abs(p);
  const out = [];
  if (!fs.existsSync(start)) return out;
  const stack = [start];
  while (stack.length) {
    const current = stack.pop();
    for (const entry of fs.readdirSync(current, { withFileTypes: true })) {
      const full = path.join(current, entry.name);
      if (entry.isDirectory()) {
        if (SKIP_DIRS.has(entry.name) || entry.name.startsWith('.')) continue;
        stack.push(full);
      } else if (entry.isFile() && predicate(full)) {
        out.push(full);
      }
    }
  }
  return out.sort();
}

/** 相对仓库根的 posix 路径，用于报告与文档比对 */
export function rel(p) {
  return path.relative(ROOT, p).split(path.sep).join('/');
}

export function lineOf(text, index) {
  return text.slice(0, index).split('\n').length;
}

/** 解析 POM 里的 <module> 列表 */
export function readModules() {
  const pom = readText('pom.xml');
  return [...pom.matchAll(/<module>([^<]+)<\/module>/g)].map((m) => m[1].trim());
}

export class CheckError extends Error {}

export function assert(condition, message) {
  if (!condition) throw new CheckError(message);
}
