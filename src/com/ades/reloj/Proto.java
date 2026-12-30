package com.ades.reloj;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Protocolo HryFine (tramas DF / confirmaciones FD). Sin dependencias de Android.
 * Basado en la documentación de github.com/MehdiAani/gs500-companion (MIT).
 * A propósito no existe aquí nada del canal 0xFF00 (firmware y carátulas).
 */
final class Proto {
    static final int SMS = 1, FACEBOOK = 4, X = 5, WHATSAPP = 8, INSTAGRAM = 10, OTRA = 11;
    static final int MAX_TEXTO = 180;

    static final class Trama {
        final boolean ack; final int cat, sub, estado; final byte[] datos;
        Trama(boolean ack, int cat, int sub, int estado, byte[] datos) {
            this.ack = ack; this.cat = cat; this.sub = sub; this.estado = estado; this.datos = datos;
        }
    }

    private Proto() {}

    static int suma(byte[] b) {
        int s = 0;
        for (int i = 0; i < b.length; i++) if (i != 3) s += b[i] & 0xFF;
        return s & 0xFF;
    }

    static byte[] trama(int cat, int sub, byte... p) {
        byte[] o = new byte[9 + p.length];
        int n = p.length + 5;
        o[0] = (byte) 0xDF; o[1] = (byte) (n >> 8); o[2] = (byte) n;
        o[4] = (byte) cat; o[5] = 1; o[6] = (byte) sub;
        o[7] = (byte) (p.length >> 8); o[8] = (byte) p.length;
        System.arraycopy(p, 0, o, 9, p.length);
        o[3] = (byte) suma(o);
        return o;
    }

    static byte[] ack(int cat, int sub) {
        byte[] o = {(byte) 0xFD, 0, 5, 0, (byte) cat, (byte) sub, 0, 0, 1};
        o[3] = (byte) suma(o);
        return o;
    }

    static byte[] info() { return trama(0xF3, 0); }
    static byte[] saludo() { return trama(3, 0, "hryfine1".getBytes(StandardCharsets.US_ASCII)); }
    static byte[] vibrar(boolean si) { return trama(2, 0x0B, (byte) (si ? 1 : 0)); }

    static byte[] hora(int a, int mes, int d, int h, int m, int s) {
        int y = Math.max(0, Math.min(63, a - 2000));
        return trama(2, 1, (byte) (y << 2 | mes >> 2), (byte) ((mes & 3) << 6 | d << 1 | h >> 4),
                (byte) ((h & 15) << 4 | m >> 2), (byte) ((m & 3) << 6 | s));
    }

    static byte[] aviso(int tipo, String texto) {
        byte[] t = recortar(texto, MAX_TEXTO).getBytes(StandardCharsets.UTF_8);
        byte[] p = new byte[3 + t.length];
        p[0] = (byte) tipo;
        System.arraycopy(t, 0, p, 3, t.length);
        return trama(2, 0x12, p);
    }

    /** Quita emojis y caracteres invisibles que el reloj dibuja como cuadritos. */
    static String limpiar(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (c == '\n' || c == '\t' || c == 0xA0 || c == 0x202F) { b.append(' '); continue; }
            int t = Character.getType(c);
            boolean simbolo = c > 0xFFFF || c < 0x20 || (c >= 0x2190 && c <= 0x2BFF)
                    || (c >= 0xFE00 && c <= 0xFE0F) || c == 0x20E3 || c == 0xFFFC
                    || t == Character.FORMAT || t == Character.SURROGATE || t == Character.CONTROL;
            if (simbolo) continue;
            if (c == 0x2018 || c == 0x2019) c = '\'';
            else if (c == 0x201C || c == 0x201D) c = '"';
            else if (c == 0x2013 || c == 0x2014) c = '-';
            if (c == 0x2026) { b.append("..."); continue; }
            b.appendCodePoint(c);
        }
        return b.toString().replaceAll(" +", " ").trim();
    }

    static String recortar(String s, int max) {
        int usados = 0, i = 0;
        while (i < s.length()) {
            int c = s.codePointAt(i);
            int n = c < 0x80 ? 1 : c < 0x800 ? 2 : c < 0x10000 ? 3 : 4;
            if (usados + n > max) break;
            usados += n;
            i += Character.charCount(c);
        }
        return s.substring(0, i);
    }

    /** WhatsApp ya usa su propio ícono; Gmail o TikTok salen con uno genérico, así que llevan el nombre. */
    static String componer(String app, boolean iconoPropio, String titulo, String texto) {
        String t = limpiar(titulo), x = limpiar(texto);
        if (t.isEmpty() && x.isEmpty()) return (texto == null || texto.isEmpty()) ? "" : app + ": (emoji)";
        if (x.isEmpty()) x = (texto != null && !texto.trim().isEmpty()) ? "(emoji)" : "";
        String cab = t;
        if (!iconoPropio) cab = t.isEmpty() || t.equalsIgnoreCase(app) ? app : app + ": " + t;
        if (cab.isEmpty()) return x;
        cab = recortar(cab, 60);
        return x.isEmpty() ? cab : cab + ": " + x;
    }

    /** "2 mensajes nuevos", "5 mensajes de 2 chats": resúmenes, no mensajes. */
    static boolean esResumen(String texto) {
        String t = limpiar(texto).toLowerCase();
        return t.matches("\\d+ (mensajes?( nuevos?)?|new messages?|messages?)( (de|from) \\d+ (chats?|conversaciones|conversations))?")
                || t.matches("(buscando|comprobando) .*mensajes.*") || t.matches("checking for new messages.*");
    }

    static final class Lector {
        private byte[] buf = new byte[0];

        synchronized void reiniciar() { buf = new byte[0]; }

        synchronized List<Trama> meter(byte[] trozo) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(buf, 0, buf.length); o.write(trozo, 0, trozo.length);
            byte[] b = o.toByteArray();
            List<Trama> r = new ArrayList<Trama>();
            int i = 0;
            while (i < b.length) {
                int c = b[i] & 0xFF, quedan = b.length - i;
                if (c != 0xDF && c != 0xFD) { i++; continue; }
                if (quedan < 9) break;
                int total = 9;
                if (c == 0xDF) {
                    int n = (b[i + 1] & 0xFF) << 8 | b[i + 2] & 0xFF;
                    total = n + 4;
                    if (n < 5 || total > 4096) { i++; continue; }
                    if (quedan < total) break;
                }
                byte[] f = Arrays.copyOfRange(b, i, i + total);
                if ((f[3] & 0xFF) != suma(f)) { i++; continue; }
                if (c == 0xFD) r.add(new Trama(true, f[4] & 0xFF, f[5] & 0xFF, f[8] & 0xFF, new byte[0]));
                else r.add(new Trama(false, f[4] & 0xFF, f[6] & 0xFF, 1, Arrays.copyOfRange(f, 9, total)));
                i += total;
            }
            buf = Arrays.copyOfRange(b, i, b.length);
            return r;
        }
    }
}
