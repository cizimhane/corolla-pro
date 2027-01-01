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
    private final Map<String, Handler> h = new HashMap<>();
    private final Handler saat = new Handler(Looper.getMainLooper());

    public TWUtil() {}
    public int open(short[] olay) { return 0; }
    public TWUtil(int kanal) { if (kanal != 8) throw new IllegalArgumentException(); }
    public int open(short[] olay, int hiz) { return 0; }
    public int start() { return 0; }
    public int stop() { return 0; }
    public int close() { h.clear(); return 0; }
    public void addHandler(String ad, Handler x) { h.put(ad, x); }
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
        if (ne == 3 && a == 3) { yolla(40, 4, 1, "001122AABBCC", "Deneme iPhone"); yolla(50, 4, 2, "001122AABBDD", "Eski telefon"); }
        if (ne == 6 && a == 0) yolla(50, 7, 0, null, null);
        return 0;
    }
    public int write(int ne, int a, int b) { return 0; }
    public int write(int ne, int a, int b, Object x, Object y) {
        if (ne == 6 && a == 1 && "001122AABBCC".equals(x)) { yolla(50, 7, 1, null, null); yolla(1800, 7, 2, null, null); }
        return 0;
    }
}
