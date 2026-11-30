// 数据库脚本门禁：脚本可读、迁移文件命名与破坏性变更标记。
// 现状（ADR-0005）：mysql 使用单一合并脚本；新增变更必须进 migrations/。
import fs from 'node:fs';
import path from 'node:path';
import { abs, rel, walk } from './lib.mjs';

const DESTRUCTIVE = /^\s*(DROP\s+TABLE|DROP\s+COLUMN|TRUNCATE|ALTER\s+TABLE\s+\S+\s+DROP)/i;

export async function run() {
  const failures = [];
  const merged = abs('sql_script/mysql/fun-campus-merged.sql');
  if (!fs.existsSync(merged)) {
    failures.push('sql_script/mysql/fun-campus-merged.sql 不存在：初始化脚本是唯一建库入口');
  } else {
    const text = fs.readFileSync(merged, 'utf8');
    if (!/CREATE\s+TABLE/i.test(text)) failures.push('合并脚本里没有 CREATE TABLE，疑似被误改');
  }

  const migrations = abs('sql_script/mysql/migrations');
  if (!fs.existsSync(migrations)) {
    failures.push('缺少 sql_script/mysql/migrations/：任何表结构变更都要有独立迁移文件（见 docs/adr/0005）');
  } else {
    const files = walk(migrations, (f) => f.endsWith('.sql'));
    for (const file of files) {
      const name = path.basename(file);
      if (!/^\d{4}-[a-z0-9][a-z0-9-]*\.sql$/.test(name)) {
        failures.push(`${rel(file)}: 迁移文件命名必须是 NNNN-kebab-case.sql`);
        continue;
      }
      const text = fs.readFileSync(file, 'utf8');
      for (const required of ['-- migration:', '-- author:', '-- date:']) {
        if (!text.includes(required)) failures.push(`${rel(file)}: 缺少头部注释 ${required}`);
      }
      text.split(/\r?\n/).forEach((line, index) => {
        if (DESTRUCTIVE.test(line) && !/destructive-approved/.test(line)) {
          failures.push(`${rel(file)}:${index + 1}: 破坏性语句需要同行标注 -- destructive-approved 并说明回滚方案`);
        }
      });
    }
  }

  for (const file of walk('sql_script', (f) => f.endsWith('.sql'))) {
    const buffer = fs.readFileSync(file);
    const text = buffer.toString('utf8');
    if (!text.trim()) failures.push(`${rel(file)}: 空文件`);
    if (text.includes('\uFFFD')) failures.push(`${rel(file)}: 不是合法 UTF-8`);
  }

  return failures;
}
