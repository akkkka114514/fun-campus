// 静态分析报告汇总：把各模块 target/pmd.xml 与 target/spotbugsXml.xml 汇总成一份可读报告。
// 零依赖（只用 node 内置模块），与 tools/checks 的风格保持一致。
//
// 用法：node tools/static-analysis/report.mjs
//       node tools/static-analysis/report.mjs --since=<epochMillis>   # 只看本次运行产出的报告
// 产出：tmp/static-analysis/report.md（UTF-8，含中文规则说明）
// 控制台只打印 ASCII 摘要，避免 Windows PowerShell 5.1 的 GBK 代码页把中文打成乱码。
import fs from 'node:fs';
import path from 'node:path';

const root = path.resolve(import.meta.dirname, '..', '..');
const outDir = path.join(root, 'tmp', 'static-analysis');
const outFile = path.join(outDir, 'report.md');

const sinceArg = process.argv.find((a) => a.startsWith('--since='));
const since = sinceArg ? Number(sinceArg.slice('--since='.length)) : 0;

/** 报告文件是否由本次运行产出（避免把上一次的旧报告算进来） */
function freshReport(...segments) {
  const file = path.join(root, ...segments);
  if (!fs.existsSync(file)) return null;
  const stat = fs.statSync(file);
  return stat.mtimeMs >= since ? file : null;
}

const decode = (s) =>
  s
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, '&')
    .trim();

function modules() {
  const pom = fs.readFileSync(path.join(root, 'pom.xml'), 'utf8');
  const found = [];
  for (const m of pom.matchAll(/<module>([^<]+)<\/module>/g)) found.push(m[1].trim());
  return found.filter((name) => fs.existsSync(path.join(root, name, 'pom.xml')));
}

/** @returns {{file:string,line:string,rule:string,priority:string,message:string}[]} */
function readPmd(module) {
  const file = freshReport(module, 'target', 'pmd.xml');
  if (file === null) return null;
  const xml = fs.readFileSync(file, 'utf8');
  const violations = [];
  for (const block of xml.matchAll(/<file name="([^"]*)">([\s\S]*?)<\/file>/g)) {
    const absFile = decode(block[1]);
    for (const v of block[2].matchAll(/<violation([^>]*)>([\s\S]*?)<\/violation>/g)) {
      const attrs = v[1];
      violations.push({
        file: path.relative(path.join(root, module), absFile).replaceAll('\\', '/'),
        line: /beginline="(\d+)"/.exec(attrs)?.[1] ?? '?',
        rule: /rule="([^"]*)"/.exec(attrs)?.[1] ?? '?',
        priority: /priority="(\d+)"/.exec(attrs)?.[1] ?? '?',
        message: decode(v[2]).replace(/\s+/g, ' '),
      });
    }
  }
  return violations;
}

/** @returns {{file:string,line:string,type:string,priority:string,message:string}[]} */
function readSpotbugs(module) {
  const file = freshReport(module, 'target', 'spotbugsXml.xml');
  if (file === null) return null;
  const xml = fs.readFileSync(file, 'utf8');
  const bugs = [];
  for (const block of xml.matchAll(/<BugInstance([^>]*)>([\s\S]*?)<\/BugInstance>/g)) {
    const attrs = block[1];
    const body = block[2];
    const source = /<SourceLine[^>]*?sourcepath='([^']+)'[^>]*?start='(\d+)'/.exec(body);
    bugs.push({
      file: source ? `src/main/java/${source[1]}` : (/<Class classname='([^']+)'/.exec(body)?.[1] ?? '?'),
      line: source?.[2] ?? '-',
      type: /type='([^']*)'/.exec(attrs)?.[1] ?? '?',
      priority: /priority='([^']*)'/.exec(attrs)?.[1] ?? '?',
      message: decode(/<LongMessage>([\s\S]*?)<\/LongMessage>/.exec(body)?.[1] ?? ''),
    });
  }
  return bugs;
}

function tally(items, key) {
  const map = new Map();
  for (const item of items) map.set(item[key], (map.get(item[key]) ?? 0) + 1);
  return [...map.entries()].sort((a, b) => b[1] - a[1]);
}

const rows = [];
for (const module of modules()) {
  const pmd = readPmd(module);
  const spotbugs = readSpotbugs(module);
  if (pmd === null && spotbugs === null) continue;
  rows.push({ module, pmd: pmd ?? [], spotbugs: spotbugs ?? [] });
}

if (rows.length === 0) {
  console.error(`未找到本次运行产出的 target/pmd.xml 或 target/spotbugsXml.xml（since=${since || '不限'}）。`);
  console.error('先运行：mvn -P static-analysis process-classes');
  process.exit(1);
}

const allPmd = rows.flatMap((r) => r.pmd);
const allSpotbugs = rows.flatMap((r) => r.spotbugs);
const totalPmd = allPmd.length;
const totalSpotbugs = allSpotbugs.length;

// ---- 控制台摘要（纯 ASCII） ----
const width = Math.max(24, ...rows.map((r) => r.module.length));
console.log('');
console.log('static analysis summary (SpotBugs + find-sec-bugs / PMD + p3c)');
console.log(`${'module'.padEnd(width)}  PMD  SpotBugs`);
for (const r of rows) {
  console.log(`${r.module.padEnd(width)}  ${String(r.pmd.length).padStart(3)}  ${String(r.spotbugs.length).padStart(8)}`);
}
console.log(`${'TOTAL'.padEnd(width)}  ${String(totalPmd).padStart(3)}  ${String(totalSpotbugs).padStart(8)}`);

const printTop = (label, items, key) => {
  if (items.length === 0) return;
  console.log('');
  console.log(`top ${label} rules:`);
  for (const [rule, count] of tally(items, key).slice(0, 8)) {
    console.log(`  ${String(count).padStart(4)}  ${rule}`);
  }
};
printTop('PMD', allPmd, 'rule');
printTop('SpotBugs', allSpotbugs, 'type');

// ---- Markdown 全量报告 ----
const lines = [];
lines.push('# 静态分析报告');
lines.push('');
lines.push('由 `scripts/fc.ps1 static` / `node tools/static-analysis/report.mjs` 生成。');
lines.push('工具：SpotBugs 4.8.6 + find-sec-bugs 1.13.0（字节码）、PMD 6.55.0 + p3c-pmd 2.1.1（源码）。');
lines.push('');
lines.push('## 汇总');
lines.push('');
lines.push('| 模块 | PMD | SpotBugs |');
lines.push('|------|-----|----------|');
for (const r of rows) lines.push(`| ${r.module} | ${r.pmd.length} | ${r.spotbugs.length} |`);
lines.push(`| **合计** | **${totalPmd}** | **${totalSpotbugs}** |`);
lines.push('');

for (const section of ['PMD 违规', 'SpotBugs 缺陷']) {
  const isPmd = section.startsWith('PMD');
  lines.push(`## ${section}`);
  lines.push('');
  for (const r of rows) {
    const items = isPmd ? r.pmd : r.spotbugs;
    if (items.length === 0) continue;
    lines.push(`### ${r.module}（${items.length}）`);
    lines.push('');
    for (const item of items) {
      const id = isPmd ? item.rule : item.type;
      const p = isPmd ? `P${item.priority}` : `优先级 ${item.priority}`;
      lines.push(`- \`${item.file}:${item.line}\` \`${id}\` ${p} — ${item.message}`);
    }
    lines.push('');
  }
}

fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(outFile, lines.join('\n'), 'utf8');

console.log('');
console.log(`report: ${path.relative(root, outFile).replaceAll('\\', '/')}  (UTF-8, full details)`);
console.log('xml   : <module>/target/pmd.xml, <module>/target/spotbugsXml.xml');
console.log(
  `gate  : mvn -P static-analysis process-classes -Dstatic-analysis.failOnViolation=true (blocks on any finding)`,
);

// 清零时给一个明确的成功信号，便于 CI 判断
if (totalPmd === 0 && totalSpotbugs === 0) {
  console.log('');
  console.log('CLEAN: no PMD violations, no SpotBugs bugs.');
}
