package qos.emu;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.File;

public class Main extends Activity {
    static { System.loadLibrary("bridge"); }
    static native String probe(String path);
    boolean you, dark;
    String status = "Движок ещё не проверен";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        you = getPreferences(0).getBoolean("you", true);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        draw();
    }
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    int sys(int id, int fallback) { return you && Build.VERSION.SDK_INT >= 31 ? getColor(id) : fallback; }
    GradientDrawable shape(int color, int radius) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); return g; }
    TextView text(String s, int size, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t; }
    Button button(String s, int bg, int fg, Runnable r) {
        Button x = new Button(this); x.setText(s); x.setAllCaps(!you); x.setTextColor(fg); x.setStateListAnimator(null);
        x.setBackground(shape(bg, you ? 40 : 4)); x.setOnClickListener(v -> r.run()); return x;
    }
    void add(LinearLayout to, View v, int w, int h) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(8), dp(8), dp(8), dp(8)); to.addView(v, p); }

    void draw() {
        int primary = sys(android.R.color.system_accent1_600, you ? 0xFF6750A4 : 0xFF6200EE);
        int second = sys(android.R.color.system_accent2_200, you ? 0xFFCCC2DC : 0xFF03DAC6);
        int third = sys(android.R.color.system_accent3_200, you ? 0xFFEFB8C8 : 0xFF03DAC6);
        int back = dark ? 0xFF121212 : you ? sys(android.R.color.system_neutral1_50, 0xFFFEF7FF) : 0xFFFFFFFF;
        int card = dark ? 0xFF252329 : you ? sys(android.R.color.system_accent1_50, 0xFFF3EDF7) : 0xFFF5F5F5;
        int fg = dark ? 0xFFFFFFFF : 0xFF1D1B20;
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(back);
        root.setFitsSystemWindows(true);
        TextView title = text("QemuiOS", you ? 40 : 20, you ? fg : 0xFFFFFFFF);
        title.setPadding(dp(16), dp(you ? 32 : 16), dp(16), dp(16));
        if (!you) title.setBackgroundColor(primary); else title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        if (you) {
            LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER);
            int[] colors = {primary, second, third, primary, second};
            int[] radius = {100, 24, 100, 8, 40};
            for (int i = 0; i < 5; i++) {
                View v = new View(this); v.setBackground(shape(colors[i], radius[i]));
                if (i == 3) { v.setRotation(45); }
                add(row, v, dp(i == 2 ? 84 : 44), dp(44));
            }
            root.addView(row);
        }
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(16)); box.setBackground(shape(card, you ? 36 : 4)); box.setElevation(you ? 0 : dp(2));
        box.addView(text("Движок qemu-ios", 20, fg));
        box.addView(text(status, 14, fg));
        add(root, box, -1, -2);
        add(root, button("Проверить движок", primary, 0xFFFFFFFF, this::check), -1, dp(56));
        add(root, button(you ? "Стиль: Material You" : "Стиль: Material 2", second, 0xFF1D1B20, () -> {
            you = !you; getPreferences(0).edit().putBoolean("you", you).apply(); draw(); }), -1, dp(56));
        ScrollView s = new ScrollView(this); s.setFillViewport(true); s.setBackgroundColor(back); s.addView(root); setContentView(s);
    }
    void check() {
        String errors = ""; status = null;
        File[] libs = new File(getApplicationInfo().nativeLibraryDir).listFiles();
        if (libs != null) for (File f : libs) {
            if (f.getName().equals("libbridge.so")) continue;
            String r = probe(f.getAbsolutePath());
            if (r.equals("ENGINE")) status = "Движок загружен: " + f.getName();
            else if (r.startsWith("ERR")) errors += r + "\n";
        }
        if (status == null) status = "Движок не найден\n" + errors;
        draw();
    }
}
