// Puente: implementa la parte de navigator.bluetooth que usa la app
// con el Bluetooth nativo de Android (@capacitor-community/bluetooth-le).
// Solo actúa dentro de la app nativa; en el navegador no hace nada.
import { BleClient } from '@capacitor-community/bluetooth-le';
import { Capacitor, registerPlugin } from '@capacitor/core';

if (Capacitor.isNativePlatform()) {
  let ready = null;
  const init = () => ready || (ready = BleClient.initialize().catch(e => { ready = null; throw e; }));
  const full = u => typeof u === 'number'
    ? '0000' + u.toString(16).padStart(4, '0') + '-0000-1000-8000-00805f9b34fb'
    : String(u).toLowerCase();
  const toDV = b => b instanceof DataView ? b
    : new DataView(b.buffer ? b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength) : b);
  const known = () => { try { const k = JSON.parse(localStorage.getItem('ble-known')) || {}; const l = JSON.parse(localStorage.getItem('ble-last')); if (l && !k[l.deviceId]) k[l.deviceId] = l; return k; } catch (e) { return {}; } };
  const remember = d => { try { const k = known(); k[d.deviceId] = d; localStorage.setItem('ble-known', JSON.stringify(k)); } catch (e) {} };

  function makeChar(dev, s, c) {
    const L = [];
    const ch = {
      uuid: c.uuid.toLowerCase(),
      service: { uuid: s.uuid.toLowerCase() },
      properties: Object.assign({ read: false, write: false, writeWithoutResponse: false, notify: false, indicate: false }, c.properties || {}),
      value: null,
      writeValueWithoutResponse: b => BleClient.writeWithoutResponse(dev.id, s.uuid, c.uuid, toDV(b)),
      writeValue: b => BleClient.write(dev.id, s.uuid, c.uuid, toDV(b)),
      writeValueWithResponse: b => BleClient.write(dev.id, s.uuid, c.uuid, toDV(b)),
      async startNotifications() {
        await BleClient.startNotifications(dev.id, s.uuid, c.uuid, v => { ch.value = v; L.forEach(f => f({ target: ch })); });
        return ch;
      },
      addEventListener(t, f) { if (t === 'characteristicvaluechanged') L.push(f); },
      removeEventListener() {},
    };
    return ch;
  }

  function makeDevice(d) {
    const listeners = {};
    const dev = {
      id: d.deviceId,
      name: d.name || d.deviceId,
      addEventListener(t, f) { (listeners[t] = listeners[t] || []).push(f); },
      removeEventListener() {},
      gatt: {
        connected: false,
        async connect() {
          await init();
          await BleClient.connect(d.deviceId, () => {
            dev.gatt.connected = false;
            (listeners.gattserverdisconnected || []).forEach(f => f({ target: dev }));
          }, { timeout: 15000 });
          dev.gatt.connected = true;
          remember({ deviceId: d.deviceId, name: dev.name });
          return {
            device: dev,
            async getPrimaryServices() {
              const ss = await BleClient.getServices(d.deviceId);
              return ss.map(s => ({
                uuid: s.uuid.toLowerCase(),
                device: dev,
                async getCharacteristics() { return (s.characteristics || []).map(c => makeChar(dev, s, c)); },
              }));
            },
          };
        },
        disconnect() { BleClient.disconnect(d.deviceId).catch(() => {}); },
      },
    };
    return dev;
  }

  const bluetooth = {
    async requestDevice(o = {}) {
      await init();
      const opt = { optionalServices: (o.optionalServices || []).map(full) };
      const f = (o.filters || [])[0];
      if (f && f.name) opt.name = f.name;
      if (f && f.namePrefix) opt.namePrefix = f.namePrefix;
      return makeDevice(await BleClient.requestDevice(opt));
    },
    async getDevices() {
      return Object.values(known()).map(makeDevice);
    },
    async getAvailability() { return true; },
  };
  Object.defineProperty(navigator, 'bluetooth', { value: bluetooth, configurable: true });
  window.ClassicSerial = registerPlugin('ClassicSerial');
  window.__nativeApp = true;
}
