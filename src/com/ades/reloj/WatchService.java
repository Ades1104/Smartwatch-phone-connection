package com.ades.reloj;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Calendar;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Mantiene la conexión con el reloj. Toda operación Bluetooth pasa por un único hilo. */
@SuppressLint("MissingPermission")
public class WatchService extends Service {
    private static final UUID NUS = u("6e400001-b5a3-f393-e0a9-e50e24dcca9f"), RX = u("6e400002-b5a3-f393-e0a9-e50e24dcca9f"),
            TX = u("6e400003-b5a3-f393-e0a9-e50e24dcca9f"), CCCD = u("00002902-0000-1000-8000-00805f9b34fb"),
            BAT_S = u("0000180f-0000-1000-8000-00805f9b34fb"), BAT = u("00002a19-0000-1000-8000-00805f9b34fb");
    static volatile WatchService actual;

    private final ScheduledExecutorService hilo = crearHilo();
    private final LinkedBlockingQueue<Object> op = new LinkedBlockingQueue<Object>();
    private final LinkedBlockingQueue<Proto.Trama> llegadas = new LinkedBlockingQueue<Proto.Trama>();
    private final Proto.Lector lector = new Proto.Lector();
    private volatile BluetoothGatt gatt;
    private volatile int mtu = 23;
    private volatile boolean listo;
    private volatile boolean fin;
    private int fallos;
    private ScheduledFuture<?> reintento;
    private PowerManager.WakeLock despierto;

    private static UUID u(String s) { return UUID.fromString(s); }

    private static ScheduledExecutorService crearHilo() {
        ScheduledThreadPoolExecutor e = new ScheduledThreadPoolExecutor(1);
        e.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        return e;
    }

    static boolean permiso(Context c) {
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }
    static void iniciar(Context c) {
        if (!permiso(c)) return;
        try { c.startForegroundService(new Intent(c, WatchService.class)); }
        catch (RuntimeException e) { Estado.log("Android no dejó iniciar el servicio"); }
    }

    private final BroadcastReceiver radio = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int s = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
            if (s == BluetoothAdapter.STATE_ON) programar(1);
            else if (s == BluetoothAdapter.STATE_OFF) {
                Estado.log("Bluetooth apagado");
                enHilo(new Runnable() { public void run() { cerrar(); Estado.poner(Estado.CONECTANDO); } });
            }
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        despierto = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reloj:enviar");
        despierto.setReferenceCounted(false);
        NotificationChannel ch = new NotificationChannel("con", "Conexión con el reloj", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        registerReceiver(radio, new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
        actual = this;
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        try {
            startForeground(1, nota("Conectando con " + Conf.nombre(this)), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } catch (RuntimeException e) { Estado.log("Falta el permiso de Bluetooth"); stopSelf(); return START_NOT_STICKY; }
        if (!Conf.activo(this)) { stopSelf(); return START_NOT_STICKY; }
        if (!listo) programar(0);
        return START_STICKY;
    }

    @Override public void onDestroy() {
        fin = true;
        actual = null;
        unregisterReceiver(radio);
        op.offer(Boolean.FALSE);
        final BluetoothGatt g = gatt;
        gatt = null; listo = false;
        if (g != null) { try { g.disconnect(); g.close(); } catch (RuntimeException e) { /* ya cerrado */ } }
        hilo.shutdownNow();
        Estado.poner(Estado.APAGADO);
        super.onDestroy();
    }

    private Notification nota(String t) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "con").setSmallIcon(R.drawable.ic_stat).setContentTitle("Reloj Ades")
                .setContentText(t).setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true).build();
    }
    private void mostrar(String t) { if (!fin) getSystemService(NotificationManager.class).notify(1, nota(t)); }

    private void enHilo(final Runnable r) {
        try {
            hilo.execute(new Runnable() { public void run() {
                try { r.run(); } catch (RuntimeException e) { Estado.log("Error: " + e.getClass().getSimpleName()); }
            } });
        } catch (RejectedExecutionException e) { /* servicio cerrándose */ }
    }

    // ---------- conexión ----------

    private synchronized void programar(int seg) {
        if (fin) return;
        if (reintento != null) reintento.cancel(false);
        try {
            reintento = hilo.schedule(new Runnable() { public void run() {
                try { abrir(); } catch (RuntimeException e) { Estado.log("No se pudo abrir: " + e.getClass().getSimpleName()); }
            } }, seg, TimeUnit.SECONDS);
        } catch (RejectedExecutionException e) { /* servicio cerrándose */ }
    }

    private void cerrar() {
        BluetoothGatt g = gatt;
        gatt = null; listo = false;
        if (g != null) { try { g.disconnect(); g.close(); } catch (RuntimeException e) { /* ya cerrado */ } }
    }

    private void abrir() {
        if (listo) return;
        cerrar();
        Estado.poner(Estado.CONECTANDO);
        BluetoothAdapter a = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter();
        if (a == null || !a.isEnabled()) { Estado.log("Enciende el Bluetooth del celular"); return; }
        lector.reiniciar(); llegadas.clear(); mtu = 23;
        // Tras varios fallos se deja que el propio Bluetooth espere al reloj: gasta menos batería.
        boolean esperar = fallos >= 3;
        Estado.log(esperar ? "Esperando a que el reloj esté cerca" : "Conectando...");
        gatt = a.getRemoteDevice(Conf.mac(this)).connectGatt(this, esperar, cb, BluetoothDevice.TRANSPORT_LE);
        if (gatt == null) { fallos++; programar(5); }
    }

    private void caida(BluetoothGatt g, String motivo) {
        if (g != gatt || fin) return;
        cerrar();
        fallos++;
        Estado.log(motivo);
        Estado.poner(Estado.CONECTANDO);
        mostrar("Buscando a " + Conf.nombre(this));
        programar(Math.min(30, 2 * fallos));
    }

    private void preparar(BluetoothGatt g) {
        if (g != gatt) return;
        op.clear();
        if (!g.discoverServices() || !ok(10)) { caida(g, "El reloj no mostró sus servicios"); return; }
        op.clear();
        if (g.requestMtu(256)) ok(4);
        BluetoothGattService s = g.getService(NUS);
        if (s == null || s.getCharacteristic(RX) == null || s.getCharacteristic(TX) == null) {
            caida(g, "Este aparato no usa el sistema de HryFine"); return;
        }
        if (!escuchar(g, s.getCharacteristic(TX))) { caida(g, "No se pudo escuchar al reloj"); return; }
        listo = true;
        enviar(Proto.info());
        boolean saludo = enviar(Proto.saludo());
        hora();
        if (g != gatt || !listo) return;
        BluetoothGattService b = g.getService(BAT_S);
        BluetoothGattCharacteristic c = b == null ? null : b.getCharacteristic(BAT);
        if (c != null) {
            op.clear();
            if (g.readCharacteristic(c)) {
                Object r = esperarOp(3);
                if (r instanceof byte[] && ((byte[]) r).length > 0) Estado.bateria = ((byte[]) r)[0] & 0xFF;
            }
            escuchar(g, c);
        }
        if (g != gatt || !listo) return;
        fallos = 0;
        Estado.poner(Estado.CONECTADO);
        Estado.log(saludo ? "Conectado: el reloj respondió" : "Conectado, pero el reloj no confirmó el saludo");
        mostrar("Conectado a " + Conf.nombre(this));
    }

    private boolean escuchar(BluetoothGatt g, BluetoothGattCharacteristic c) {
        if (!g.setCharacteristicNotification(c, true)) return false;
        BluetoothGattDescriptor d = c.getDescriptor(CCCD);
        if (d == null) return true;
        d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
        for (int k = 0; k < 4; k++) {   // Android dice "ocupado" si aún termina otra operación
            op.clear();
            if (g.writeDescriptor(d)) return ok(4);
            if (!pausa(150)) return false;
        }
        return false;
    }

    private Object esperarOp(int seg) {
        try { return op.poll(seg, TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return null; }
    }
    private static boolean pausa(long ms) {
        try { Thread.sleep(ms); return true; }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
    }
    private boolean ok(int seg) { return Boolean.TRUE.equals(esperarOp(seg)); }

    // ---------- envío ----------

    private boolean escribir(byte[] datos) {
        BluetoothGatt g = gatt;
        BluetoothGattService s = g == null ? null : g.getService(NUS);
        BluetoothGattCharacteristic c = s == null ? null : s.getCharacteristic(RX);
        if (c == null) return false;
        boolean sin = (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0;
        c.setWriteType(sin ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        int max = Math.max(20, mtu - 3);
        for (int i = 0; i < datos.length; i += max) {
            c.setValue(Arrays.copyOfRange(datos, i, Math.min(datos.length, i + max)));
            boolean salio = false;
            for (int k = 0; k < 4 && !salio; k++) {
                op.clear();
                salio = g.writeCharacteristic(c);
                if (!salio && !pausa(150)) return false;
            }
            if (!salio || !ok(4)) return false;
        }
        return true;
    }

    /** Envía una orden y espera la confirmación del reloj. */
    private boolean enviar(byte[] f) {
        if (!listo || !escribir(f)) return false;
        long limite = System.nanoTime() + 3000000000L;
        while (listo) {
            long queda = limite - System.nanoTime();
            if (queda <= 0) return false;
            Proto.Trama t;
            try { t = llegadas.poll(queda, TimeUnit.NANOSECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
            if (t == null) return false;
            if (t.ack) { if (t.cat == (f[4] & 0xFF) && t.sub == (f[6] & 0xFF)) return t.estado == 1; }
            else atender(t);
        }
        return false;
    }

    private void atender(Proto.Trama t) {
        escribir(Proto.ack(t.cat, t.sub));
        if (t.cat == 0xF3 && t.datos.length > 0) {
            String v = new String(t.datos, StandardCharsets.UTF_8).replaceAll("[^\\x20-\\x7E]", "").trim();
            if (!v.isEmpty()) { Estado.firmware = v; Estado.log("Firmware: " + v); }
        }
    }

    private void hora() {
        Calendar c = Calendar.getInstance();
        enviar(Proto.hora(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND)));
    }

    void avisar(final int tipo, final String texto, final String app) {
        despierto.acquire(15000);
        enHilo(new Runnable() { public void run() {
            if (!listo) { Estado.log(app + ": no enviado, reloj desconectado"); return; }
            Estado.log(enviar(Proto.aviso(tipo, texto)) ? app + ": enviado ✓" : app + ": enviado, sin confirmación");
        } });
    }

    void vibrar() {
        enHilo(new Runnable() { public void run() {
            boolean r = enviar(Proto.vibrar(true));
            if (!pausa(1400)) return;
            enviar(Proto.vibrar(false));
            Estado.log(r ? "Vibración: el reloj confirmó ✓" : "Vibración: sin confirmación");
        } });
    }

    private final BluetoothGattCallback cb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(final BluetoothGatt g, final int st, int nuevo) {
            if (nuevo == BluetoothGatt.STATE_CONNECTED && st == BluetoothGatt.GATT_SUCCESS) {
                enHilo(new Runnable() { public void run() { preparar(g); } });
            } else if (nuevo == BluetoothGatt.STATE_DISCONNECTED || st != BluetoothGatt.GATT_SUCCESS) {
                if (g == gatt) { listo = false; op.offer(Boolean.FALSE); }
                enHilo(new Runnable() { public void run() { caida(g, "Se cortó la conexión (código " + st + ")"); } });
            }
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int st) { op.offer(st == 0); }
        @Override public void onMtuChanged(BluetoothGatt g, int m, int st) { if (st == 0) mtu = m; op.offer(st == 0); }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int st) { op.offer(st == 0); }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int st) { op.offer(st == 0); }
        @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int st) {
            byte[] v = c.getValue();
            op.offer(st == 0 && v != null ? v : Boolean.FALSE);
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            byte[] v = c.getValue();
            if (g != gatt || v == null) return;
            if (BAT.equals(c.getUuid())) { if (v.length > 0) { Estado.bateria = v[0] & 0xFF; Estado.aviso(); } return; }
            if (!TX.equals(c.getUuid())) return;
            for (Proto.Trama t : lector.meter(v)) llegadas.offer(t);
            // Si nadie está esperando una respuesta, igual hay que confirmarle al reloj lo que mandó.
            enHilo(new Runnable() { public void run() {
                Proto.Trama t;
                while ((t = llegadas.poll()) != null) if (!t.ack) atender(t);
            } });
        }
    };
}
