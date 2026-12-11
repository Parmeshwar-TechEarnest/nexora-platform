import fs from "node:fs";
import http from "node:http";
import https from "node:https";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, "..");
const hostName = process.env.PLATFORM_PUBLIC_HOST || "platform.local";
const listenPort = Number(process.env.PLATFORM_PUBLIC_PORT || "8443");
const apiTarget = process.env.PLATFORM_API_ORIGIN || "http://127.0.0.1:8080";
const webRoot = path.resolve(process.env.PLATFORM_WEB_ROOT || path.join(root, "frontend", "dist"));
const certDir = process.env.PLATFORM_CERT_DIR || path.join(root, "platform-certs");
const pfxPath = path.join(certDir, `${hostName}.pfx`);
const passPath = path.join(certDir, `${hostName}.pass.txt`);

if (!fs.existsSync(pfxPath) || !fs.existsSync(passPath)) {
  console.error(`Missing TLS files for ${hostName}. Run scripts/prepare-customer-tls.ps1 first.`);
  process.exit(1);
}
if (!fs.existsSync(webRoot)) {
  console.error(`Missing built web files at ${webRoot}. Run npm run build in frontend first.`);
  process.exit(1);
}
const webRootPrefix = webRoot.endsWith(path.sep) ? webRoot : webRoot + path.sep;

const passphrase = fs.readFileSync(passPath, "utf8").trim();
const pfx = fs.readFileSync(pfxPath);
const mime = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".json": "application/json",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".ico": "image/x-icon",
  ".map": "application/json",
  ".woff": "font/woff",
  ".woff2": "font/woff2",
};

function sendFile(res, filePath) {
  const type = mime[path.extname(filePath).toLowerCase()] || "application/octet-stream";
  res.writeHead(200, { "Content-Type": type });
  fs.createReadStream(filePath).pipe(res);
}

function proxyApi(req, res) {
  const target = new URL(req.url, apiTarget);
  const headers = { ...req.headers, host: target.host };
  const upstream = http.request(
    {
      protocol: target.protocol,
      hostname: target.hostname,
      port: target.port,
      path: target.pathname + target.search,
      method: req.method,
      headers,
    },
    (incoming) => {
      res.writeHead(incoming.statusCode || 502, incoming.headers);
      incoming.pipe(res);
    },
  );
  upstream.on("error", (error) => {
    res.writeHead(502, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ message: `API unreachable: ${error.message}` }));
  });
  req.pipe(upstream);
}

function serveStatic(req, res) {
  const url = new URL(req.url, `https://${hostName}`);
  let relative = decodeURIComponent(url.pathname);
  if (relative === "/") {
    relative = "/index.html";
  }
  const candidate = path.normalize(path.join(webRoot, relative));
  if (candidate !== webRoot && !candidate.startsWith(webRootPrefix)) {
    res.writeHead(403).end("Forbidden");
    return;
  }
  if (fs.existsSync(candidate) && fs.statSync(candidate).isFile()) {
    sendFile(res, candidate);
    return;
  }
  sendFile(res, path.join(webRoot, "index.html"));
}

const server = https.createServer({ pfx, passphrase }, (req, res) => {
  if ((req.url || "").startsWith("/api")) {
    proxyApi(req, res);
    return;
  }
  serveStatic(req, res);
});

server.listen(listenPort, "0.0.0.0", () => {
  console.log(`Customer HTTPS host https://${hostName}:${listenPort}`);
  console.log(`Serving ${webRoot}`);
  console.log(`Proxy /api -> ${apiTarget}`);
});
