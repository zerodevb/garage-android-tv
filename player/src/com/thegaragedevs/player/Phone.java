package com.thegaragedevs.player;

import android.content.res.AssetManager;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;

/**
 * "Add playlist from phone": a small page on the home network, only while the QR code is on screen (ten minutes at most).
 * It takes one playlist sent with the code shown on the TV, which still asks before adding it.
 */
final class Phone {
    private ServerSocket server;
    private String code, item = "";
    private int wrong;

    synchronized String start(String c, AssetManager assets) throws Exception {
        stop();
        String ip = address();
        if (ip.isEmpty()) return "";
        code = c; item = ""; wrong = 0;
        ServerSocket s = server = new ServerSocket(8099, 8, InetAddress.getByName(ip));
        s.setSoTimeout(600000);
        new Thread(() -> {
            try { while (true) try (Socket k = s.accept()) { k.setSoTimeout(5000); serve(k, assets); } catch (java.net.SocketTimeoutException e) { if (!s.isClosed()) { s.close(); } }
                catch (RuntimeException | java.io.IOException e) { if (s.isClosed()) return; }
            } catch (Exception ignored) { }
        }, "phone").start();
        return ip;
    }
    synchronized void stop() { try { if (server != null) server.close(); } catch (Exception ignored) { } server = null; code = null; }
    synchronized String take() { String i = item; item = ""; return i; }

    private static String address() throws Exception {
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
            if (n.isUp() && !n.isLoopback()) for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
        return "";
    }
    private static String line(InputStream in) throws java.io.IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.read()) >= 0 && c != '\n'; ) { if (c != '\r') b.append((char) c); if (b.length() > 8000) throw new java.io.IOException("too long"); }
        return b.toString();
    }
    private void serve(Socket k, AssetManager assets) throws java.io.IOException {
        InputStream in = k.getInputStream();
        String[] r = line(in).split(" ");
        int size = 0;
        String h;
        for (int i = 0; i < 100 && !(h = line(in)).isEmpty(); i++) if (h.toLowerCase().startsWith("content-length:")) size = Integer.parseInt(h.substring(15).trim());
        if (r.length < 2) return;
        if (r[0].equals("GET") && r[1].startsWith("/garage/setup")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream p = assets.open("web/setup.html")) { byte[] buf = new byte[8192]; for (int n; (n = p.read(buf)) > 0; ) b.write(buf, 0, n); }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&]code=(\\d{4})").matcher(r[1]);
            send(k, 200, "text/html", b.toString("UTF-8").replace("__CODE__", m.find() ? m.group(1) : ""));
        } else if (r[0].equals("POST") && r[1].equals("/garage/inbox") && size > 0 && size < 20000) {
            byte[] d = new byte[size];
            for (int at = 0, n; at < size; at += n) if ((n = in.read(d, at, size - at)) < 0) return;
            try { put(new JSONObject(new String(d, "UTF-8"))); send(k, 200, "application/json", "{\"ok\":true}"); }
            catch (Exception e) { send(k, 400, "application/json", "{\"ok\":false,\"error\":" + JSONObject.quote(e instanceof IllegalArgumentException ? e.getMessage() : "That could not be read") + "}"); }
        } else send(k, 404, "text/plain", "Not found");
    }
    private static void send(Socket k, int code, String type, String body) throws java.io.IOException {
        byte[] b = body.getBytes("UTF-8");
        k.getOutputStream().write(("HTTP/1.1 " + code + " OK\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
        k.getOutputStream().write(b);
        k.getOutputStream().flush();
    }
    private static String need(JSONObject p, String key, boolean web, String why) {
        String v = p.optString(key).trim();
        if (v.isEmpty() || v.length() > 4000 || web && !v.matches("(?i)https?://\\S+")) throw new IllegalArgumentException(why);
        return v;
    }
    private synchronized void put(JSONObject p) throws Exception {
        if (code == null || wrong >= 10) throw new IllegalArgumentException("Open Add playlist from phone on the TV again");
        if (!code.equals(p.optString("code"))) { wrong++; throw new IllegalArgumentException("Enter the 4-digit code shown on the TV"); }
        boolean x = p.optString("type").equals("xtream");
        String name = p.optString("name").trim();
        JSONObject o = new JSONObject().put("type", x ? "xtream" : "m3u").put("name", name.isEmpty() ? "Playlist" : name.substring(0, Math.min(60, name.length())));
        if (x) o.put("server", need(p, "server", true, "The server must start with http:// or https://")).put("user", need(p, "user", false, "Enter the username and password")).put("pass", need(p, "pass", false, "Enter the username and password"));
        else o.put("url", need(p, "url", true, "The playlist link must start with http:// or https://"));
        if (!p.optString("epg").trim().isEmpty()) o.put("epg", need(p, "epg", true, "The EPG link must start with http:// or https://"));
        item = o.toString();
    }
}
