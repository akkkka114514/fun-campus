// Java 门禁：把“约定”变成可执行检查。
// 存量债务策略（ratchet）：老文件里已存在的违规记录在 legacy-java.json，
// 不阻塞当前开发，但 ①新文件零违规 ②老文件不得新增违规；清理完的老文件应从清单移除。
import fs from 'node:fs';
import path from 'node:path';
import { abs, readModules, rel, walk } from './lib.mjs';

const LEGACY_FILE = abs('tools/checks/legacy-java.json');

const TEXT_RULES = [
  {
    id: 'no-wildcard-import',
    re: /^\s*import\s+(?:static\s+)?[\w.]+\.\*;/m,
    message: '禁止通配符 import，必须显式列出类',
  },
  {
    id: 'no-system-out',
    re: /\bSystem\.(out|err)\s*\./,
    message: '禁止 System.out / System.err，统一用 @Slf4j 的结构化日志',
  },
  {
    id: 'no-print-stack-trace',
    re: /\.printStackTrace\s*\(/,
    message: '禁止 printStackTrace()，异常交给 GlobalExceptionHandler 或 log.error(msg, e)',
  },
  {
    id: 'no-empty-catch',
    re: /catch\s*\([^)]*\)\s*\{\s*\}/,
    message: '禁止空 catch：要么继续抛 BusinessException，要么记录日志并给出降级行为',
  },
  {
    id: 'no-field-autowired',
    re: /@Autowired\s*(?:\(\s*required\s*=\s*false\s*\))?\s*(?:private|protected|public)?\s*[\w<>,.? ]+\s+\w+\s*;/,
    message: '禁止字段 @Autowired，统一用 @Resource 或构造器注入',
  },
];

function javaFiles() {
  const files = [];
  for (const module of readModules()) {
    const src = path.join(abs(module), 'src');
    if (!fs.existsSync(src)) continue;
    files.push(...walk(src, (f) => f.endsWith('.java')));
  }
  return files;
}

function packagePathMismatch(file) {
  const text = fs.readFileSync(file, 'utf8');
  const pkg = /^\s*package\s+([\w.]+)\s*;/m.exec(text);
  if (!pkg) return '缺少 package 声明';
  const normalized = file.split(path.sep).join('/');
  const marker = normalized.includes('/src/main/java/') ? '/src/main/java/' : '/src/test/java/';
  const index = normalized.indexOf(marker);
  if (index < 0) return null;
  const relativeDir = normalized.slice(index + marker.length, normalized.lastIndexOf('/'));
  const expected = pkg[1].replace(/\./g, '/');
  if (relativeDir !== expected) return `package ${pkg[1]} 与目录 ${relativeDir} 不一致`;
  return null;
}

/** 扫描并返回 { 文件: [规则 id...] } */
export function collect() {
  const found = {};
  for (const file of javaFiles()) {
    const text = fs.readFileSync(file, 'utf8');
    const relative = rel(file);
    const rules = [];
    for (const rule of TEXT_RULES) {
      if (rule.re.test(text)) rules.push(rule.id);
    }
    const mismatch = packagePathMismatch(file);
    if (mismatch) rules.push(`package-path: ${mismatch}`);

    const dir = path.dirname(file).split(path.sep).join('/');
    if (dir.endsWith('/controller') || dir.includes('/controller/')) {
      if (!file.endsWith('Controller.java')) rules.push('controller-suffix');
      if (!/@(RestController|Controller)\b/.test(text)) rules.push('controller-annotation');
    }
    if (rules.length) found[relative] = rules.sort();
  }
  return found;
}

export async function run(opts = {}) {
  const found = collect();
  if (opts.updateLegacy) {
    fs.writeFileSync(LEGACY_FILE, `${JSON.stringify(found, null, 2)}\n`, 'utf8');
    console.log(`legacy-java.json 已更新：${Object.keys(found).length} 个存量文件`);
    return [];
  }

  const legacy = fs.existsSync(LEGACY_FILE) ? JSON.parse(fs.readFileSync(LEGACY_FILE, 'utf8')) : {};
  const failures = [];
  for (const [file, rules] of Object.entries(found)) {
    const allowed = new Set(legacy[file] || []);
    for (const rule of rules) {
      if (!allowed.has(rule)) {
        failures.push(`${file}: [${rule}] ${ruleMessage(rule)}`);
      }
    }
  }
  const stale = Object.keys(legacy).filter((f) => !found[f]);
  if (stale.length) {
    console.log(`提示：legacy-java.json 有 ${stale.length} 条已清理的记录，可执行 --update-legacy 收缩清单`);
  }
  return failures;
}

function ruleMessage(rule) {
  const hit = TEXT_RULES.find((r) => r.id === rule);
  if (hit) return hit.message;
  if (rule.startsWith('package-path')) return rule.slice('package-path: '.length);
  if (rule === 'controller-suffix') return 'controller 包下的类必须以 Controller 结尾';
  if (rule === 'controller-annotation') return 'controller 类必须标注 @RestController 或 @Controller';
  return rule;
}
