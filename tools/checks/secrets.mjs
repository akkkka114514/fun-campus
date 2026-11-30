// 配置凭据门禁：pre / prod 的 yaml 里不允许出现明文密码、密钥。
// dev / test 允许本地默认值（不离开开发机），但生产配置必须来自环境变量。
import fs from 'node:fs';
import path from 'node:path';
import { abs, rel, walk } from './lib.mjs';

const SECRET_KEY = /^[\s-]*(password|secret-key|access-key|secret|api-key|token)\s*:\s*(.*)$/i;
const PLACEHOLDER = /^\$\{[^}]+\}\s*(#.*)?$/;

function envDirs() {
  const dirs = [];
  for (const module of ['fun-campus-core', 'fun-campus-admin']) {
    for (const env of ['pre', 'prod']) dirs.push(path.join(abs(module), 'src/main/resources', env));
  }
  return dirs.filter((d) => fs.existsSync(d));
}

export async function run() {
  const failures = [];

  for (const dir of envDirs()) {
    for (const file of walk(dir, (f) => /\.(yaml|yml|properties)$/.test(f))) {
      const lines = fs.readFileSync(file, 'utf8').split(/\r?\n/);
      lines.forEach((line, index) => {
        const match = SECRET_KEY.exec(line);
        if (!match) return;
        const value = (match[2] || '').trim();
        if (value === '' || value.startsWith('#') || PLACEHOLDER.test(value)) return;
        failures.push(`${rel(file)}:${index + 1}: ${match[1]} 是明文，生产配置必须用 \${ENV_VAR} 或留空`);
      });
    }
  }

  // 全仓库禁止提交私钥
  for (const file of walk('.', (f) => /\.(pem|key|p12|jks|keystore)$/.test(f) || f.endsWith('id_rsa'))) {
    const text = fs.readFileSync(file, 'utf8');
    if (/BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY/.test(text)) {
      failures.push(`${rel(file)}: 仓库中禁止提交私钥`);
    }
  }

  return failures;
}
