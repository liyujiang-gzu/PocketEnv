'use strict';
// 最小 JSONC 键删除器：opencode / kilo 的 CLI 没有 `mcp remove`，只能从配置文件里
// 精确删掉注册项。这里做一个只认识结构的扫描器（跳过注释、支持尾逗号），删除时
// 只截取目标属性的源码区间，因此注释和原有格式都会被保留。
//
// 用法：node ubox-jsonc.cjs remove <file> <key>
// 会依次尝试 `mcp.servers.<key>`（opencode）和 `mcp.<key>`（kilo/旧版 opencode）。

const fs = require('fs');

function parse(text) {
  const n = text.length;
  let i = 0;

  function skipWs() {
    for (;;) {
      while (i < n && /\s/.test(text[i])) i++;
      if (text.startsWith('//', i)) {
        while (i < n && text[i] !== '\n') i++;
        continue;
      }
      if (text.startsWith('/*', i)) {
        const end = text.indexOf('*/', i + 2);
        i = end < 0 ? n : end + 2;
        continue;
      }
      return;
    }
  }

  function readString() {
    const start = i++;
    let value = '';
    while (i < n) {
      const c = text[i++];
      if (c === '\\') {
        value += text[i++];
      } else if (c === '"') {
        return {key: value, start, end: i};
      } else {
        value += c;
      }
    }
    throw new Error('字符串未闭合');
  }

  function readValue() {
    skipWs();
    const start = i;
    const c = text[i];
    if (c === '{') {
      i++;
      const props = [];
      for (;;) {
        skipWs();
        if (text[i] === '}') {
          i++;
          return {type: 'object', props, start, end: i};
        }
        const key = readString();
        skipWs();
        if (text[i] !== ':') throw new Error('对象缺少冒号');
        i++;
        const value = readValue();
        props.push({key: key.key, start: key.start, value});
        skipWs();
        if (text[i] === ',') {
          i++;
          continue;
        }
        if (text[i] === '}') {
          i++;
          return {type: 'object', props, start, end: i};
        }
        throw new Error('对象格式错误');
      }
    }
    if (c === '[') {
      i++;
      const items = [];
      for (;;) {
        skipWs();
        if (text[i] === ']') {
          i++;
          return {type: 'array', items, start, end: i};
        }
        items.push(readValue());
        skipWs();
        if (text[i] === ',') {
          i++;
          continue;
        }
        if (text[i] === ']') {
          i++;
          return {type: 'array', items, start, end: i};
        }
        throw new Error('数组格式错误');
      }
    }
    if (c === '"') {
      const s = readString();
      return {type: 'string', start, end: s.end};
    }
    while (i < n && !/[\s,}\]]/.test(text[i])) i++;
    return {type: 'literal', start, end: i};
  }

  const root = readValue();
  skipWs();
  if (i !== n) throw new Error('文件末尾有多余内容');
  return root;
}

/** 找到 path 最后一个键，返回需要删除的源码区间（含分隔逗号）。 */
function removePath(node, path) {
  for (let depth = 0; depth < path.length; depth++) {
    if (!node || node.type !== 'object') return null;
    const index = node.props.findIndex((p) => p.key === path[depth]);
    if (index < 0) return null;
    const prop = node.props[index];
    if (depth === path.length - 1) return cut(node.props, index);
    node = prop.value;
  }
  return null;
}

function cut(props, index) {
  const prop = props[index];
  if (props.length === 1) return {start: prop.start, end: prop.value.end};
  if (index < props.length - 1) return {start: prop.start, end: props[index + 1].start};
  return {start: props[index - 1].value.end, end: prop.value.end};
}

function main() {
  const [command, file, key] = process.argv.slice(2);
  if (command !== 'remove' || !file || !key) {
    console.error('用法: ubox-jsonc.cjs remove <file> <key>');
    process.exit(1);
  }
  if (!fs.existsSync(file)) return;
  const text = fs.readFileSync(file, 'utf8');
  let range;
  try {
    const root = parse(text);
    range = removePath(root, ['mcp', 'servers', key]) || removePath(root, ['mcp', key]);
  } catch (error) {
    console.error(`${file}: 解析失败（${error.message}），请手动移除 ${key}`);
    process.exit(1);
  }
  if (!range) return;
  fs.writeFileSync(file, text.slice(0, range.start) + text.slice(range.end));
  console.log(`已从 ${file} 移除 MCP 配置 ${key}`);
}

main();
