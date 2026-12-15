const { app, BrowserWindow, ipcMain, dialog, shell, session } = require('electron');
const path = require('path');
const http = require('http');
const fs = require('fs');

const RENDERER_DIR = path.join(__dirname, '..', 'dist-renderer');
const ICON_PATH = path.join(__dirname, '..', 'assets', 'icon.png');
const PREFERRED_PORT = 45890;

let localServer = null;
let serverUrl = null;
let mainWindow = null;

function getLocalVaultDir() {
  const dir = path.join(app.getPath('userData'), 'MD Business Manager');
  if (!fs.existsSync(dir)) {
    fs.mkdirSync(dir, { recursive: true });
  }
  return dir;
}

function getLocalVaultFile() {
  return path.join(getLocalVaultDir(), 'vault_data.json');
}

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2'
};

function startStaticServer() {
  return new Promise((resolve, reject) => {
    const server = http.createServer((req, res) => {
      const cleanPath = decodeURIComponent((req.url || '/').split('?')[0]);

      if (req.method === 'POST' && cleanPath === '/__oauth_callback') {
        let body = '';
        req.on('data', (chunk) => {
          body += chunk;
          if (body.length > 1024 * 64) req.destroy();
        });
        req.on('end', () => {
          try {
            const payload = JSON.parse(body || '{}');
            if (mainWindow && !mainWindow.isDestroyed()) {
              mainWindow.webContents.send('oauth:google-result', payload);
              if (mainWindow.isMinimized()) mainWindow.restore();
              mainWindow.show();
              mainWindow.focus();
            }
            res.writeHead(200, { 'Content-Type': 'application/json' });
            res.end(JSON.stringify({ ok: true }));
          } catch (err) {
            res.writeHead(400, { 'Content-Type': 'application/json' });
            res.end(JSON.stringify({ ok: false, error: err.message }));
          }
        });
        return;
      }

      let filePath = path.join(RENDERER_DIR, cleanPath === '/' ? 'index.html' : cleanPath);

      if (!filePath.startsWith(RENDERER_DIR)) {
        res.writeHead(403);
        res.end('Forbidden');
        return;
      }

      if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
        filePath = path.join(RENDERER_DIR, 'index.html');
      }

      const ext = path.extname(filePath).toLowerCase();
      res.writeHead(200, { 'Content-Type': MIME_TYPES[ext] || 'application/octet-stream' });
      fs.createReadStream(filePath).pipe(res);
    });

    server.on('error', (err) => {
      if (err.code === 'EADDRINUSE') {
        server.listen(0, '127.0.0.1');
      } else {
        reject(err);
      }
    });

    server.once('listening', () => {
      const address = server.address();
      localServer = server;
      resolve(`http://localhost:${address.port}`);
    });

    server.listen(PREFERRED_PORT, '127.0.0.1');
  });
}

function isAuthOrigin(url) {
  return (
    url.startsWith('https://accounts.google.') ||
    url.startsWith('https://consent.google.') ||
    url.startsWith('https://myaccount.google.') ||
    url.startsWith('https://apis.google.com') ||
    url.startsWith('https://ssl.gstatic.com') ||
    url.startsWith('https://gen-lang-client-0077585065.firebaseapp.com') ||
    url.startsWith('https://www.googleapis.com') ||
    url.startsWith('http://localhost:') ||
    url.startsWith('http://127.0.0.1:') ||
    url.startsWith('about:blank')
  );
}

function createMainWindow() {
  const winOptions = {
    width: 1280,
    height: 820,
    minWidth: 420,
    minHeight: 620,
    title: 'MD Business Manager',
    backgroundColor: '#F4F7FC',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false
    }
  };
  if (fs.existsSync(ICON_PATH)) {
    winOptions.icon = ICON_PATH;
  }

  mainWindow = new BrowserWindow(winOptions);

  // Use clean Chromium UA so Google Sign-In popup works seamlessly on Windows
  const cleanUa = mainWindow.webContents.getUserAgent().replace(/Electron\/[^\s]+\s?/g, '');
  mainWindow.webContents.setUserAgent(cleanUa);

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (isAuthOrigin(url)) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: {
          width: 520,
          height: 680,
          autoHideMenuBar: true,
          parent: mainWindow,
          webPreferences: {
            contextIsolation: true,
            nodeIntegration: false
          }
        }
      };
    }
    shell.openExternal(url);
    return { action: 'deny' };
  });

  mainWindow.webContents.on('did-create-window', (childWin) => {
    childWin.webContents.setUserAgent(cleanUa);
  });

  mainWindow.loadURL(serverUrl);
}

ipcMain.handle('oauth:start-google', async () => {
  if (!serverUrl) throw new Error('Local server is not ready yet.');
  await shell.openExternal(`${serverUrl}/?desktop_oauth=1`);
  return { launched: true };
});

ipcMain.handle('vault:read', async () => {
  const file = getLocalVaultFile();
  if (!fs.existsSync(file)) return null;
  return fs.readFileSync(file, 'utf-8');
});

ipcMain.handle('vault:write', async (_event, jsonContent) => {
  const file = getLocalVaultFile();
  const tmpFile = `${file}.tmp`;
  fs.writeFileSync(tmpFile, String(jsonContent || '{}'), 'utf-8');
  fs.renameSync(tmpFile, file);
  return { ok: true, path: file };
});

ipcMain.handle('vault:get-path', async () => getLocalVaultDir());

ipcMain.handle('app:save-pdf', async (_event, defaultFilename) => {
  if (!mainWindow) return { canceled: true };
  const result = await dialog.showSaveDialog(mainWindow, {
    title: 'Save Invoice PDF',
    defaultPath: defaultFilename || 'Invoice.pdf',
    filters: [{ name: 'PDF Document', extensions: ['pdf'] }]
  });
  if (result.canceled || !result.filePath) return { canceled: true };

  const pdfBuffer = await mainWindow.webContents.printToPDF({
    printBackground: true,
    pageSize: 'A4',
    margins: { top: 0.25, bottom: 0.25, left: 0.25, right: 0.25 }
  });
  fs.writeFileSync(result.filePath, pdfBuffer);
  return { canceled: false, filePath: result.filePath };
});

ipcMain.handle('app:print', async () => {
  if (!mainWindow) return false;
  return new Promise((resolve) => {
    mainWindow.webContents.print({ printBackground: true }, (success) => resolve(success));
  });
});

ipcMain.handle('app:save-json', async (_event, defaultFilename, content) => {
  if (!mainWindow) return { canceled: true };
  const result = await dialog.showSaveDialog(mainWindow, {
    title: 'Export Backup JSON',
    defaultPath: defaultFilename || 'md_business_backup.json',
    filters: [{ name: 'JSON File', extensions: ['json'] }]
  });
  if (result.canceled || !result.filePath) return { canceled: true };
  fs.writeFileSync(result.filePath, content, 'utf-8');
  return { canceled: false, filePath: result.filePath };
});

ipcMain.handle('app:info', () => ({
  platform: process.platform,
  version: app.getVersion()
}));

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (mainWindow) {
      if (mainWindow.isMinimized()) mainWindow.restore();
      mainWindow.focus();
    }
  });

  app.whenReady().then(async () => {
    session.defaultSession.setPermissionRequestHandler((_webContents, permission, callback) => {
      callback(permission === 'notifications');
    });
    serverUrl = await startStaticServer();
    createMainWindow();

    app.on('activate', () => {
      if (BrowserWindow.getAllWindows().length === 0) createMainWindow();
    });
  });

  app.on('window-all-closed', () => {
    if (localServer) localServer.close();
    if (process.platform !== 'darwin') app.quit();
  });
}
