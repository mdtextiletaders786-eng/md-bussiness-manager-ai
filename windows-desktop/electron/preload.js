const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('mdDesktop', {
  savePdf: (filename) => ipcRenderer.invoke('app:save-pdf', filename),
  printPage: () => ipcRenderer.invoke('app:print'),
  saveJsonBackup: (filename, content) => ipcRenderer.invoke('app:save-json', filename, content),
  getAppInfo: () => ipcRenderer.invoke('app:info'),
  startGoogleSignIn: () => ipcRenderer.invoke('oauth:start-google'),
  onGoogleSignInResult: (cb) => {
    const listener = (_event, payload) => cb(payload);
    ipcRenderer.on('oauth:google-result', listener);
    return () => ipcRenderer.removeListener('oauth:google-result', listener);
  },
  readLocalVault: () => ipcRenderer.invoke('vault:read'),
  writeLocalVault: (jsonContent) => ipcRenderer.invoke('vault:write', jsonContent),
  getLocalVaultPath: () => ipcRenderer.invoke('vault:get-path')
});
