#!/usr/bin/env node
"use strict";
// PocketEnv：Gen Image 连接器服务脚本（MCP Server）。
// 零 npm 依赖，只使用 Node 内建模块与全局 fetch。
//
// stdio 传输为换行分隔的 JSON-RPC 2.0，与 MCP SDK 的 StdioServerTransport 兼容。
// 服务根地址、API Key、模型列表由启动器 /usr/local/bin/gen-image-mcp-run 以环境变量注入，
// 本脚本内不含任何用户凭据。
//
// 用法：node /usr/local/lib/ubox/gen-image-mcp.cjs
const readline = require("node:readline");
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");

const BASE = (process.env.GEN_IMAGE_BASE_URL || "").replace(/\/+$/, "");
const API_KEY = process.env.GEN_IMAGE_API_KEY || "";
const API = /\/v\d+[a-z0-9]*$/i.test(BASE) ? BASE : BASE + "/v1";
const AUTO_FALLBACK = process.env.GEN_IMAGE_AUTO_FALLBACK === "true";
const PREVIEW_LIMIT = 2 * 1024 * 1024;
const registry = new Map();

function splitModels(raw) {
  return (raw || "").split(",").map(function (s) { return s.trim(); }).filter(Boolean);
}

const MODELS = splitModels(process.env.GEN_IMAGE_MODEL);

function send(msg) {
  process.stdout.write(JSON.stringify(msg) + "\n");
}

function respond(id, result, error) {
  const m = { jsonrpc: "2.0", id: id };
  if (error !== undefined) {
    m.error = error;
  } else {
    m.result = result;
  }
  send(m);
}

function rpcError(message) {
  return { code: -32000, message: message };
}

function slugify(prompt) {
  const s = (prompt || "")
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[^\w\s-]/g, "")
    .trim()
    .replace(/[_\s]+/g, "-")
    .replace(/-+/g, "-")
    .replace(/^-|-$/g, "")
    .slice(0, 40);
  return s || "image";
}

function stamp() {
  const d = new Date();
  const p = function (n) { return String(n).padStart(2, "0"); };
  return "" + d.getFullYear() + p(d.getMonth() + 1) + p(d.getDate())
    + "-" + p(d.getHours()) + p(d.getMinutes()) + p(d.getSeconds());
}

function extFor(mime) {
  if (mime === "image/jpeg") { return ".jpg"; }
  if (mime === "image/webp") { return ".webp"; }
  if (mime === "image/gif") { return ".gif"; }
  return ".png";
}

function withSuffix(target, n) {
  return target.replace(/(\.[^.]+)?$/, function (ext) { return "-" + n + ext; });
}

/**
 * 把生成的图片落盘并登记资源。
 *
 * output_path 指向已有图片后缀的文件时原地覆盖；指向目录（或给了 filename）时
 * 生成「slug-时间戳-UUID」文件名，绝不覆盖已有文件，重名时补序号后缀。
 */
function writeFiles(images, args) {
  const abs = path.resolve(process.cwd(), args.output_path || "");
  const hasImageExt = /\.(png|jpe?g|webp|gif)$/i.test(abs);
  const explicitFile = args.filename === undefined && hasImageExt;
  const dir = explicitFile ? path.dirname(abs) : abs;
  fs.mkdirSync(dir, { recursive: true });

  const saved = [];
  for (let i = 0; i < images.length; i++) {
    const img = images[i];
    const ext = extFor(img.mimeType);
    let name;
    if (args.filename !== undefined) {
      const parsed = path.parse(args.filename);
      name = parsed.name + (parsed.ext || ext);
    } else if (explicitFile) {
      name = path.basename(abs, path.extname(abs)) + ext;
    } else {
      name = slugify(args.prompt) + "-" + stamp() + "-" + crypto.randomUUID() + ext;
    }
    if (images.length > 1) {
      name = withSuffix(name, i + 1);
    }
    let target = path.join(dir, name);
    if (!explicitFile) {
      let bump = 0;
      while (fs.existsSync(target) && bump < 1000) {
        bump += 1;
        target = withSuffix(path.join(dir, name), bump);
      }
    }
    fs.writeFileSync(target, img.buffer);
    const uri = "gen-image:///" + crypto.randomUUID();
    registry.set(uri, { path: target, mimeType: img.mimeType });
    saved.push({
      absPath: target,
      mimeType: img.mimeType,
      bytes: img.buffer,
      uri: uri,
      name: path.basename(target),
    });
  }
  return saved;
}

function successResult(saved, model, attempts) {
  const content = [];
  for (const s of saved) {
    content.push({ type: "text", text: "saved: " + s.absPath });
  }
  const first = saved[0];
  if (first && first.bytes.length <= PREVIEW_LIMIT) {
    content.push({
      type: "image",
      data: first.bytes.toString("base64"),
      mimeType: first.mimeType,
    });
  }
  for (const s of saved) {
    content.push({ type: "resource_link", uri: s.uri, name: s.name, mimeType: s.mimeType });
  }
  const summary = {
    model: model,
    elapsed_ms: 0,
    attempt_count: attempts,
    retry_count: Math.max(0, attempts - 1),
    model_switches: [],
    images: [],
  };
  for (const s of saved) {
    summary.images.push({
      path: s.absPath,
      name: s.name,
      mime_type: s.mimeType,
      byte_size: s.bytes.length,
      uri: s.uri,
    });
  }
  return { content: content, structuredContent: summary };
}

function errorResult(err, model) {
  const message = err && err.message ? err.message : String(err);
  return {
    isError: true,
    content: [{ type: "text", text: message }],
    structuredContent: {
      model: model || null,
      elapsed_ms: 0,
      attempt_count: 0,
      retry_count: 0,
      model_switches: [],
      images: [],
      error: { message: message },
    },
  };
}

function pickModels(args) {
  if (args.model) { return [args.model]; }
  if (MODELS.length === 0) { throw new Error("未配置模型（GEN_IMAGE_MODEL）"); }
  return MODELS;
}

async function postJson(url, body) {
  const res = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Authorization": "Bearer " + API_KEY,
    },
    body: JSON.stringify(body),
  });
  if (!res.ok) {
    const text = await res.text().catch(function () { return ""; });
    throw new Error("HTTP " + res.status + (text ? ": " + text.slice(0, 300) : ""));
  }
  return res.json();
}

function imagesFromResponse(json) {
  const data = Array.isArray(json.data) ? json.data : [];
  if (data.length === 0) { throw new Error("Images API returned no image data"); }
  return data.map(function (d) {
    return { buffer: Buffer.from(d.b64_json || "", "base64"), mimeType: d.mime_type || "image/png" };
  });
}

async function handleGenerateImage(args) {
  const models = pickModels(args);
  const used = AUTO_FALLBACK ? models : models.slice(0, 1);
  const failures = [];
  for (const model of used) {
    const body = {
      prompt: args.prompt,
      model: model,
      n: args.n || 1,
      size: args.size || "auto",
      response_format: "b64_json",
    };
    if (args.quality) { body.quality = args.quality; }
    if (args.output_format) { body.output_format = args.output_format; }
    // stream 默认不发送：部分服务（如 Agnes）明确拒绝该字段。仅在显式给出时透传，
    // 让接受 stream 的 OpenAI 兼容服务也能用。
    if (args.stream !== undefined) { body.stream = args.stream; }
    try {
      const json = await postJson(API + "/images/generations", body);
      return successResult(writeFiles(imagesFromResponse(json), args), model, used.length);
    } catch (err) {
      failures.push(model + ": " + (err && err.message ? err.message : String(err)));
    }
  }
  throw new Error(failures.join(" | ") || "生成失败");
}

async function handleEditImage(args) {
  const models = pickModels(args);
  const used = AUTO_FALLBACK ? models : models.slice(0, 1);
  const failures = [];
  for (const model of used) {
    try {
      const form = new FormData();
      form.append("prompt", args.prompt);
      form.append("model", model);
      form.append("n", "1");
      form.append("size", args.size || "auto");
      if (args.quality) { form.append("quality", args.quality); }
      for (const p of (args.images || [])) {
        form.append("image", new Blob([fs.readFileSync(p)]), path.basename(p));
      }
      if (args.mask) {
        form.append("mask", new Blob([fs.readFileSync(args.mask)]), path.basename(args.mask));
      }
      const res = await fetch(API + "/images/edits", {
        method: "POST",
        headers: { "Authorization": "Bearer " + API_KEY },
        body: form,
      });
      if (!res.ok) {
        const text = await res.text().catch(function () { return ""; });
        throw new Error("HTTP " + res.status + (text ? ": " + text.slice(0, 300) : ""));
      }
      return successResult(writeFiles(imagesFromResponse(await res.json()), args), model, used.length);
    } catch (err) {
      failures.push(model + ": " + (err && err.message ? err.message : String(err)));
    }
  }
  throw new Error(failures.join(" | ") || "改图失败");
}

function handleListModels() {
  const groups = [];
  if (MODELS.length > 0) {
    groups.push({ api: "images", models: MODELS, tools: ["generate_image", "edit_image"] });
  }
  return {
    content: [{
      type: "text",
      text: "Configured models only; availability_checked=false means this is not a live availability probe.",
    }],
    structuredContent: {
      groups: groups,
      default_model: MODELS[0] || null,
      auto_fallback: AUTO_FALLBACK,
      availability_checked: false,
    },
  };
}

const TOOL_SCHEMAS = [
  {
    name: "list_models",
    description: "List configured model groups and the tools that use them. Configuration only, not a live availability probe.",
    inputSchema: { type: "object", properties: {}, additionalProperties: false },
  },
  {
    name: "generate_image",
    description: "Generate images with POST /v1/images/generations (OpenAI Images API).",
    inputSchema: {
      type: "object",
      properties: {
        prompt: { type: "string" },
        output_path: { type: "string" },
        filename: { type: "string" },
        model: { type: "string" },
        auto_fallback: { type: "boolean" },
        size: { type: "string" },
        quality: { type: "string", enum: ["low", "medium", "high", "auto"] },
        n: { type: "integer", minimum: 1, maximum: 4 },
        output_format: { type: "string", enum: ["png", "jpeg", "webp"] },
        stream: { type: "boolean", description: "Forward the stream field; omitted by default for services that reject it." },
      },
      required: ["prompt", "output_path"],
    },
  },
  {
    name: "edit_image",
    description: "Edit or combine local images with POST /v1/images/edits (multipart).",
    inputSchema: {
      type: "object",
      properties: {
        prompt: { type: "string" },
        output_path: { type: "string" },
        filename: { type: "string" },
        images: { type: "array", items: { type: "string" }, minItems: 1, maxItems: 16 },
        mask: { type: "string" },
        model: { type: "string" },
        auto_fallback: { type: "boolean" },
        size: { type: "string" },
        quality: { type: "string", enum: ["low", "medium", "high", "auto"] },
      },
      required: ["prompt", "output_path", "images"],
    },
  },
];

async function dispatch(msg) {
  const id = msg.id;
  const method = msg.method;
  const params = msg.params || {};

  if (method === "initialize") {
    respond(id, {
      protocolVersion: params.protocolVersion || "2025-06-18",
      capabilities: { tools: {}, resources: {} },
      serverInfo: { name: "gen-image", version: "1.0.0" },
    });
    return;
  }
  if (method === "ping") { respond(id, {}); return; }
  if (method === "tools/list") { respond(id, { tools: TOOL_SCHEMAS }); return; }
  if (method === "resources/list") {
    const resources = [];
    for (const entry of registry.entries()) {
      resources.push({
        uri: entry[0],
        name: path.basename(entry[1].path),
        mimeType: entry[1].mimeType,
      });
    }
    respond(id, { resources: resources });
    return;
  }
  if (method === "resources/read") {
    const item = registry.get(params.uri);
    if (!item) {
      respond(id, null, rpcError("Unknown gen-image resource: " + params.uri));
      return;
    }
    respond(id, {
      contents: [{
        uri: params.uri,
        mimeType: item.mimeType,
        blob: fs.readFileSync(item.path).toString("base64"),
      }],
    });
    return;
  }
  // 无 id 的是通知（如 notifications/initialized），不回响应。
  if (id === undefined || id === null) { return; }
  if (method !== "tools/call") {
    respond(id, null, rpcError("Method not found: " + method));
    return;
  }
  const args = params.arguments || {};
  try {
    if (params.name === "list_models") { respond(id, handleListModels()); return; }
    if (params.name === "generate_image") { respond(id, await handleGenerateImage(args)); return; }
    if (params.name === "edit_image") { respond(id, await handleEditImage(args)); return; }
    respond(id, null, rpcError("Unknown tool: " + params.name));
  } catch (err) {
    respond(id, errorResult(err, args.model));
  }
}

const rl = readline.createInterface({ input: process.stdin, terminal: false });
rl.on("line", function (line) {
  const text = line.trim();
  if (!text) { return; }
  let msg;
  try {
    msg = JSON.parse(text);
  } catch (err) {
    return;
  }
  dispatch(msg).catch(function (err) {
    process.stderr.write((err && err.message ? err.message : String(err)) + "\n");
  });
});