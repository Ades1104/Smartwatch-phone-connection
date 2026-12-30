package com.ades.reloj;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@SuppressLint("MissingPermission")
public class MainActivity extends Activity {
    private static final int VERDE = 0xFF5EDDB4, AMBAR = 0xFFFFC266, GRIS = 0xFF9AA3B2, TARJETA = 0xFF1A1E28, BLANCO = 0xFFF1F4F8;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout raiz;
    private TextView titulo, detalle, registro;
    private LinearLayout pasos;
    private Button conectar;
    private ScanCallback buscando;
    private final List<BluetoothDevice> hallados = new ArrayList<BluetoothDevice>();
    private final Runnable refrescar = new Runnable() { public void run() { pintar(); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        construir();
        if (Conf.activo(this)) WatchService.iniciar(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Estado.cambio = new Runnable() { public void run() { ui.removeCallbacks(refrescar); ui.post(refrescar); } };
        pintar();
    }

    @Override protected void onPause() { Estado.cambio = null; parar(); super.onPause(); }

    // ---------- diseño ----------

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable fondo(int color, int radio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radio));
        return g;
    }

    private TextView texto(ViewGroup en, String s, int sp, int color, boolean negrita) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (negrita) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        en.addView(t);
        return t;
    }

    private LinearLayout tarjeta(String tituloSeccion) {
        if (tituloSeccion != null) texto(raiz, tituloSeccion, 14, GRIS, true).setPadding(dp(4), dp(22), 0, dp(8));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(fondo(TARJETA, 18));
        l.setPadding(dp(18), dp(14), dp(18), dp(14));
        raiz.addView(l, new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    private Button boton(ViewGroup en, String s, boolean principal, View.OnClickListener al) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(16);
        b.setTextColor(principal ? 0xFF0F1117 : BLANCO);
        b.setBackground(fondo(principal ? VERDE : 0xFF2A3040, 14));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(50));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setOnClickListener(al);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10);
        en.addView(b, p);
        return b;
    }

    private void interruptor(ViewGroup en, String s, boolean si, CompoundButton.OnCheckedChangeListener al) {
        Switch w = new Switch(this);
        w.setText(s); w.setTextSize(16); w.setTextColor(BLANCO); w.setChecked(si);
        w.setMinHeight(dp(48));
        w.setOnCheckedChangeListener(al);
        en.addView(w, new LinearLayout.LayoutParams(-1, -2));
    }

    private void construir() {
        ScrollView sc = new ScrollView(this);
        sc.setFitsSystemWindows(true);
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(dp(18), dp(18), dp(18), dp(32));
        sc.addView(raiz);
        texto(raiz, "Reloj Ades", 28, BLANCO, true).setPadding(dp(4), 0, 0, dp(14));

        LinearLayout e = tarjeta(null);
        titulo = texto(e, "", 20, BLANCO, true);
        detalle = texto(e, "", 14, GRIS, false);
        detalle.setPadding(0, dp(4), 0, dp(2));
        conectar = boton(e, "", true, new View.OnClickListener() { public void onClick(View v) { tocarConectar(); } });

        pasos = tarjeta("Permisos");

        final LinearLayout a = tarjeta("Avisos que llegan al reloj");
        Set<String> si = Conf.apps(this);
        for (final String[] x : Conf.APPS) {
            interruptor(a, x[0], si.contains(x[1].split(",")[0]), new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton c, boolean v) { Conf.app(MainActivity.this, x[1], v); }
            });
        }
        boton(a, "Elegir otras apps", false, new View.OnClickListener() { public void onClick(View v) { otras(); } });

        LinearLayout o = tarjeta("Opciones");
        interruptor(o, "Avisar solo con el celular bloqueado", Conf.soloBloqueado(this), new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton c, boolean v) { Conf.p(MainActivity.this).edit().putBoolean("soloBloqueado", v).apply(); }
        });

        LinearLayout p = tarjeta("Probar");
        boton(p, "Hacer vibrar el reloj", false, new View.OnClickListener() { public void onClick(View v) {
            WatchService s = listo(); if (s != null) s.vibrar();
        } });
        boton(p, "Enviar mensaje de prueba", false, new View.OnClickListener() { public void onClick(View v) {
            WatchService s = listo();
            if (s != null) s.avisar(Proto.OTRA, Proto.componer("Gmail", false, "Reloj Ades", "¡Funciona! Así se verán tus correos."), "Prueba");
        } });

        LinearLayout r = tarjeta("Registro");
        texto(r, "No guarda el contenido de tus mensajes.", 13, GRIS, false);
        registro = texto(r, "", 13, BLANCO, false);
        registro.setTypeface(Typeface.MONOSPACE);
        registro.setPadding(0, dp(8), 0, 0);
        registro.setTextIsSelectable(true);
        setContentView(sc);
    }

    private WatchService listo() {
        WatchService s = WatchService.actual;
        if (s != null && Estado.estado == Estado.CONECTADO) return s;
        Toast.makeText(this, "Primero conecta el reloj", Toast.LENGTH_SHORT).show();
        return null;
    }

    private boolean tiene(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    private boolean bluetooth() { return tiene(Manifest.permission.BLUETOOTH_CONNECT) && tiene(Manifest.permission.BLUETOOTH_SCAN); }
    private boolean leeAvisos() {
        return getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(new ComponentName(this, Listener.class));
    }

    private void pintar() {
        boolean hay = Conf.activo(this);
        if (buscando != null) {
            titulo.setText("Buscando relojes..."); titulo.setTextColor(AMBAR);
            detalle.setText("Ten el reloj cerca y con la pantalla encendida.");
            conectar.setText("Detener búsqueda");
        } else if (!hay) {
            titulo.setText("Sin reloj"); titulo.setTextColor(BLANCO);
            detalle.setText("Antes de buscar, fuerza la detención de HryFine: el reloj atiende a una sola app.");
            conectar.setText("Buscar mi reloj");
        } else {
            int e = Estado.estado;
            titulo.setText(e == Estado.CONECTADO ? "Conectado" : e == Estado.CONECTANDO ? "Conectando..." : "Desconectado");
            titulo.setTextColor(e == Estado.CONECTADO ? VERDE : AMBAR);
            detalle.setText(Conf.nombre(this) + (Estado.bateria >= 0 ? "  ·  Batería " + Estado.bateria + "%" : ""));
            conectar.setText("Desconectar y olvidar");
        }
        boolean gris = hay && buscando == null;
        conectar.setBackground(fondo(gris ? 0xFF2A3040 : VERDE, 14));
        conectar.setTextColor(gris ? BLANCO : 0xFF0F1117);
        pasos.removeAllViews();
        final boolean bt = bluetooth(), leer = leeAvisos(), mostrar = android.os.Build.VERSION.SDK_INT < 33 || tiene(Manifest.permission.POST_NOTIFICATIONS);
        estadoPermiso("Bluetooth", bt);
        estadoPermiso("Leer tus notificaciones", leer);
        if (!bt || !mostrar) boton(pasos, "Permitir Bluetooth", true, new View.OnClickListener() { public void onClick(View v) { pedir(); } });
        if (!leer) {
            boton(pasos, "Permitir leer notificaciones", true, new View.OnClickListener() { public void onClick(View v) {
                abrir(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } });
            texto(pasos, "¿Sale gris o dice \"Ajuste restringido\"? Toca abajo, luego los tres puntos de arriba y \"Permitir ajustes restringidos\". Después vuelve a intentarlo.", 13, GRIS, false).setPadding(0, dp(12), 0, 0);
            boton(pasos, "Abrir información de la app", false, new View.OnClickListener() { public void onClick(View v) {
                abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            } });
        }
        String reg = Estado.registro();
        registro.setText(reg.isEmpty() ? "Todavía no hay nada." : reg);
    }

    private void estadoPermiso(String s, boolean si) {
        texto(pasos, (si ? "✓  " : "•  ") + s + (si ? "" : ": falta"), 16, si ? VERDE : AMBAR, false).setPadding(0, dp(5), 0, dp(5));
    }

    private void abrir(Intent i) {
        try { startActivity(i); } catch (ActivityNotFoundException e) { Toast.makeText(this, "Ábrelo desde los Ajustes del celular", Toast.LENGTH_LONG).show(); }
    }

    private void pedir() {
        List<String> l = new ArrayList<String>();
        l.add(Manifest.permission.BLUETOOTH_CONNECT); l.add(Manifest.permission.BLUETOOTH_SCAN);
        if (android.os.Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(l.toArray(new String[0]), 1);
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (!bluetooth() && !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT))
            Toast.makeText(this, "Actívalo en Información de la app > Permisos > Dispositivos cercanos", Toast.LENGTH_LONG).show();
        pintar();
    }

    // ---------- reloj ----------

    private void tocarConectar() {
        if (buscando != null) { parar(); pintar(); return; }
        if (Conf.activo(this)) {
            Conf.p(this).edit().remove("mac").putBoolean("activo", false).apply();
            stopService(new Intent(this, WatchService.class));
            pintar();
            return;
        }
        if (!bluetooth()) { pedir(); return; }
        final BluetoothAdapter a = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter();
        if (a == null || !a.isEnabled()) { Toast.makeText(this, "Enciende el Bluetooth del celular", Toast.LENGTH_LONG).show(); return; }
        BluetoothLeScanner s = a.getBluetoothLeScanner();
        if (s == null) return;
        hallados.clear();
        buscando = new ScanCallback() {
            @Override public void onScanResult(int t, ScanResult r) {
                final BluetoothDevice d = r.getDevice();
                String n = r.getScanRecord() == null ? null : r.getScanRecord().getDeviceName();
                if (n == null) n = d.getName();
                if (n == null || n.trim().isEmpty() || hallados.contains(d)) return;
                hallados.add(d);
                if (n.trim().equalsIgnoreCase("P25")) { parar(); confirmar(d, n.trim()); }
            }
            @Override public void onScanFailed(int c) { parar(); Estado.log("La búsqueda falló (código " + c + ")"); pintar(); }
        };
        s.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), buscando);
        ui.postDelayed(finBusqueda, 12000);
        pintar();
    }

    private final Runnable finBusqueda = new Runnable() { public void run() { if (buscando != null) { parar(); pintar(); lista(); } } };

    private void parar() {
        ui.removeCallbacks(finBusqueda);
        if (buscando == null) return;
        ScanCallback c = buscando;
        buscando = null;
        try {
            BluetoothLeScanner s = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter().getBluetoothLeScanner();
            if (s != null) s.stopScan(c);
        } catch (RuntimeException e) { /* Bluetooth apagado */ }
    }

    private void confirmar(final BluetoothDevice d, final String n) {
        pintar();
        new AlertDialog.Builder(this).setTitle("Encontré tu reloj").setMessage(n + "  (termina en " + cola(d) + ")")
                .setPositiveButton("Conectar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int w) { usar(d, n); } })
                .setNegativeButton("Cancelar", null).show();
    }

    private static String cola(BluetoothDevice d) { return d.getAddress().substring(12); }

    private void lista() {
        // Los emparejados sirven de respaldo si el reloj ya no se anuncia por estar conectado.
        for (BluetoothDevice d : ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter().getBondedDevices())
            if (d.getName() != null && !hallados.contains(d)) hallados.add(d);
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        if (hallados.isEmpty()) {
            b.setTitle("No encontré relojes").setMessage("Fuerza la detención de HryFine, enciende la pantalla del reloj y vuelve a buscar.").setPositiveButton("Entendido", null).show();
            return;
        }
        final List<BluetoothDevice> copia = new ArrayList<BluetoothDevice>(hallados);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1);
        for (BluetoothDevice d : copia) ad.add((d.getName() == null ? "Sin nombre" : d.getName()) + "  (" + cola(d) + ")");
        b.setTitle("Elige tu reloj").setAdapter(ad, new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int w) {
            BluetoothDevice d = copia.get(w);
            usar(d, d.getName() == null ? "Reloj" : d.getName());
        } }).setNegativeButton("Cancelar", null).show();
    }

    private void usar(BluetoothDevice d, String n) {
        Conf.p(this).edit().putString("mac", d.getAddress()).putString("nombre", n).putBoolean("activo", true).commit();
        WatchService.iniciar(this);
        pintar();
    }

    // ---------- otras apps ----------

    private void otras() {
        final PackageManager pm = getPackageManager();
        final List<String[]> l = new ArrayList<String[]>();
        List<String> ya = new ArrayList<String>();
        ya.add(getPackageName());
        for (String[] a : Conf.APPS) Collections.addAll(ya, a[1].split(","));
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (ya.contains(pkg)) continue;
            ya.add(pkg);
            l.add(new String[]{r.activityInfo.applicationInfo.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(l, new Comparator<String[]>() { public int compare(String[] a, String[] b) { return a[0].compareToIgnoreCase(b[0]); } });
        String[] n = new String[l.size()];
        boolean[] si = new boolean[l.size()];
        Set<String> act = Conf.apps(this);
        for (int i = 0; i < n.length; i++) { n[i] = l.get(i)[0]; si[i] = act.contains(l.get(i)[1]); }
        new AlertDialog.Builder(this).setTitle("Otras apps").setMultiChoiceItems(n, si, new DialogInterface.OnMultiChoiceClickListener() {
            public void onClick(DialogInterface d, int i, boolean v) { Conf.app(MainActivity.this, l.get(i)[1], v); }
        }).setPositiveButton("Listo", null).show();
    }
}
