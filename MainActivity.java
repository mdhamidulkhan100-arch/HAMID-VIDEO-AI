package com.hamid.videoai;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int PICK_VIDEO = 101;
    private LinearLayout root;
    private VideoView preview;
    private TextView status;

    private int bg = Color.rgb(12, 16, 27);
    private int panel = Color.rgb(25, 32, 48);
    private int accent = Color.rgb(91, 205, 166);
    private int white = Color.WHITE;
    private int muted = Color.rgb(174, 186, 202);

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showHome();
    }

    private void setup(String title) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(20));
        root.setBackgroundColor(bg);
        setContentView(root);

        TextView heading = new TextView(this);
        heading.setText(title);
        heading.setTextColor(white);
        heading.setTextSize(25);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setTypeface(null, 1);
        root.addView(heading, new LinearLayout.LayoutParams(-1, dp(54)));
    }

    private void showHome() {
        setup("HAMID VIDEO AI");
        TextView tagline = text("Create • Edit • Export", 14, muted);
        root.addView(tagline);
        space(18);

        TextView hero = text("আপনার ভিডিও স্টুডিও", 22, white);
        hero.setTypeface(null, 1);
        root.addView(hero);
        root.addView(text("ভিডিও এডিটিং অফলাইনে। AI সুবিধা ইন্টারনেটের মাধ্যমে।", 14, muted));
        space(22);

        addButton("＋  নতুন ভিডিও প্রজেক্ট", accent, Color.rgb(10, 28, 24), this::pickVideo);
        addButton("✦  AI ছবি ও ভিডিও", panel, white, () -> showInfo("AI Studio",
                "AI ছবি ও ভিডিও তৈরির সংযোগ পরবর্তী ধাপে যুক্ত হবে। এখন এটি প্রস্তুতিমূলক স্ক্রিন।"));
        addButton("▣  আমার প্রজেক্ট", panel, white, () -> showInfo("আমার প্রজেক্ট",
                "প্রজেক্ট সংরক্ষণ ও পুনরায় খোলার সুবিধা পরবর্তী ধাপে যুক্ত হবে।"));
        addButton("◉  ক্রেডিট ও বিজ্ঞাপন", panel, white, () -> showInfo("Reward Center",
                "Rewarded Ad দেখে AI ক্রেডিট পাওয়ার ব্যবস্থা পরবর্তী ধাপে AdMob দিয়ে যুক্ত হবে।"));
        space(18);

        TextView footer = text("Developed by Hamidul  •  Version 0.1.0", 12, muted);
        footer.setGravity(Gravity.CENTER);
        root.addView(footer);
    }

    private void pickVideo() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/*");
        startActivityForResult(intent, PICK_VIDEO);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_VIDEO && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) showEditor(uri);
        }
    }

    private void showEditor(Uri uri) {
        setup("ভিডিও প্রিভিউ");
        preview = new VideoView(this);
        preview.setVideoURI(uri);
        root.addView(preview, new LinearLayout.LayoutParams(-1, dp(230)));
        preview.setOnPreparedListener(mp -> {
            mp.setLooping(true);
            preview.start();
        });
        space(12);
        status = text("ভিডিও লোড হয়েছে। এটি প্রথম সংস্করণের প্রিভিউ।", 14, muted);
        root.addView(status);
        space(14);
        addButton("▶  আবার চালান", accent, Color.BLACK, () -> preview.start());
        addButton("↩  হোমে ফিরে যান", panel, white, this::showHome);
        addButton("Export", panel, white, () -> Toast.makeText(this,
                "Export সুবিধা পরবর্তী ধাপে যুক্ত হবে।", Toast.LENGTH_LONG).show());
    }

    private void showInfo(String title, String message) {
        setup(title);
        root.addView(text(message, 16, muted));
        space(20);
        addButton("হোমে ফিরে যান", accent, Color.BLACK, this::showHome);
    }

    private TextView text(String value, int size, int color) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        return v;
    }

    private void addButton(String label, int color, int textColor, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(textColor);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.topMargin = dp(10);
        root.addView(b, lp);
        b.setOnClickListener(v -> action.run());
    }

    private void space(int height) {
        View v = new View(this);
        root.addView(v, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
