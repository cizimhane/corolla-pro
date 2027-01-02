package android.tw.john;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import java.util.HashMap;
import java.util.Map;

/** Yalnizca sanal cihaz testi icin sahte Bluetooth modulu. Yayinlanan surumde yer almaz. */
public class TWUtil {
    public static class TWObject { public Object obj3, obj4; }
    private static int hfp = 0;
    private static int arama = 0;
    private static int frekans = 9810;
    private int kanal = 0;
    private static int ses = 24; private static boolean acildi = false;
    private static boolean geride() { try { return "1".equals(Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, "debug.corolla.sessiz")); } catch (Exception e) { return false; } }
    private final Map<String, Handler> h = new HashMap<>();
    private final Handler saat = new Handler(Looper.getMainLooper());

    public TWUtil() {}
    public int open(short[] olay) { return 0; }
    public TWUtil(int kanal) { if (kanal != 8 && kanal != 1 && kanal != 16) throw new IllegalArgumentException(); this.kanal = kanal; }
    public int open(short[] olay, int hiz) { return 0; }
    public int start() { return 0; }
    public int stop() { return 0; }
    public int close() { h.clear(); return 0; }
    public void addHandler(String ad, Handler x) { h.put(ad, x); if (ad.equals("CorollaProRadyo")) direksiyon(""); if (kanal == 8) listeSorusu = 0; }
    /** Aractaki gibi: ilk listede yalnizca eski telefon gelir, digerini fabrika uygulamasi okumus olur. */
    private int listeSorusu = 0;
    private void direksiyon(String son) {
        String v = son;
        try { v = String.valueOf(Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, "debug.corolla.tus")); } catch (Exception e) { }
        if (!v.equals(son) && v.contains(",")) { String[] p = v.split(","); radyo(513, Integer.parseInt(p[0]), Integer.parseInt(p[1]), null); }
        final String y = v; if (!h.isEmpty()) saat.postDelayed(() -> direksiyon(y), 300);
    }
    public void removeHandler(String ad) { h.remove(ad); }

    private void yolla(long ms, int ne, int a, String adres, String ad) {
        saat.postDelayed(() -> {
            if (ne == 7) hfp = a;
            for (Handler x : h.values()) {
                TWObject o = new TWObject(); o.obj3 = adres; o.obj4 = ad;
                x.sendMessage(Message.obtain(x, ne, a, 0, o));
            }
        }, ms);
    }
    public int write(int ne) { if (ne == 8) yolla(30, 9, hfp == 2 ? 3 : 0, null, null); return 0; }
    public int write(int ne, int a) {
        android.util.Log.i("SahteModul", kanal + ":" + ne + "," + a);
        if (kanal == 1 && ne == 515 && a == 255) { boolean g = geride(); if (!g) acildi = false; radyo(515, ses | (g && !acildi ? 0x80000000 : 0), 0x80000028, null); return 0; }
        if (kanal == 1) {
            if (ne == 1025 && a == 0 || ne == 516) throw new IllegalStateException("yasak komut");
            if (ne == 1025 && a == 255) { radyo(1025, 2, frekans, "TRT FM"); int[] l = {8880, 9500, 9810, 10220}; for (int i = 0; i < l.length; i++) radyo(1026, i, l[i], null); }
            if (ne == 40448) radyo(40448, a, 0, null);
            return 0;
        }
        if (ne == 3 && a == 1 && hfp == 2) yolla(30, 4, 0, "001122AABBCC", "Deneme iPhone");
        if (ne == 22 && a == 255 && hfp == 2) { String[][] r = {{"Ayşe Deneme", "+90 532 111 22 33"}, {"Burak Deneme", "0533 444 55 66"}, {"Çınar Deneme", "0212 555 00 11"}}; for (int i = 0; i < r.length; i++) yolla(40 + i * 10, 24, i, r[i][1], r[i][0]); }
        if (ne == 26 && hfp == 2) { yolla(40, 27, 0, "05334445566", "Burak Deneme"); yolla(50, 27, 1 | (1 << 24), "02125550011", null); yolla(60, 27, 2 | (3 << 24), "05321112233", "Ayşe Deneme"); }
        if (ne == 10 && a == 255) yolla(30, 11, arama, arama == 0 ? null : "05321112233", null);
        if (ne == 10 && a == 0) { arama = 0; yolla(50, 11, 0, null, null); }
        if (ne == 3 && a == 3) { if (listeSorusu++ > 0) yolla(40, 4, 1, "001122AABBCC", "Deneme iPhone"); yolla(50, 4, 2, "001122AABBDD", "Eski telefon"); }
        if (ne == 6 && a == 0) yolla(50, 7, 0, null, null);
        return 0;
    }
    private void radyo(int ne, int a, int b, Object o) { saat.postDelayed(() -> { for (Handler x : h.values()) x.sendMessage(Message.obtain(x, ne, a, b, o)); }, 30); }
    public int write(int ne, int a, int b) {
        android.util.Log.i("SahteModul", kanal + ":" + ne + "," + a + "," + b);
        if (kanal == 16 && ne == 515) { if (a == 0 && b == 0) acildi = true; if (a == 1) ses = b; return 0; }
        if (kanal == 1) {
            if (ne == 1025 && a == 0) throw new IllegalStateException("yasak komut");
            if (ne == 1026 && a == 255) { frekans = b; radyo(1025, 2, b, null); }
            if (ne == 1025 && a == 1) { frekans += b == 0 ? 60 : -60; radyo(1025, 2, frekans, null); }
            if (ne == 40465) radyo(769, b == 1 ? 1 : 0, 0, null);
        }
        return 0;
    }
    public int write(int ne, int a, int b, Object x, Object y) {
        android.util.Log.i("SahteModul", kanal + ":" + ne + "," + a + " metin " + (ne == 6 ? x : ""));
        if (ne == 10 && a == 3) { arama = 2; yolla(300, 11, 3, String.valueOf(x), null); yolla(2000, 11, 2, String.valueOf(x), null); }
        if (ne == 6 && a == 1 && "001122AABBCC".equals(x)) { yolla(50, 7, 1, null, null); yolla(1800, 7, 2, null, null); }
        return 0;
    }
}
