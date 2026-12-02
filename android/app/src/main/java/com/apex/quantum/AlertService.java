package com.apex.quantum;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Foreground service: keeps price alerts working while the app is in the background. */
public class AlertService extends Service {
    private volatile boolean running = false;
    private Thread worker;

    @Override public IBinder onBind(Intent intent) { return null; }

    private Notification.Builder builder(String channel) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, channel) : new Notification.Builder(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("apex_service", "Alert watcher", NotificationManager.IMPORTANCE_LOW));
            nm.createNotificationChannel(new NotificationChannel("apex_alerts", "Alerts", NotificationManager.IMPORTANCE_HIGH));
        }
        Notification n = builder("apex_service").setSmallIcon(getApplicationInfo().icon)
                .setContentTitle("APEX Quantum").setContentText("Watching your price alerts").setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(7, n);
        if (worker == null) {
            running = true;
            worker = new Thread(new Runnable() { @Override public void run() { loop(); } });
            worker.start();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() { running = false; if (worker != null) worker.interrupt(); super.onDestroy(); }

    private void loop() {
        while (running) {
            try { poll(); } catch (Exception ignored) {}
            try { Thread.sleep(30000); } catch (InterruptedException e) { break; }
        }
    }

    private String httpGet(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = r.readLine()) != null) sb.append(line);
            return sb.toString();
        } finally { c.disconnect(); }
    }

    private double price(String sym, String mode) throws Exception {
        String[] urls = "FUTURES".equals(mode)
                ? new String[]{"https://fapi.binance.com/fapi/v1/ticker/price?symbol=" + sym, "https://api.binance.com/api/v3/ticker/price?symbol=" + sym}
                : new String[]{"https://api.binance.com/api/v3/ticker/price?symbol=" + sym, "https://data-api.binance.vision/api/v3/ticker/price?symbol=" + sym};
        for (String u : urls) {
            try { return Double.parseDouble(new JSONObject(httpGet(u)).getString("price")); } catch (Exception ignored) {}
        }
        throw new Exception("price unavailable");
    }

    private void poll() throws Exception {
        SharedPreferences sp = getSharedPreferences("apex_native", Context.MODE_PRIVATE);
        JSONArray arr = new JSONArray(sp.getString("alerts", "[]"));
        boolean pending = false, changed = false;
        JSONArray fired = new JSONArray(sp.getString("fired", "[]"));
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject a = arr.getJSONObject(i);
            if (a.optBoolean("triggered")) continue;
            pending = true;
            double p;
            try { p = price(a.getString("symbol"), a.optString("mode", "FUTURES")); } catch (Exception e) { continue; }
            boolean above = "ABOVE".equals(a.optString("cond"));
            double target = a.getDouble("target");
            if ((above && p >= target) || (!above && p <= target)) {
                a.put("triggered", true); fired.put(a.getLong("id")); changed = true;
                Notification hit = builder("apex_alerts").setSmallIcon(getApplicationInfo().icon).setAutoCancel(true)
                        .setContentTitle("APEX Price Alert").setContentText(a.getString("symbol") + " " + (above ? "≥ " : "≤ ") + target + "  (now " + p + ")").build();
                nm.notify((int) (a.getLong("id") % 100000), hit);
            }
        }
        if (changed) sp.edit().putString("alerts", arr.toString()).putString("fired", fired.toString()).apply();
        boolean stillPending = false;
        for (int i = 0; i < arr.length(); i++) if (!arr.getJSONObject(i).optBoolean("triggered")) stillPending = true;
        if (!stillPending) stopSelf();
    }
}
