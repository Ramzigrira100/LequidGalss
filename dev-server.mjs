import http from 'node:http';

const PORT = Number(process.env.DEFAULT_APP_PORT) || 3000;
const HOST = '0.0.0.0';

const HTML = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Liquid Glass Xposed — Android Project</title>
  <style>
    :root { color-scheme: dark; }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: grid;
      place-items: center;
      padding: 24px;
      font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif;
      background: radial-gradient(circle at 20% 20%, #0e7490 0%, #0b1120 48%, #020617 100%);
      color: #f8fafc;
    }
    .glass {
      width: 100%;
      max-width: 560px;
      padding: 28px;
      border-radius: 28px;
      background: rgba(255, 255, 255, 0.08);
      border: 1px solid rgba(255, 255, 255, 0.24);
      box-shadow: 0 24px 60px rgba(0, 0, 0, 0.45), inset 0 1px 0 rgba(255, 255, 255, 0.3);
      backdrop-filter: blur(22px);
    }
    h1 { margin: 0 0 8px; font-size: 24px; }
    p { margin: 0 0 16px; color: #cbd5e1; line-height: 1.55; font-size: 14px; }
    ul { margin: 0 0 18px; padding-left: 18px; color: #e2e8f0; font-size: 14px; line-height: 1.7; }
    code {
      display: block;
      padding: 12px 14px;
      border-radius: 14px;
      background: rgba(15, 23, 42, 0.72);
      border: 1px solid rgba(148, 163, 184, 0.22);
      color: #38bdf8;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 13px;
    }
  </style>
</head>
<body>
  <main class="glass">
    <h1>Liquid Glass Xposed (Android)</h1>
    <p>Pure Android LSPosed / Xposed module project (<code>com.liquidglass.xposed</code>, minSdk 31, targetSdk 34).</p>
    <ul>
      <li>Control Center, Quick Settings, Notifications &amp; Volume Panel Liquid Glass styling</li>
      <li>System Settings (<code>SettingsHook</code>) card &amp; search pill glass styling</li>
      <li>Full English &amp; Arabic localization with instant switcher</li>
      <li>Cached shaders, foreground slider rims &amp; AI adaptive 60–144Hz pacing</li>
    </ul>
    <code>./gradlew assembleDebug</code>
  </main>
</body>
</html>`;

const server = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
  res.end(HTML);
});

server.listen(PORT, HOST, () => {
  console.log(`Android project status server listening on http://${HOST}:${PORT}`);
});
