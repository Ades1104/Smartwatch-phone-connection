package com.ades.reloj;

import android.app.KeyguardManager;
import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.LinkedHashMap;
import java.util.Map;

public class Listener extends NotificationListenerService {
    private final Map<String, Boolean> vistos = new LinkedHashMap<String, Boolean>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> e) { return size() > 200; }
    };

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        try { procesar(sbn); } catch (RuntimeException e) { Estado.log("Aviso ignorado: " + e.getClass().getSimpleName()); }
    }

    void procesar(StatusBarNotification sbn) {
        if (sbn == null || !Conf.activo(this)) return;
        String pkg = sbn.getPackageName();
        if (pkg.equals(getPackageName()) || !Conf.apps(this).contains(pkg)) return;
        Notification n = sbn.getNotification();
        if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_GROUP_SUMMARY)) != 0) return;
        Bundle x = n.extras;
        String titulo = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String texto = str(x.getCharSequence(Notification.EXTRA_TEXT));
        long cuando = 0;
        Parcelable[] ms = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms != null && ms.length > 0 && ms[ms.length - 1] instanceof Bundle) {
            Bundle m = (Bundle) ms[ms.length - 1];
            cuando = m.getLong("time");
            // En WhatsApp, un mensaje sin remitente es el que uno mismo respondió.
            if (pkg.startsWith("com.whatsapp") && m.get("sender") == null && m.get("sender_person") == null) return;
            String t = str(m.getCharSequence("text"));
            if (!t.isEmpty()) texto = t;
        }
        if (pkg.equals("com.google.android.gm")) {
            // En Gmail el texto corto es el asunto; el grande repite asunto y cuerpo.
            String g = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (!g.isEmpty()) texto = g;
        }
        if (Proto.esResumen(texto)) return;
        String clave = sbn.getKey() + "|" + titulo + "|" + texto + "|" + cuando;
        if (vistos.put(clave, true) != null) return;
        if (Conf.soloBloqueado(this) && !((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()) return;
        int tipo = Conf.tipo(pkg);
        String app = Conf.etiqueta(this, pkg);
        String msg = Proto.componer(app, tipo != Proto.OTRA, titulo, texto);
        if (msg.isEmpty()) return;
        // Nunca se guarda el contenido en el registro, solo el nombre de la app.
        WatchService s = WatchService.actual;
        if (s != null) s.avisar(tipo, msg, app); else Estado.log(app + ": llegó, pero el servicio está apagado");
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }
}
