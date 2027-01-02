package qos.emu;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.zip.*;

public class Main extends Activity {
    static final String URL0 = "https://github.com/devos50/qemu-ios/releases/download/n72ap_v1/";
    static java.lang.Process qemu;
    static volatile DataOutputStream out;
    static Main current;
    static int model = 2;
    static volatile int gen;
    static String last;
    boolean you, dark, running;
    String status = "iPod touch 2G. Первый запуск скачает около 250 МБ.";
    TextView info; Screen screen;
    final ExecutorService sender = Executors.newSingleThreadExecutor();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        you = getPreferences(0).getBoolean("you", true);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        current = this;
        startAi();
        if (last != null) status = last;
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        draw();
    }
    @Override public void onBackPressed() { moveTaskToBack(true); }
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    int sys(int id, int f) { return you && Build.VERSION.SDK_INT >= 31 ? getColor(id) : f; }
    GradientDrawable shape(int color, int r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
    int primary() { return sys(android.R.color.system_accent1_600, you ? 0xFF6750A4 : 0xFF6200EE); }
    Button button(String s, Runnable r) {
        Button x = new Button(this); x.setText(s); x.setAllCaps(!you); x.setTextColor(-1); x.setStateListAnimator(null);
        x.setBackground(shape(primary(), you ? 40 : 4)); x.setOnClickListener(v -> r.run()); return x;
    }
    LinearLayout.LayoutParams lp(int w, int h, float weight) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight); p.setMargins(dp(6), dp(6), dp(6), dp(6)); return p; }

    void draw() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setFitsSystemWindows(true);
        root.setBackgroundColor(dark ? 0xFF121212 : you ? sys(android.R.color.system_neutral1_50, 0xFFFEF7FF) : -1);
        int fg = dark ? -1 : 0xFF1D1B20;
        if (!running) {
            TextView t = new TextView(this); t.setText("QemuiOS"); t.setTextSize(you ? 40 : 20);
            t.setPadding(dp(16), dp(20), dp(16), dp(16)); t.setTextColor(you ? fg : -1); if (!you) t.setBackgroundColor(primary());
            root.addView(t);
            if (you) {
                LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER);
                for (int r : new int[]{100, 16, 100, 4, 32}) { View v = new View(this); v.setBackground(shape(primary(), r)); row.addView(v, lp(dp(44), dp(44), 0)); }
                root.addView(row);
            }
        }
        info = new TextView(this); info.setText(status); info.setTextColor(fg); info.setTextIsSelectable(true); info.setPadding(dp(16), dp(8), dp(16), dp(8));
        root.addView(info);
        if (running) {
            screen = new Screen(); root.addView(screen, lp(-1, 0, 1));
            LinearLayout bar = new LinearLayout(this);
            bar.addView(button("Снимок", this::shot), lp(0, dp(48), 1));
            rec = button(recorder == null ? "Запись" : "Стоп", this::record); bar.addView(rec, lp(0, dp(48), 1));
            Button power = button("Power", () -> {}); bar.addView(power, lp(0, dp(48), 1));
            power.setOnTouchListener((v, e) -> { if (e.getAction() == 0) keyState('p', true); else if (e.getAction() == 1 || e.getAction() == 3) keyState('p', false); return true; });
            bar.addView(button("Включить", this::restart), lp(0, dp(48), 1));
            View home = new View(this) {
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c) {
                    float r = getWidth() / 2f, q = r * .34f;
                    p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, 0, 0, 2 * r, 0xFF050505, isPressed() ? 0xFF888888 : 0xFF505050, Shader.TileMode.CLAMP));
                    c.drawCircle(r, r, r - 1, p);
                    p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * .07f); p.setColor(0xFF9A9A9A);
                    c.drawRoundRect(r - q, r - q, r + q, r + q, r * .14f, r * .14f, p);
                }
                @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
            };
            home.setContentDescription("Home"); home.setOnClickListener(v -> key('h'));
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(72), dp(72)); hp.gravity = Gravity.CENTER_HORIZONTAL; hp.topMargin = dp(6);
            root.addView(home, hp);
            root.addView(button("Legacy Store", this::store), lp(-1, dp(44), 0));
            root.addView(bar);
        } else {
            root.addView(button("Начать", this::choose), lp(-1, dp(56), 0));
            root.addView(button(you ? "Стиль: Material You" : "Стиль: Material 2", () -> {
                you = !you; getPreferences(0).edit().putBoolean("you", you).apply(); draw(); }), lp(-1, dp(56), 0));
        }
        setContentView(root);
    }
    void say(String s) {
        last = s; Keep.update(s);
        runOnUiThread(() -> { Main m = current; m.status = s; if (m.info != null) m.info.setText(s); });
    }

    void fetch(String name, File to) throws Exception {
        if (to.exists()) return;
        String URL0 = name.contains("n45ap") || name.contains("8900") ? Main.URL0.replace("n72ap", "n45ap") : Main.URL0;
        File part = new File(to.getPath() + ".part");
        HttpURLConnection head = (HttpURLConnection) new URL(URL0 + name).openConnection();
        head.setRequestMethod("HEAD");
        long size = head.getContentLengthLong(); head.disconnect();
        int parts = size > 8000000 ? 4 : 1;
        java.util.concurrent.atomic.AtomicLong done = new java.util.concurrent.atomic.AtomicLong();
        ExecutorService pool = Executors.newFixedThreadPool(parts);
        try {
            java.util.List<Future<?>> jobs = new java.util.ArrayList<>();
            for (int i = 0; i < parts; i++) {
                long from = size * i / parts, end = size * (i + 1) / parts - 1;
                jobs.add(pool.submit(() -> {
                    HttpURLConnection c = (HttpURLConnection) new URL(URL0 + name).openConnection();
                    c.setReadTimeout(60000);
                    if (parts > 1) { c.setRequestProperty("Range", "bytes=" + from + "-" + end); if (c.getResponseCode() != 206) throw new IOException("range"); }
                    try (InputStream in = c.getInputStream(); RandomAccessFile f = new RandomAccessFile(part, "rw")) {
                        f.seek(parts > 1 ? from : 0);
                        byte[] buf = new byte[65536];
                        for (int n; (n = in.read(buf)) > 0; ) { f.write(buf, 0, n); long d = done.addAndGet(n); if (d / 2000000 != (d - n) / 2000000) say(name + ": " + d / 1000000 + " МБ"); }
                    }
                    return null;
                }));
            }
            for (Future<?> j : jobs) j.get();
        } finally { pool.shutdownNow(); }
        if (size > 0 && done.get() != size) throw new IOException("скачано не полностью: " + name);
        if (!part.renameTo(to)) throw new IOException("rename " + name);
    }
    void unzip(File zip, File dir) throws IOException {
        File tmp = new File(dir.getPath() + ".part");
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip), 1 << 20))) {
            byte[] buf = new byte[65536]; int count = 0;
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(tmp, e.getName());
                if (!f.getCanonicalPath().startsWith(tmp.getCanonicalPath())) throw new IOException("bad zip");
                if (e.isDirectory()) continue;
                f.getParentFile().mkdirs();
                try (OutputStream o = new FileOutputStream(f)) { for (int n; (n = z.read(buf)) > 0; ) o.write(buf, 0, n); }
                if (++count % 1000 == 0) say("Распаковка: " + count + " файлов");
            }
        }
        if (!tmp.renameTo(dir)) throw new IOException("rename nand");
        zip.delete();
    }
    void pack(File dir, File img) throws IOException {
        long perCs = 4096 * 128, area = 4 * perCs * 4160;
        byte[] bitmap = new byte[(int) (4 * perCs / 8)], rec = new byte[4160];
        File part = new File(img.getPath() + ".part"); part.delete();
        int count = 0;
        try (RandomAccessFile out = new RandomAccessFile(part, "rw")) {
            for (int cs = 0; cs < 4; cs++) {
                File[] pages = new File(dir, "cs" + cs).listFiles();
                if (pages == null) continue;
                for (File p : pages) {
                    if (!p.getName().endsWith(".page")) continue;
                    long n = cs * perCs + Long.parseLong(p.getName().replace(".page", ""));
                    try (DataInputStream in = new DataInputStream(new FileInputStream(p))) { in.readFully(rec); }
                    out.seek(n * 4160); out.write(rec);
                    bitmap[(int) (n >> 3)] |= 1 << (int) (n & 7);
                    if (++count % 2000 == 0) say("Подготовка диска: " + count + " страниц");
                }
            }
            if (count == 0) throw new IOException("нет страниц диска");
            out.seek(area); out.write(bitmap);
            out.setLength(area + bitmap.length + 4 * perCs * 4);
        }
        if (!part.renameTo(img)) throw new IOException("rename nand.img");
    }
    void store() {
        new android.app.AlertDialog.Builder(this).setTitle("Legacy Store")
            .setItems(new String[]{"My AI Legacy и игры (открываются в Safari)"}, (x, i) -> myAi()).show();
    }
    static final String SITE = "https://app-ee5806016e6201f6.up.railway.app";
    static ServerSocket server;
    void myAi() {
        startAi();
        new android.app.AlertDialog.Builder(this).setTitle("Legacy Store").setMessage("Открой в Safari на iPod:\n\nИгры: http://10.0.2.2:8080/games\nMy AI: http://10.0.2.2:8080/chat").setPositiveButton("OK", null).show();
    }
    void startAi() {
        if (server != null) return;
        try { server = new ServerSocket(8080, 16, InetAddress.getByName("127.0.0.1")); }
        catch (IOException e) { toast("Порт 8080 занят"); return; }
        ExecutorService pool = Executors.newFixedThreadPool(6);
        new Thread(() -> { while (true) try { Socket c = server.accept(); pool.execute(() -> serve(c)); } catch (IOException e) { return; } }).start();
    }
    static String line(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.read()) >= 0 && c != '\n'; ) if (c != '\r') b.append((char) c);
        return b.toString();
    }
    static final int[] g = new int[16]; static final char[] t = new char[9]; static final java.util.Random rnd = new java.util.Random();
    static void spawn() { java.util.List<Integer> free = new java.util.ArrayList<>(); for (int i = 0; i < 16; i++) if (g[i] == 0) free.add(i); if (!free.isEmpty()) g[free.get(rnd.nextInt(free.size()))] = rnd.nextInt(10) == 0 ? 4 : 2; }
    static void move(char d) {
        boolean changed = false;
        for (int n = 0; n < 4; n++) {
            int[] at = new int[4], old = new int[4], res = new int[4];
            for (int i = 0; i < 4; i++) { at[i] = d == 'l' ? n * 4 + i : d == 'r' ? n * 4 + 3 - i : d == 'u' ? i * 4 + n : (3 - i) * 4 + n; old[i] = g[at[i]]; }
            int k = 0; boolean merged = false;
            for (int v : old) if (v != 0) { if (k > 0 && res[k - 1] == v && !merged) { res[k - 1] *= 2; merged = true; } else { res[k++] = v; merged = false; } }
            for (int i = 0; i < 4; i++) { g[at[i]] = res[i]; if (res[i] != old[i]) changed = true; }
        }
        if (changed) spawn();
    }
    static boolean win(char c) { for (String l : "012 345 678 036 147 258 048 246".split(" ")) if (t[l.charAt(0) - '0'] == c && t[l.charAt(1) - '0'] == c && t[l.charAt(2) - '0'] == c) return true; return false; }
    static boolean full() { for (char c : t) if (c == 0) return false; return true; }
    static synchronized String games(String path) {
        StringBuilder p = new StringBuilder("<html><head><meta charset=utf-8><meta name=viewport content='width=device-width,user-scalable=no'><title>Игры</title><style>body{font:18px Helvetica;text-align:center;background:#c5ccd4}td{width:64px;height:64px;background:#fff;border-radius:8px;text-align:center;font:bold 22px Helvetica}a{display:inline-block;padding:10px 16px;margin:4px;background:#2d6fd0;color:#fff;border-radius:8px;text-decoration:none}</style></head><body>");
        String q = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
        if (path.startsWith("/games/2048")) {
            boolean empty = true; for (int v : g) if (v != 0) empty = false;
            if (q.equals("new") || empty) { java.util.Arrays.fill(g, 0); spawn(); spawn(); } else if (q.length() == 1 && "lrud".contains(q)) move(q.charAt(0));
            p.append("<h3>2048</h3><table align=center cellspacing=5>");
            for (int i = 0; i < 16; i++) { if (i % 4 == 0) p.append("<tr>"); p.append("<td>").append(g[i] == 0 ? "" : "" + g[i]); }
            p.append("</table><a href='?u'>&uarr;</a><br><a href='?l'>&larr;</a><a href='?d'>&darr;</a><a href='?r'>&rarr;</a><br><a href='?new'>Заново</a>");
        } else if (path.startsWith("/games/xo")) {
            if (q.equals("new")) java.util.Arrays.fill(t, (char) 0);
            else if (q.matches("[0-8]") && t[q.charAt(0) - '0'] == 0 && !win('X') && !win('O')) {
                t[q.charAt(0) - '0'] = 'X';
                if (!win('X') && !full()) { int i; do i = rnd.nextInt(9); while (t[i] != 0); t[i] = 'O'; }
            }
            p.append("<h3>Крестики-нолики</h3><table align=center cellspacing=5>");
            for (int i = 0; i < 9; i++) { if (i % 3 == 0) p.append("<tr>"); p.append("<td>").append(t[i] != 0 ? "" + t[i] : "<a href='?" + i + "'>&nbsp;</a>"); }
            p.append("</table><p>").append(win('X') ? "Ты победил!" : win('O') ? "Победил iPod" : full() ? "Ничья" : "Твой ход").append("<p><a href='?new'>Заново</a>");
        } else p.append("<h3>Legacy Store · Игры</h3><a href='/games/2048'>2048</a><br><a href='/games/xo'>Крестики-нолики</a><br><a href='/chat'>My AI Legacy</a>");
        return p.append("</body></html>").toString();
    }
    static void serve(Socket socket) {
        try (Socket c = socket) {
            c.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(c.getInputStream());
            String[] first = line(in).split(" ");
            if (first.length < 2 || !first[1].startsWith("/")) return;
            if (first[1].startsWith("/games")) {
                while (!line(in).isEmpty()) { }
                byte[] page = games(first[1]).getBytes("UTF-8");
                c.getOutputStream().write(("HTTP/1.0 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nContent-Length: " + page.length + "\r\n\r\n").getBytes());
                c.getOutputStream().write(page);
                return;
            }
            HttpURLConnection h = (HttpURLConnection) new URL(SITE + first[1]).openConnection();
            h.setRequestMethod(first[0]); h.setInstanceFollowRedirects(false); h.setReadTimeout(120000);
            int length = 0;
            for (String l; !(l = line(in)).isEmpty(); ) {
                int k = l.indexOf(':'); if (k < 0) continue;
                String name = l.substring(0, k), value = l.substring(k + 1).trim();
                if (name.equalsIgnoreCase("Content-Length")) length = Integer.parseInt(value);
                if (name.matches("(?i)content-type|accept|cookie|user-agent|accept-language")) h.setRequestProperty(name, value);
            }
            if (length > 0 && length < 1000000) { byte[] body = new byte[length]; new DataInputStream(in).readFully(body); h.setDoOutput(true); h.getOutputStream().write(body); }
            int code = h.getResponseCode();
            InputStream r = code >= 400 ? h.getErrorStream() : h.getInputStream();
            StringBuilder head = new StringBuilder("HTTP/1.0 " + code + " OK\r\nConnection: close\r\n");
            for (java.util.Map.Entry<String, java.util.List<String>> e : h.getHeaderFields().entrySet())
                if (e.getKey() != null && e.getKey().matches("(?i)content-type|set-cookie|location"))
                    for (String v : e.getValue()) head.append(e.getKey()).append(": ").append(v.replace(SITE, "").replace("; Secure", "")).append("\r\n");
            OutputStream o = c.getOutputStream();
            o.write(head.append("\r\n").toString().getBytes("UTF-8"));
            if (r != null) { byte[] buf = new byte[8192]; for (int n; (n = r.read(buf)) > 0; ) { o.write(buf, 0, n); o.flush(); } }
        } catch (Exception ignored) { }
    }
    void choose() {
        boolean two = new File(getFilesDir(), "nand").exists(), one = new File(getFilesDir(), "nand1g").exists();
        new android.app.AlertDialog.Builder(this).setTitle("Выбери устройство").setItems(new String[]{
            "iPod touch 2G · iOS 2.1.1" + (two ? "  ✓" : "  (250 МБ)"),
            "iPod touch 1G · iPhoneOS 1.0" + (one ? "  ✓" : "  (170 МБ)")}, (x, i) -> {
                int m = i == 0 ? 2 : 1;
                boolean other = m != model; model = m;
                if (other && qemu != null && qemu.isAlive()) { running = true; draw(); restart(); } else start();
            }).show();
    }
    android.media.MediaRecorder recorder; ParcelFileDescriptor video; android.net.Uri videoUri; Button rec;
    final Handler frames = new Handler(Looper.getMainLooper());
    void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }
    android.net.Uri media(boolean isVideo) {
        android.content.ContentValues v = new android.content.ContentValues();
        v.put("_display_name", "QemuiOS_" + System.currentTimeMillis() + (isVideo ? ".mp4" : ".png"));
        v.put("mime_type", isVideo ? "video/mp4" : "image/png");
        v.put("relative_path", (isVideo ? "Movies" : "Pictures") + "/QemuiOS");
        return getContentResolver().insert(isVideo ? android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI : android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
    }
    void shot() {
        if (screen == null || screen.bmp == null) { toast("Экран ещё не готов"); return; }
        android.net.Uri u = media(false);
        try (OutputStream o = getContentResolver().openOutputStream(u)) { screen.bmp.compress(Bitmap.CompressFormat.PNG, 100, o); toast("Снимок в галерее"); }
        catch (Exception e) { toast("Не сохранилось: " + e.getMessage()); }
    }
    void record() {
        if (recorder != null) { stopRecord(); return; }
        if (screen == null || screen.bmp == null) { toast("Экран ещё не готов"); return; }
        try {
            videoUri = media(true); video = getContentResolver().openFileDescriptor(videoUri, "w");
            android.media.MediaRecorder m = new android.media.MediaRecorder();
            m.setVideoSource(2); m.setOutputFormat(2); m.setVideoEncoder(2);
            m.setVideoSize(screen.bmp.getWidth() * 2, screen.bmp.getHeight() * 2); m.setVideoFrameRate(20); m.setVideoEncodingBitRate(4000000);
            m.setOutputFile(video.getFileDescriptor()); m.prepare(); m.start(); recorder = m; rec.setText("Стоп");
            frames.post(new Runnable() { public void run() {
                if (recorder != m) return;
                try {
                    Canvas c = m.getSurface().lockHardwareCanvas();
                    c.drawBitmap(screen.bmp, null, new Rect(0, 0, c.getWidth(), c.getHeight()), null);
                    m.getSurface().unlockCanvasAndPost(c); frames.postDelayed(this, 50);
                } catch (Exception e) { toast("Запись прервана: " + e); stopRecord(); }
            } });
        } catch (Exception e) { toast("Запись не началась: " + e.getMessage()); stopRecord(); }
    }
    void stopRecord() {
        android.media.MediaRecorder m = recorder; recorder = null;
        boolean ok = false;
        if (m != null) { try { m.stop(); ok = true; } catch (RuntimeException ignored) { } m.release(); }
        try { if (video != null) video.close(); } catch (IOException ignored) { }
        video = null;
        if (videoUri != null) { if (ok) toast("Видео в галерее"); else getContentResolver().delete(videoUri, null, null); videoUri = null; }
        if (rec != null) rec.setText("Запись");
    }
    @Override protected void onStop() { super.onStop(); if (recorder != null) stopRecord(); }
    void restart() {
        if (recorder != null) stopRecord();
        gen++; out = null;
        java.lang.Process old = qemu;
        say("Перезапуск…");
        new Thread(() -> {
            if (old != null) { old.destroy(); try { if (!old.waitFor(10, TimeUnit.SECONDS)) old.destroyForcibly().waitFor(); } catch (InterruptedException ignored) { } }
            runOnUiThread(() -> current.start());
        }).start();
    }
    void start() {
        final int mine = ++gen;
        running = true; draw();
        startForegroundService(new android.content.Intent(this, Keep.class));
        new Thread(() -> {
            try {
                boolean one = model == 1;
                File d = getFilesDir(), rom = new File(d, one ? "bootrom_s5l8900" : "bootrom_240_4"), nor = new File(d, one ? "nor_n45ap.bin" : "nor_n72ap.bin"), nand = new File(d, one ? "nand1g" : "nand"), iboot = new File(d, "iboot_204_n45ap.bin");
                synchronized (Main.class) { if (qemu == null || !qemu.isAlive()) {
                    fetch(rom.getName(), rom); fetch(nor.getName(), nor); if (one) fetch(iboot.getName(), iboot);
                    if (!nand.exists()) { File zip = new File(d, one ? "nand_n45ap.zip" : "nand_n72ap.zip"); fetch(zip.getName(), zip); unzip(zip, nand); }
                    File inner = new File(nand, "nand");
                    File img = new File(d, "nand.img");
                    img.delete();
                    File map = new File(d, "data/keymaps/en-us"); map.getParentFile().mkdirs();
                    try (InputStream in = getAssets().open("en-us"); OutputStream o = new FileOutputStream(map)) { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n); }
                    ProcessBuilder pb = new ProcessBuilder(getApplicationInfo().nativeLibraryDir + "/libqemu.so",
                        "-L", new File(d, "data").getPath(),
                        "-M", "iPod-Touch,bootrom=" + rom + ",nand=" + (inner.isDirectory() ? inner : nand) + ",nor=" + nor,
                        "-cpu", "max", "-nic", "user", "-serial", "null", "-monitor", "none", "-display", "none", "-vnc", "127.0.0.1:0");
                    pb.environment().put("TMPDIR", getCacheDir().getPath());
                    pb.redirectErrorStream(true).redirectOutput(new File(d, "qemu.log"));
                    if (one) pb.command(getApplicationInfo().nativeLibraryDir + "/libqemu1g.so", "-L", new File(d, "data").getPath(),
                        "-M", "iPod-Touch,bootrom=" + rom + ",iboot=" + iboot + ",nand=" + (inner.isDirectory() ? inner : nand),
                        "-pflash", nor.getPath(), "-cpu", "max", "-m", "1G", "-serial", "null", "-monitor", "none", "-display", "none", "-vnc", "127.0.0.1:0");
                    qemu = pb.start();
                } }
                say("Загрузка iOS. Это может занять несколько минут.");
                vnc();
            } catch (Exception e) {
                if (mine != gen) return;
                String log = "", code = "ещё работает";
                try { if (qemu != null && qemu.waitFor(5, TimeUnit.SECONDS)) code = "" + qemu.exitValue(); } catch (InterruptedException ignored) { }
                try (RandomAccessFile f = new RandomAccessFile(new File(getFilesDir(), "qemu.log"), "r")) {
                    f.seek(Math.max(0, f.length() - 400000)); byte[] tail = new byte[(int) (f.length() - f.getFilePointer())]; f.readFully(tail);
                    StringBuilder keep = new StringBuilder();
                    for (String line : new String(tail).split("\n")) if (!line.startsWith("sdio") && !line.contains("CMD5")) keep.append(line).append('\n');
                    log = keep.substring(Math.max(0, keep.length() - 900));
                } catch (IOException ignored) { }
                if (mine != gen) return;
                if (code.equals("0")) say("iPod выключен. Нажми «Включить».");
                else say("Код выхода: " + code + " (" + e.getClass().getSimpleName() + ")\n" + log);
                stopService(new android.content.Intent(this, Keep.class));
            }
        }).start();
    }
    void vnc() throws Exception {
        Socket s = null;
        for (int i = 0; s == null; i++) {
            try { s = new Socket("127.0.0.1", 5900); }
            catch (IOException e) { if (i > 40 || !qemu.isAlive()) throw new IOException("эмулятор не запустился"); Thread.sleep(500); }
        }
        DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
        DataOutputStream o = new DataOutputStream(s.getOutputStream());
        in.readFully(new byte[12]); o.writeBytes("RFB 003.008\n");
        in.readFully(new byte[in.readUnsignedByte()]); o.write(1); in.readInt(); o.write(1);
        int w = in.readUnsignedShort(), h = in.readUnsignedShort();
        in.readFully(new byte[16]); in.readFully(new byte[in.readInt()]);
        o.write(new byte[]{0,0,0,0, 32,24,0,1, 0,(byte)255,0,(byte)255,0,(byte)255, 16,8,0, 0,0,0});
        o.write(new byte[]{2,0,0,2, 0,0,0,0, -1,-1,-1,33});
        screen.resize(w, h); out = o; request(false);
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 2) continue;
            if (type == 3) { in.readFully(new byte[3]); in.readFully(new byte[in.readInt()]); continue; }
            in.readByte();
            for (int n = in.readUnsignedShort(); n > 0; n--) {
                int x = in.readUnsignedShort(), y = in.readUnsignedShort(), rw = in.readUnsignedShort(), rh = in.readUnsignedShort();
                if (in.readInt() == -223) { screen.resize(rw, rh); continue; }
                byte[] raw = new byte[rw * rh * 4]; in.readFully(raw);
                int[] px = new int[rw * rh];
                for (int i = 0; i < px.length; i++) px[i] = 0xFF000000 | (raw[i*4+2] & 255) << 16 | (raw[i*4+1] & 255) << 8 | (raw[i*4] & 255);
                if (rw > 0 && rh > 0) screen.put(px, x, y, rw, rh);
            }
            Thread.sleep(30); request(true);
        }
    }
    interface Msg { void write(DataOutputStream o) throws IOException; }
    void send(Msg m) { sender.execute(() -> { DataOutputStream o = out; if (o != null) try { m.write(o); o.flush(); } catch (IOException ignored) { } }); }
    void request(boolean inc) { send(o -> { o.write(3); o.write(inc ? 1 : 0); o.writeInt(0); o.writeShort(screen.bmp.getWidth()); o.writeShort(screen.bmp.getHeight()); }); }
    void keyState(int k, boolean down) { send(o -> { o.write(4); o.write(down ? 1 : 0); o.writeShort(0); o.writeInt(k); }); }
    void key(int k) { keyState(k, true); new Handler(Looper.getMainLooper()).postDelayed(() -> keyState(k, false), 300); }

    class Screen extends View {
        volatile Bitmap bmp; final RectF dst = new RectF();
        Screen() { super(Main.this); }
        void resize(int w, int h) { bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); postInvalidate(); }
        void put(int[] px, int x, int y, int w, int h) { if (x + w <= bmp.getWidth() && y + h <= bmp.getHeight()) bmp.setPixels(px, 0, w, x, y, w, h); postInvalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (bmp == null) return;
            float k = Math.min(getWidth() / (float) bmp.getWidth(), getHeight() / (float) bmp.getHeight());
            float w = bmp.getWidth() * k, h = bmp.getHeight() * k;
            dst.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
            c.drawBitmap(bmp, null, dst, null);
        }
        long pressed; Runnable release;
        void flush() { if (release != null) { removeCallbacks(release); release.run(); } }
        void pointer(int b, int x, int y) { send(o -> { o.write(5); o.write(b); o.writeShort(x); o.writeShort(y); }); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (bmp == null || dst.width() == 0) return true;
            int x = (int) Math.max(0, Math.min(bmp.getWidth() - 1, (e.getX() - dst.left) * bmp.getWidth() / dst.width()));
            int y = (int) Math.max(0, Math.min(bmp.getHeight() - 1, (e.getY() - dst.top) * bmp.getHeight() / dst.height()));
            int down = e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL ? 0 : 1;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { flush(); pressed = SystemClock.uptimeMillis(); }
            if (down == 1) { pointer(1, x, y); return true; }
            release = () -> { release = null; pointer(0, x, y); };
            postDelayed(release, Math.max(0, 350 - (SystemClock.uptimeMillis() - pressed)));
            return true;
        }
    }
}
