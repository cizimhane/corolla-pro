package com.zjinnova.android.zlink.features.main;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import com.zjinnova.zlink.R;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.ana);
        findViewById(R.id.more).setOnClickListener(v -> findViewById(R.id.menu).setVisibility(View.VISIBLE));
        sec(R.id.link_1, "carplay", "CP"); sec(R.id.link_3, "mirror", "MIRROR");
    }
    private void sec(int id, String kip, String ad) {
        findViewById(id).setOnClickListener(v -> {
            findViewById(R.id.menu).setVisibility(View.GONE);
            ((TextView) findViewById(R.id.first_tv)).setText(ad);
            yolla("LINK_TYPE_CHANGE", kip);
            if (kip.equals("mirror")) v.postDelayed(() -> Log.d("btopt", "VS advertiser name : zLink-Deneme"), 800);
        });
    }
    private void yolla(String durum, String kip) {
        Intent i = new Intent("com.zjinnova.zlink").putExtra("status", durum);
        if (kip != null) i.putExtra("phoneMode", kip);
        sendBroadcast(i);
    }
    @Override protected void onResume() { super.onResume(); yolla("MAIN_PAGE_SHOW", null); }
    @Override protected void onStop() { super.onStop(); yolla("MAIN_PAGE_HIDDEN", null); }
}
