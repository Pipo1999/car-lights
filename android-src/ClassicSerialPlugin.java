package es.pipo.luzambiente;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Build;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/** Puerto serie por Bluetooth clásico (SPP) para adaptadores OBD2 ELM327. */
@CapacitorPlugin(
    name = "ClassicSerial",
    permissions = { @Permission(alias = "bt", strings = { Manifest.permission.BLUETOOTH_CONNECT }) }
)
public class ClassicSerialPlugin extends Plugin {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private BluetoothSocket sock;
    private OutputStream out;

    private boolean needPerm() {
        return Build.VERSION.SDK_INT >= 31 && getPermissionState("bt") != PermissionState.GRANTED;
    }

    @PluginMethod
    public void list(PluginCall call) {
        if (needPerm()) { requestPermissionForAlias("bt", call, "permCb"); return; }
        doList(call);
    }

    @PluginMethod
    public void connect(PluginCall call) {
        if (needPerm()) { requestPermissionForAlias("bt", call, "permCb"); return; }
        doConnect(call);
    }

    @PermissionCallback
    private void permCb(PluginCall call) {
        if (getPermissionState("bt") != PermissionState.GRANTED) { call.reject("Permiso de Bluetooth denegado"); return; }
        if ("list".equals(call.getMethodName())) doList(call); else doConnect(call);
    }

    private void doList(PluginCall call) {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null) { call.reject("Este móvil no tiene Bluetooth"); return; }
            JSArray arr = new JSArray();
            for (BluetoothDevice d : a.getBondedDevices()) {
                JSObject o = new JSObject();
                o.put("name", d.getName());
                o.put("address", d.getAddress());
                o.put("type", d.getType());
                arr.put(o);
            }
            JSObject r = new JSObject();
            r.put("devices", arr);
            call.resolve(r);
        } catch (SecurityException e) {
            call.reject("Permiso de Bluetooth denegado");
        }
    }

    private void doConnect(PluginCall call) {
        final String addr = call.getString("address");
        new Thread(() -> {
            try {
                close();
                BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
                try { a.cancelDiscovery(); } catch (SecurityException ignored) {}
                BluetoothDevice d = a.getRemoteDevice(addr);
                BluetoothSocket s;
                try {
                    s = d.createRfcommSocketToServiceRecord(SPP);
                    s.connect();
                } catch (IOException first) {
                    s = (BluetoothSocket) d.getClass().getMethod("createRfcommSocket", int.class).invoke(d, 1);
                    s.connect();
                }
                sock = s;
                out = s.getOutputStream();
                final InputStream in = s.getInputStream();
                new Thread(() -> {
                    byte[] buf = new byte[1024];
                    try {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            JSObject o = new JSObject();
                            o.put("text", new String(buf, 0, n, "ISO-8859-1"));
                            notifyListeners("data", o);
                        }
                    } catch (IOException ignored) {}
                    notifyListeners("closed", new JSObject());
                }).start();
                call.resolve();
            } catch (Exception e) {
                call.reject("No se pudo conectar: " + e.getMessage());
            }
        }).start();
    }

    @PluginMethod
    public void write(PluginCall call) {
        try {
            if (out == null) { call.reject("No conectado"); return; }
            out.write(call.getString("text", "").getBytes("ISO-8859-1"));
            out.flush();
            call.resolve();
        } catch (IOException e) {
            call.reject("Error al enviar: " + e.getMessage());
        }
    }

    @PluginMethod
    public void disconnect(PluginCall call) {
        close();
        call.resolve();
    }

    private void close() {
        try { if (sock != null) sock.close(); } catch (IOException ignored) {}
        sock = null;
        out = null;
    }
}
