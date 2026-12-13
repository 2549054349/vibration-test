package com.handmade.vib;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 震动测试器：几档强度，点一下就震一下。
 * 第一次进入时检测一次马达（有/无、支不支持振幅），结果存起来，之后进入不再检测。
 */
public class MainActivity extends Activity {

    private static final String PREFS = "vib";
    private static final String[] NAMES = {"极轻", "轻", "标准", "明显", "强", "极限"};
    // 振幅下限抬到 120 以上：不少机型把 100 以下的振幅直接映射成 0，等于不震
    private static final int[] AMPS = {125, 150, 175, 205, 230, 255};
    private static final int[] MS = {90, 110, 135, 165, 200, 260};

    private float density;
    private Vibrator vibrator;
    private boolean hasMotor;
    private boolean hasAmplitude;

    private final java.util.List<View> cards = new java.util.ArrayList<>();
    private TextView statusChip;
    private TextView footer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        // 先把窗口底色压成深色，避免启动瞬间闪一下白屏
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF0B1220));
        setContentView(buildPage());
        detectMotorOnce();
    }

    // ---------------- 马达检测（只检测一次） ----------------

    private void detectMotorOnce() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        vibrator = obtainVibrator();

        if (!sp.getBoolean("checked", false)) {
            // 第一次进入：完整检测一遍，结果落盘
            hasMotor = vibrator != null && vibrator.hasVibrator();
            hasAmplitude = hasMotor && amplitudeSupported();
            sp.edit().putBoolean("checked", true)
                    .putBoolean("motor", hasMotor)
                    .putBoolean("amp", hasAmplitude)
                    .apply();
            if (!hasMotor) {
                setCardsEnabled(false);
                showNotice("没有找到震动马达",
                        "这台设备没有可用的震动马达，下面的档位点了不会有反应。");
            }
        } else {
            // 以后进入直接用上次的结论，不再检测
            hasMotor = sp.getBoolean("motor", true);
            hasAmplitude = sp.getBoolean("amp", false);
            if (!hasMotor) setCardsEnabled(false);
        }
        updateStatusChip();
    }

    private Vibrator obtainVibrator() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                return vm == null ? null : vm.getDefaultVibrator();
            }
            return (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable t) {
            return null;
        }
    }

    private boolean amplitudeSupported() {
        if (Build.VERSION.SDK_INT < 26) return false;   // 8.0 以下没有振幅 API
        try {
            return vibrator.hasAmplitudeControl();
        } catch (Throwable t) {
            return false;
        }
    }

    private void updateStatusChip() {
        if (statusChip == null) return;
        if (!hasMotor) {
            statusChip.setText("● 没有可用马达");
            statusChip.setTextColor(0xFFF87171);
        } else if (hasAmplitude) {
            statusChip.setText("● 马达已就绪 · 支持振幅调节");
            statusChip.setTextColor(0xFF22D3EE);
        } else {
            statusChip.setText("● 马达已就绪 · 固定强度");
            statusChip.setTextColor(0xFFFBBF24);
        }
    }

    // ---------------- 震动 ----------------

    private void buzz(int amp, int ms) {
        if (vibrator == null || !hasMotor) return;
        try {
            if (Build.VERSION.SDK_INT >= 26 && hasAmplitude) {
                // 先给 12 毫秒的高一点的「起步」，再落到目标振幅：
                // 低振幅单独发时马达常常转不起来，等于没反应
                int kick = Math.min(255, amp + 50);
                long[] timings = {0, 12, Math.max(1, ms - 12)};
                int[] amps = {0, kick, Math.max(1, amp)};
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1));
            } else if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        } catch (Throwable ignored) {
        }
    }

    private void fire(int i, View card) {
        if (!hasMotor) {
            showNotice("没有震动马达", "这台设备没有可用的震动马达，无法测试震动。");
            return;
        }
        buzz(AMPS[i], MS[i]);
        card.animate().scaleX(0.985f).scaleY(0.985f).setDuration(60)
                .withEndAction(() -> card.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
        if (footer != null) {
            footer.setText("刚刚：第 " + (i + 1) + " 档 · " + NAMES[i]
                    + "（振幅 " + AMPS[i] + "，" + MS[i] + " 毫秒）");
            footer.setTextColor(0xFF9FB0C8);
        }
    }

    // ---------------- 界面 ----------------

    private View buildPage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0B1220, 0xFF141E30});
        root.setBackground(bg);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(44), dp(22), dp(32));

        TextView title = new TextView(this);
        title.setText("震动");
        title.setTextColor(0xFFE2E8F0);
        title.setTextSize(28);
        title.setTypeface(null, Typeface.BOLD);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText("点一下，感受这一档");
        sub.setTextColor(0xFF6F86A6);
        sub.setTextSize(13);
        sub.setPadding(0, dp(6), 0, dp(16));
        box.addView(sub);

        statusChip = new TextView(this);
        statusChip.setTypeface(null, Typeface.BOLD);
        statusChip.setTextSize(11);
        GradientDrawable chip = new GradientDrawable();
        chip.setColor(0xFF12202F);
        chip.setCornerRadius(dp(14));
        chip.setStroke(dp(1), 0xFF1E3448);
        statusChip.setBackground(chip);
        statusChip.setPadding(dp(12), dp(7), dp(12), dp(7));
        statusChip.setTextColor(0xFF22D3EE);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        box.addView(statusChip, chipLp);

        TextView sectionTitle = new TextView(this);
        sectionTitle.setText("强度档位");
        sectionTitle.setTextColor(0xFF8FA3BF);
        sectionTitle.setTextSize(12);
        sectionTitle.setPadding(dp(2), dp(24), 0, dp(12));
        box.addView(sectionTitle);

        for (int i = 0; i < NAMES.length; i++) {
            box.addView(buildCard(i));
        }

        footer = new TextView(this);
        footer.setText("第一次进入时检查过马达，之后进入不再重复检查");
        footer.setTextColor(0xFF5E7290);
        footer.setTextSize(11);
        footer.setLineSpacing(dp(3), 1f);
        footer.setPadding(dp(2), dp(6), 0, 0);
        box.addView(footer);

        // 检测结果是一次性缓存下来的：万一第一次误判成「没有马达」，得留条路重新检测
        TextView redetect = new TextView(this);
        redetect.setText("重新检测马达");
        redetect.setTextColor(0xFF22D3EE);
        redetect.setTextSize(12);
        redetect.setPadding(dp(2), dp(12), dp(2), dp(2));
        redetect.setOnClickListener(v -> {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .remove("checked").remove("motor").remove("amp").apply();
            detectMotorOnce();
            setCardsEnabled(hasMotor);
            footer.setText(hasMotor
                    ? "已重新检测：马达可用"
                    : "已重新检测：这台设备确实没有可用马达");
        });
        box.addView(redetect);

        TextView tip = new TextView(this);
        tip.setText("没感觉时，先看系统设置里的触感反馈有没有关；省电模式也可能限制马达。");
        tip.setTextColor(0xFF4A5C78);
        tip.setTextSize(11);
        tip.setLineSpacing(dp(3), 1f);
        tip.setPadding(dp(2), dp(10), 0, 0);
        box.addView(tip);

        sv.addView(box, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return root;
    }

    private View buildCard(final int i) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF141E30);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0xFF1E2C42);
        card.setBackground(bg);
        card.setPadding(dp(18), dp(15), dp(18), dp(15));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        TextView name = new TextView(this);
        name.setText(NAMES[i]);
        name.setTextColor(0xFFE2E8F0);
        name.setTextSize(17);
        name.setTypeface(null, Typeface.BOLD);
        left.addView(name);

        TextView cap = new TextView(this);
        cap.setText("振幅 " + AMPS[i] + "/255 · " + MS[i] + " 毫秒");
        cap.setTextColor(0xFF6F86A6);
        cap.setTextSize(11);
        cap.setPadding(0, dp(4), 0, 0);
        left.addView(cap);

        top.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tap = new TextView(this);
        tap.setText("点按");
        tap.setTextColor(0xFF22D3EE);
        tap.setTextSize(12);
        GradientDrawable tapBg = new GradientDrawable();
        tapBg.setColor(0x1A22D3EE);
        tapBg.setCornerRadius(dp(13));
        tap.setBackground(tapBg);
        tap.setPadding(dp(13), dp(6), dp(13), dp(6));
        top.addView(tap);

        card.addView(top);

        // 强度条：青色部分按振幅比例
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable track = new GradientDrawable();
        track.setColor(0xFF1B2A40);
        track.setCornerRadius(dp(3));
        bar.setBackground(track);

        View fill = new View(this);
        GradientDrawable fbg = new GradientDrawable();
        fbg.setColor(i >= 4 ? 0xFFFF8A5C : 0xFF22D3EE);
        fbg.setCornerRadius(dp(3));
        fill.setBackground(fbg);
        bar.addView(fill, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, AMPS[i]));
        View rest = new View(this);
        bar.addView(rest, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, 255 - AMPS[i])));

        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        barLp.topMargin = dp(13);
        card.addView(bar, barLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        card.setOnClickListener(v -> fire(i, card));
        card.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.975f).scaleY(0.975f).setDuration(80).start();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP
                    || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            }
            return false;
        });
        card.setClickable(true);

        cards.add(card);
        return card;
    }

    private void setCardsEnabled(boolean enabled) {
        for (View c : cards) {
            c.setEnabled(enabled);
            c.setAlpha(enabled ? 1f : 0.38f);
        }
    }

    // ---------------- 自绘提示框 ----------------

    private void showNotice(String title, String msg) {
        if (isFinishing() || isDestroyed()) return;
        final Dialog d = new Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF141E30);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0xFF1E3448);
        box.setBackground(bg);
        box.setPadding(dp(22), dp(22), dp(22), dp(14));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFE2E8F0);
        t.setTextSize(17);
        t.setTypeface(null, Typeface.BOLD);
        box.addView(t);

        TextView m = new TextView(this);
        m.setText(msg);
        m.setTextColor(0xFF9FB0C8);
        m.setTextSize(13);
        m.setLineSpacing(dp(4), 1f);
        m.setPadding(0, dp(10), 0, dp(18));
        box.addView(m);

        TextView ok = new TextView(this);
        ok.setText("知道了");
        ok.setTextColor(0xFF0B1220);
        ok.setTextSize(14);
        ok.setTypeface(null, Typeface.BOLD);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(0, dp(11), 0, dp(11));
        GradientDrawable okBg = new GradientDrawable();
        okBg.setColor(0xFF22D3EE);
        okBg.setCornerRadius(dp(14));
        ok.setBackground(okBg);
        ok.setOnClickListener(v -> d.dismiss());
        box.addView(ok, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels - dp(64)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
        }
        d.show();
    }

    private int dp(int v) {
        return Math.round(v * density);
    }
}