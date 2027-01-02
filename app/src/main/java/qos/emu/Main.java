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
            bar.addView(button("Home", () -> key('h')), lp(0, dp(52), 1));
            bar.addView(button("Power", () -> {}), lp(0, dp(52), 1));
            View power = bar.getChildAt(1);
            power.setOnTouchListener((v, e) -> { if (e.getAction() == 0) keyState('p', true); else if (e.getAction() == 1 || e.getAction() == 3) keyState('p', false); return true; });
            bar.addView(button("Включить", this::restart), lp(0, dp(52), 1));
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
    void choose() {
        boolean ready = new File(getFilesDir(), "nand").exists();
        new android.app.AlertDialog.Builder(this).setTitle("Выбери устройство")
            .setItems(new String[]{"iPod touch 2G · iOS 2.1.1" + (ready ? "  ✓ установлен" : "  (скачать 250 МБ)")}, (x, i) -> start()).show();
    }
    void restart() {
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
                File d = getFilesDir(), rom = new File(d, "bootrom_240_4"), nor = new File(d, "nor_n72ap.bin"), nand = new File(d, "nand");
                synchronized (Main.class) { if (qemu == null || !qemu.isAlive()) {
                    fetch(rom.getName(), rom); fetch(nor.getName(), nor);
                    if (!nand.exists()) { File zip = new File(d, "nand_n72ap.zip"); fetch(zip.getName(), zip); unzip(zip, nand); }
                    File inner = new File(nand, "nand");
                    File img = new File(d, "nand.img");
                    if (!img.exists()) pack(inner.isDirectory() ? inner : nand, img);
                    File map = new File(d, "data/keymaps/en-us"); map.getParentFile().mkdirs();
                    try (InputStream in = getAssets().open("en-us"); OutputStream o = new FileOutputStream(map)) { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n); }
                    ProcessBuilder pb = new ProcessBuilder(getApplicationInfo().nativeLibraryDir + "/libqemu.so",
                        "-L", new File(d, "data").getPath(),
                        "-M", "iPod-Touch,bootrom=" + rom + ",nand=" + img + ",nor=" + nor,
                        "-cpu", "max", "-nic", "user", "-serial", "null", "-monitor", "none", "-display", "none", "-vnc", "127.0.0.1:0");
                    pb.environment().put("TMPDIR", getCacheDir().getPath());
                    pb.redirectErrorStream(true).redirectOutput(new File(d, "qemu.log"));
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
