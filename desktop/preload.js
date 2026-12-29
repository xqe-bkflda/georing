const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('desktopBridge', {
  http: (url, opt) => ipcRenderer.invoke('http', url, opt),
  saveImage: (dataUrl, fname) => ipcRenderer.invoke('save-image', dataUrl, fname),
  version: () => ipcRenderer.invoke('version')
});
