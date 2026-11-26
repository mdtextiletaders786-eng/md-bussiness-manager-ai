const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('mdDesktop', {
  savePdf: (filename) => ipcRenderer.invoke('app:save-pdf', filename),
  printPage: () => ipcRenderer.invoke('app:print'),
  saveJsonBackup: (filename, content) => ipcRenderer.invoke('app:save-json', filename, content),
  getAppInfo: () => ipcRenderer.invoke('app:info')
});
