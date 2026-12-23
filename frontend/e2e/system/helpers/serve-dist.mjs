/**
 * Minimal zero-dependency SPA static file server for built Angular/Ionic dist directories.
 * Pre-indexes allowed build directories at startup into an in-memory map so HTTP request
 * paths never reach the filesystem directly (eliminates path-traversal and oracle risks).
 *
 * Usage: node serve-dist.mjs [dist/browser|www] [port]
 */
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const helperDir = path.dirname(fileURLToPath(import.meta.url));
const frontendRoot = path.resolve(helperDir, '../../..');
const ALLOWED_ROOTS = new Map([
  ['dist/browser', path.resolve(frontendRoot, 'dist/browser')],
  ['dist/optimize-elykia-ui', path.resolve(frontendRoot, 'dist/optimize-elykia-ui')],
  ['dist/optimize-elykia-ui/browser', path.resolve(frontendRoot, 'dist/optimize-elykia-ui/browser')],
  ['www', path.resolve(process.cwd(), 'www')],
]);

const requestedKey = process.argv[2] ?? 'dist/browser';
const rootDir = ALLOWED_ROOTS.get(requestedKey);
if (!rootDir) {
  console.error(`Unknown static root: ${requestedKey}`);
  process.exit(1);
}
const parsedPort = Number.parseInt(process.argv[3] ?? '4200', 10);
const port = Number.isInteger(parsedPort) && parsedPort > 0 && parsedPort < 65536 ? parsedPort : 4200;

const MIME = new Map([
  ['.html', 'text/html; charset=utf-8'],
  ['.js', 'text/javascript; charset=utf-8'],
  ['.mjs', 'text/javascript; charset=utf-8'],
  ['.css', 'text/css; charset=utf-8'],
  ['.json', 'application/json; charset=utf-8'],
  ['.svg', 'image/svg+xml'],
  ['.png', 'image/png'],
  ['.jpg', 'image/jpeg'],
  ['.jpeg', 'image/jpeg'],
  ['.webp', 'image/webp'],
  ['.ico', 'image/x-icon'],
  ['.woff', 'font/woff'],
  ['.woff2', 'font/woff2'],
  ['.ttf', 'font/ttf'],
  ['.wasm', 'application/wasm'],
]);

/** @type {Map<string, { content: Buffer; mime: string }>} */
const staticFiles = new Map();

function indexDirectory(dir, urlPrefix) {
  if (!fs.existsSync(dir)) return;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const absPath = path.join(dir, entry.name);
    const urlPath = `${urlPrefix}/${entry.name}`;
    if (entry.isDirectory()) {
      indexDirectory(absPath, urlPath);
    } else if (entry.isFile()) {
      const ext = path.extname(entry.name).toLowerCase();
      staticFiles.set(urlPath, {
        content: fs.readFileSync(absPath),
        mime: MIME.get(ext) ?? 'application/octet-stream',
      });
    }
  }
}

indexDirectory(rootDir, '');
const indexEntry = staticFiles.get('/index.html') ?? null;
if (!indexEntry) {
  console.error(`index.html missing under ${rootDir}`);
  process.exit(1);
}

const server = http.createServer((req, res) => {
  const rawPath = (req.url ?? '/').split('?')[0] ?? '/';
  if (rawPath === '/__health') {
    res.writeHead(200, { 'Content-Type': 'text/plain' });
    res.end('ok');
    return;
  }

  let decodedPath = rawPath;
  try {
    decodedPath = decodeURIComponent(rawPath);
  } catch {
    res.writeHead(400);
    res.end('Bad Request');
    return;
  }

  const asset = staticFiles.get(decodedPath) ?? indexEntry;
  if (!asset) {
    res.writeHead(404);
    res.end('Not Found');
    return;
  }

  res.writeHead(200, { 'Content-Type': asset.mime });
  res.end(asset.content);
});

server.listen(port, '127.0.0.1', () => {
  console.log(`Serving ${staticFiles.size} pre-indexed files from ${requestedKey} on http://127.0.0.1:${port}`);
});
