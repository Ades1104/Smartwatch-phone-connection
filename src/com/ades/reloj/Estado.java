package com.ades.reloj;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** Estado compartido entre el servicio y la pantalla. */
final class Estado {
    static final int APAGADO = 0, CONECTANDO = 1, CONECTADO = 2;
    static volatile int estado = APAGADO;
    static volatile int bateria = -1;
    static volatile String firmware = "";
    static volatile Runnable cambio;
    private static final ArrayDeque<String> reg = new ArrayDeque<String>();
    private Estado() {}

    static void log(String s) {
        synchronized (reg) {
            reg.addFirst(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + s);
            while (reg.size() > 80) reg.removeLast();
        }
        aviso();
    }
    static String registro() {
        StringBuilder b = new StringBuilder();
        synchronized (reg) { for (String s : reg) b.append(s).append('\n'); }
        return b.toString();
    }
    static void poner(int e) { estado = e; if (e != CONECTADO) bateria = -1; aviso(); }
    static void aviso() { Runnable r = cambio; if (r != null) r.run(); }
}
