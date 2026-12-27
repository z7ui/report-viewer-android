package com.z7ui.reportviewer;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 本机回环静态服务：供 WebView 加载 krpano 与本地原始数据，不对外监听。 */
final class LocalHttpServer implements Runnable {
    private static final String TAG = "ReportViewer";
    private final File root;
    private ServerSocket server;
    volatile boolean running = true;

    LocalHttpServer(File root) {
        this.root = root;
    }

    int start() throws IOException {
        server = new ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"));
        new Thread(this, "local-http").start();
        return server.getLocalPort();
    }

    void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
        }
    }

    @Override
    public void run() {
        while (running) {
            try {
                Socket s = server.accept();
                new Thread(() -> handle(s), "http-req").start();
            } catch (IOException e) {
                if (running) Log.w(TAG, "accept", e);
                break;
            }
        }
    }

    private void handle(Socket s) {
        try (Socket sock = s) {
            OutputStream out = sock.getOutputStream();
            String line = readLine(sock.getInputStream());
            if (line == null || !line.startsWith("GET ")) {
                send(out, "405", "text/plain", "Method Not Allowed".getBytes(StandardCharsets.UTF_8));
                return;
            }
            String path = line.split(" ")[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);
            path = URLDecoder.decode(path, "UTF-8");
            if ("/manifest.json".equals(path)) {
                send(out, "200", "application/json;charset=utf-8", manifest().getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (path.startsWith("/xml/") && path.endsWith(".xml")) {
                byte[] xml = albumXml(path);
                if (xml != null) {
                    send(out, "200", "text/xml;charset=utf-8", xml);
                    return;
                }
            }
            File f = new File(root, path.startsWith("/") ? path.substring(1) : path);
            if (!f.exists() || !f.isFile() || !f.getCanonicalPath().startsWith(root.getCanonicalPath())) {
                send(out, "404", "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
                return;
            }
            byte[] data = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int off = 0;
                while (off < data.length) {
                    int n = in.read(data, off, data.length - off);
                    if (n < 0) break;
                    off += n;
                }
            }
            send(out, "200", mime(f.getName()), data);
        } catch (Exception e) {
            Log.w(TAG, "handle", e);
        }
    }

    private static String readLine(java.io.InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') baos.write(b);
            if (baos.size() > 8192) break;
        }
        return baos.size() == 0 ? null : baos.toString("ISO-8859-1");
    }

    private static void send(OutputStream out, String code, String type, byte[] body) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(code).append(" OK\r\n");
        sb.append("Content-Type: ").append(type).append("\r\n");
        sb.append("Content-Length: ").append(body.length).append("\r\n");
        sb.append("Cache-Control: no-store\r\n");
        sb.append("Connection: close\r\n\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    private static String mime(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html;charset=utf-8";
        if (n.endsWith(".js")) return "application/javascript;charset=utf-8";
        if (n.endsWith(".css")) return "text/css;charset=utf-8";
        if (n.endsWith(".xml")) return "text/xml;charset=utf-8";
        if (n.endsWith(".json")) return "application/json;charset=utf-8";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    /** 运行时从 album_info.json 生成 krpano XML，避免在磁盘散落配置文件 */
    private byte[] albumXml(String reqPath) {
        try {
            String idx = reqPath.substring("/xml/".length(), reqPath.length() - 4);
            File info = new File(root, "report/album_info.json");
            if (!info.exists()) return null;
            String txt = new String(readAll(info), StandardCharsets.UTF_8);
            JSONObject album = new JSONObject(txt).getJSONObject("webAlbumInfo");
            JSONArray list = album.getJSONArray("webAlbumPictureInfoList");
            for (int i = 0; i < list.length(); i++) {
                JSONObject p = list.getJSONObject(i);
                String no = String.format(Locale.ROOT, "%02d", p.getInt("sortIndex"));
                if (!no.equals(idx)) continue;
                String dir = String.format(Locale.ROOT, "../report/panorama/%s_%s_%s",
                        no, p.getString("picTitle"), p.getLong("id"));
                String xml = "<krpano><view hlookat=\"0\" vlookat=\"0\" fov=\"90\" fovmin=\"40\" fovmax=\"110\"/>"
                        + "<image><cube url=\"" + dir + "/pano_%s.jpg\"/></image></krpano>";
                return xml.getBytes(StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            Log.w(TAG, "albumXml " + reqPath, e);
        }
        return null;
    }

    /** 列出 photos/ 与 extra/ 下的图片，供 viewer.html 在 App 模式下自动填充 */
    private String manifest() {
        JSONArray photos = listDir("report/photos");
        JSONArray extra = listDir("report/extra");
        JSONObject o = new JSONObject();
        try {
            o.put("photos", photos);
            o.put("extra", extra);
        } catch (Exception ignored) {
        }
        return o.toString();
    }

    private JSONArray listDir(String rel) {
        JSONArray arr = new JSONArray();
        File d = new File(root, rel);
        File[] fs = d.listFiles();
        if (fs == null) return arr;
        List<String> names = new ArrayList<>();
        for (File f : fs) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) {
                names.add(f.getName());
            }
        }
        java.util.Collections.sort(names);
        for (String n : names) arr.put(rel + "/" + n);
        return arr;
    }

    static byte[] readAll(File f) throws IOException {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int off = 0;
            while (off < b.length) {
                int n = in.read(b, off, b.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        return b;
    }
}
