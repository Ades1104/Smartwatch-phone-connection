package com.ades.reloj;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

final class Conf {
    static final String[][] APPS = {
        {"WhatsApp", "com.whatsapp"}, {"Instagram", "com.instagram.android"},
        {"Gmail", "com.google.android.gm"}, {"TikTok", "com.zhiliaoapp.musically,com.ss.android.ugc.trill"},
        {"Messenger", "com.facebook.orca"}, {"Facebook", "com.facebook.katana"},
    };
    private Conf() {}

    static SharedPreferences p(Context c) { return c.getSharedPreferences("conf", Context.MODE_PRIVATE); }
    static String mac(Context c) { return p(c).getString("mac", ""); }
    static String nombre(Context c) { return p(c).getString("nombre", "Reloj"); }
    static boolean activo(Context c) { return p(c).getBoolean("activo", false) && !mac(c).isEmpty(); }
    static boolean soloBloqueado(Context c) { return p(c).getBoolean("soloBloqueado", false); }

    static Set<String> apps(Context c) {
        Set<String> def = new HashSet<String>(Arrays.asList("com.whatsapp", "com.instagram.android",
                "com.google.android.gm", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill"));
        return new LinkedHashSet<String>(p(c).getStringSet("apps", def));
    }

    static void app(Context c, String paquetes, boolean si) {
        Set<String> s = apps(c);
        for (String x : paquetes.split(",")) if (si) s.add(x); else s.remove(x);
        p(c).edit().putStringSet("apps", s).apply();
    }

    static int tipo(String pkg) {
        if (pkg.startsWith("com.whatsapp")) return Proto.WHATSAPP;
        if (pkg.equals("com.instagram.android")) return Proto.INSTAGRAM;
        if (pkg.equals("com.facebook.katana")) return Proto.FACEBOOK;
        if (pkg.equals("com.twitter.android")) return Proto.X;
        return Proto.OTRA;
    }

    static String etiqueta(Context c, String pkg) {
        for (String[] a : APPS) if (Arrays.asList(a[1].split(",")).contains(pkg)) return a[0];
        try {
            return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) { return "App"; }
    }
}
