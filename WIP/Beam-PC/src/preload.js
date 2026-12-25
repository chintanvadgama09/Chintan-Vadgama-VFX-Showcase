'use strict';
// The only door between Beam's pages and Windows. Named messages, plain data, nothing else.
const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('beamApp', {
  /** From the main page: something happened in the room */
  tell: (name, data) => ipcRenderer.send('ev', String(name), data),
  /** From the overlay and the quick chat: please do this */
  act: (name, ...a) => ipcRenderer.send('act', String(name), ...a),
  send: (ch, data) => { if (['history', 'sample'].includes(ch)) ipcRenderer.send(ch, data); },
  call: (name, a) => ipcRenderer.invoke('app', String(name), a),
  onDo: fn => ipcRenderer.on('do', (_, ...a) => fn(...a)),
  onEvent: fn => ipcRenderer.on('ev', (_, ...a) => fn(...a))
});
