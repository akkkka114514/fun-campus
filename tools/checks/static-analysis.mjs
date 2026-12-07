// 静态分析门禁：汇总各模块的 PMD(P3C) 与 SpotBugs(FindSecBugs) 报告，
// 与 config/static-analysis-baseline.json 做 ratchet 对比：新问题必须修，存量只减不增。
//
// 报告由 `mvn -Pstatic-analysis test-compile pmd:pmd spotbugs:spotbugs` 生成：
//   <module>/target/pmd.xml
//   <module>/target/spotbugsXml.xml
// 用法：
//   node tools/checks/static-analysis.mjs
//   node tools/checks/static-analysis.mjs --update-baseline
//
// 生成基线务必在**与 CI 一致的行尾环境（LF）**下做：
// PMD 的 RemoveCommentedCodeRule 对 CRLF 敏感，Windows 本地（CRLF 检出）会比 CI
// 少报若干条，导致基线偏低、CI 的 ratchet 反而失败。
// 推荐在干净克隆里生成：
//   git clone <repo> /tmp/ci && cd /tmp/ci
//   mvn -Pstatic-analysis process-classes
//   node tools/checks/static-analysis.mjs --update-baseline
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { ROOT, abs, readModules, rel } from './lib.mjs';

const BASELINE_FILE = abs('config/static-analysis-baseline.json');
const PMD_REPORT = 'target/pmd.xml';
const SPOTBUGS_REPORT = 'target/spotbugsXml.xml';

function normalizePath(file) {
  let p = file.replace(/\\/g, '/');
  const root = ROOT.replace(/\\/g, '/');
  if (p.toLowerCase().startsWith(root.toLowerCase() + '/')) p = p.slice(root.length + 1);
  return p;
}

/** SpotBugs 的 XML 属性用单引号，PMD 用双引号；这里两种都兼容 */
function attr(text, name) {
  const match = new RegExp(`\\b${name}=(?:"([^"]*)"|'([^']*)')`).exec(text);
  return match ? (match[1] ?? match[2]) : undefined;
}

function parsePmd(xml) {
  const findings = {};
  for (const block of xml.split(/<file\s+/).slice(1)) {
    const nameMatch = /name="([^"]+)"/.exec(block);
    if (!nameMatch) continue;
    const file = normalizePath(nameMatch[1]);
    for (const match of block.matchAll(/<violation\b[^>]*\brule="([^"]+)"/g)) {
      const key = `${file}|${match[1]}`;
      findings[key] = (findings[key] || 0) + 1;
    }
  }
  return findings;
}

function parseSpotbugs(xml) {
  const findings = {};
  for (const match of xml.matchAll(/<BugInstance\b([^>]*)>([\s\S]*?)<\/BugInstance>/g)) {
    const type = attr(match[1], 'type');
    const classname = attr(/<Class\b[^>]*>/.exec(match[2])?.[0] || '', 'classname');
    if (!type || !classname) continue;
    const key = `${classname}|${type}`;
    findings[key] = (findings[key] || 0) + 1;
  }
  return findings;
}

function newestJavaMtime(dir) {
  let newest = 0;
  if (!fs.existsSync(dir)) return newest;
  const stack = [dir];
  while (stack.length) {
    const current = stack.pop();
    for (const entry of fs.readdirSync(current, { withFileTypes: true })) {
      const full = path.join(current, entry.name);
      if (entry.isDirectory()) stack.push(full);
      else if (entry.name.endsWith('.java')) newest = Math.max(newest, fs.statSync(full).mtimeMs);
    }
  }
  return newest;
}

function collect(failures) {
  const pmd = {};
  const spotbugs = {};
  const modules = readModules();
  let reports = 0;

  for (const module of modules) {
    const srcDir = path.join(abs(module), 'src/main/java');
    const hasSource = fs.existsSync(srcDir);
    const moduleDir = abs(module);

    for (const [kind, report, target] of [
      ['pmd', PMD_REPORT, pmd],
      ['spotbugs', SPOTBUGS_REPORT, spotbugs],
    ]) {
      const reportPath = path.join(moduleDir, report);
      if (!fs.existsSync(reportPath)) {
        if (hasSource) failures.push(`${module}: 缺少 ${report}，请执行 scripts\\fc.ps1 static`);
        continue;
      }
      reports += 1;
      if (hasSource) {
        const newest = newestJavaMtime(srcDir);
        if (newest > fs.statSync(reportPath).mtimeMs) {
          failures.push(`${module}: ${report} 早于源码改动，请重新执行 scripts\\fc.ps1 static`);
          continue;
        }
      }
      const xml = fs.readFileSync(reportPath, 'utf8');
      const parsed = kind === 'pmd' ? parsePmd(xml) : parseSpotbugs(xml);
      for (const [key, count] of Object.entries(parsed)) {
        target[key] = (target[key] || 0) + count;
      }
      if (kind === 'pmd') {
        const errors = [...xml.matchAll(/<error\b[^>]*filename="([^"]+)"/g)].map((m) => m[1]);
        for (const file of errors) failures.push(`${module}: PMD 解析失败 → ${normalizePath(file)}`);
      }
    }
  }

  return { pmd, spotbugs, reports, modules: modules.length };
}

export async function run(opts = {}) {
  const failures = [];
  const current = collect(failures);
  if (current.reports === 0) {
    return ['没有找到任何静态分析报告：请先执行 scripts\\fc.ps1 static（需要联网下载插件）'];
  }

  const totalPmd = Object.values(current.pmd).reduce((a, b) => a + b, 0);
  const totalSpotbugs = Object.values(current.spotbugs).reduce((a, b) => a + b, 0);

  if (opts.updateBaseline) {
    const baseline = {
      generatedAt: new Date().toISOString().slice(0, 10),
      note: '存量静态分析问题基线：只允许收缩。新增问题必须修复；清理后执行 fc static -UpdateBaseline。',
      pmd: Object.fromEntries(Object.entries(current.pmd).sort(([a], [b]) => a.localeCompare(b))),
      spotbugs: Object.fromEntries(Object.entries(current.spotbugs).sort(([a], [b]) => a.localeCompare(b))),
    };
    fs.writeFileSync(BASELINE_FILE, `${JSON.stringify(baseline, null, 2)}\n`, 'utf8');
    console.log(`已写入 ${rel(BASELINE_FILE)}：PMD ${totalPmd} 条 / SpotBugs ${totalSpotbugs} 条`);
    return failures;
  }

  if (!fs.existsSync(BASELINE_FILE)) {
    failures.push('缺少 config/static-analysis-baseline.json：首次安装请执行 scripts\\fc.ps1 static -UpdateBaseline 并提交基线');
    return failures;
  }
  const baseline = JSON.parse(fs.readFileSync(BASELINE_FILE, 'utf8'));

  for (const [kind, currentMap, label] of [
    ['pmd', current.pmd, 'PMD(P3C)'],
    ['spotbugs', current.spotbugs, 'SpotBugs'],
  ]) {
    const allowed = baseline[kind] || {};
    const keys = new Set([...Object.keys(currentMap), ...Object.keys(allowed)]);
    for (const key of [...keys].sort()) {
      const now = currentMap[key] || 0;
      const limit = allowed[key] || 0;
      if (now > limit) {
        const [where, rule] = key.split('|');
        failures.push(`${label}: ${where} 新增 ${now - limit} 条 ${rule}（基线 ${limit}，当前 ${now}）`);
      }
    }
  }

  return failures;
}

// 直接运行：node tools/checks/static-analysis.mjs [--update-baseline]
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const updateBaseline = process.argv.includes('--update-baseline');
  const failures = await run({ updateBaseline });
  if (failures.length) {
    console.error(`静态分析门禁未通过（${failures.length} 条）：`);
    for (const failure of failures.slice(0, 40)) console.error(`  - ${failure}`);
    process.exit(1);
  }
  console.log('静态分析门禁通过：无新增 PMD/SpotBugs 问题');
}
