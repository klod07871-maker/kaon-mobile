package com.blackkaon.launcher;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class MainActivity extends Activity {
    private WebView web;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0B0C10);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            // Все ссылки открываются снаружи: мост BK доступен только нашей странице.
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url.startsWith("https://")) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "BK");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    class Bridge {
        /** Онлайн SA-MP / open.mp сервера (UDP, опкод 'i'). -1: не отвечает. */
        @JavascriptInterface public void ping(final int index, final String host, final int port) {
            new Thread(new Runnable() { public void run() {
                int online = -1, max = 0;
                try (DatagramSocket socket = new DatagramSocket()) {
                    InetAddress address = null;
                    for (InetAddress a : InetAddress.getAllByName(host)) if (a instanceof Inet4Address) { address = a; break; }
                    ByteBuffer q = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN);
                    q.put("SAMP".getBytes("US-ASCII")).put(address.getAddress()).putShort((short) port).put((byte) 'i');
                    socket.setSoTimeout(3000);
                    socket.connect(address, port);
                    socket.send(new DatagramPacket(q.array(), 11));
                    DatagramPacket in = new DatagramPacket(new byte[2048], 2048);
                    socket.receive(in);
                    if (in.getLength() >= 16) {
                        ByteBuffer d = ByteBuffer.wrap(in.getData()).order(ByteOrder.LITTLE_ENDIAN);
                        online = d.getShort(12) & 0xFFFF;
                        max = d.getShort(14) & 0xFFFF;
                    }
                } catch (Exception ignored) { }
                final String js = "window.bkOnline&&bkOnline(" + index + "," + online + "," + max + ")";
                runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(js, null); } });
            } }).start();
        }
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("window.bkBack?bkBack():false", new ValueCallback<String>() {
            public void onReceiveValue(String handled) { if (!"true".equals(handled)) finish(); }
        });
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
