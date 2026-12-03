package com.vesper.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Receives setup values pushed over ADB (protected by android.permission.DUMP so ordinary apps
 * on the device cannot overwrite API keys, NextDNS profile IDs, or the Live TV server URL).
 */
public class ConfigReceiver extends BroadcastReceiver {
    private static final String TAG = "VesperConfig";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        SharedPreferences.Editor ed = U.prefs(context).edit();
        boolean changed = false;

        String nid = intent.getStringExtra("nextdns_id");
        if (nid != null) {
            nid = nid.trim();
            if (nid.isEmpty() || U.isValidNextDnsId(nid)) {
                ed.putString("nextdns_id", nid);
                changed = true;
            } else {
                Log.w(TAG, "Ignored invalid nextdns_id");
            }
        }
        String nkey = intent.getStringExtra("nextdns_key");
        if (nkey != null) {
            ed.putString("nextdns_key", nkey.trim());
            changed = true;
        }
        String tk = intent.getStringExtra("tmdb");
        if (tk != null) {
            ed.putString("tmdb_key", tk.trim());
            changed = true;
        }
        String nm = intent.getStringExtra("name");
        if (nm != null) {
            ed.putString(U.P_NAME, nm.trim());
            changed = true;
        }
        String lt = intent.getStringExtra("livetv");
        if (lt != null) {
            lt = lt.trim().replaceAll("/manifest\\.json$", "");
            if (lt.isEmpty() || lt.startsWith("https://")) {
                ed.putString(GuideActivity.P_SRC, lt);
                changed = true;
            } else {
                Log.w(TAG, "Ignored non-HTTPS livetv URL");
            }
        }
        String np = intent.getStringExtra("nuvio_pkg");
        if (np != null) {
            np = np.trim();
            if (np.isEmpty() || U.isValidPackageName(np)) {
                ed.putString(U.P_NUVIO_PKG, np);
                changed = true;
            }
        }
        String dk = intent.getStringExtra("dock");
        if (dk != null) {
            java.util.List<String> pkgs = new java.util.ArrayList<>();
            for (String raw : dk.split(",")) pkgs.add(raw.trim());
            Apps.saveDock(context, pkgs); // keeps valid package names, at most Apps.DOCK_MAX
        }
        if (changed) ed.apply();
    }
}
