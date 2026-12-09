package com.hamid.videoai;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.Composition;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileInputStream;
import java.io.IOException;

@UnstableApi
public class MainActivity extends Activity {
    private static final int PICK_VIDEO = 10;
    private static final int CREATE_EXPORT = 11;

    private LinearLayout root;
    private PlayerView playerView;
    private ExoPlayer player;
    private Uri sourceUri;
    private EditText trimStart, trimEnd;
    private TextView status;
    private Transformer transformer;
    private File pendingExport;

    private final int bg = Color.rgb(13, 18, 29);
    private final int panel = Color.rgb(28, 37, 53);
    private final int accent = Color.rgb(77, 211, 164);
    private final int muted = Color.rgb(184, 195, 210);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        showHome();
    }

    private void showHome() {
        page("HAMID VIDEO AI");
        addText("ভিডিও এডিটর • প্রথম কার্যকর সংস্করণ", 16, muted);
        gap(18);
        addText("এখন যা কাজ করবে", 20, Color.WHITE);
        addText("ভিডিও নির্বাচন • Preview • শুরু/শেষ সময় দিয়ে Trim • MP4 Export", 14, muted);
        gap(16);
        addButton("＋ নতুন ভিডিও এডিট", accent, Color.BLACK, this::pickVideo);
        addButton("এডিটিং পরিকল্পনা", panel, Color.WHITE, () ->
                info("পরবর্তী ধাপে Timeline, একাধিক ক্লিপ, Text, Audio ও Overlay যোগ হবে।"));
        addText("অফলাইন এডিটিং • AI সুবিধা পরবর্তী আপডেটে", 12, muted);
    }

    private void openEditor(Uri uri) {
        sourceUri = uri;
        page("ভিডিও এডিট");
        playerView = new PlayerView(this);
        playerView.setUseController(true);
        root.addView(playerView, new LinearLayout.LayoutParams(-1, dp(230)));

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(uri));
        player.prepare();
        player.play();

        gap(12);
        addText("Trim সময় (সেকেন্ড)", 17, Color.WHITE);
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.HORIZONTAL);
        trimStart = new EditText(this);
        trimStart.setSingleLine(true);
        trimStart.setText("0");
        trimStart.setHint("শুরু");
        trimStart.setTextColor(Color.WHITE);
        trimStart.setHintTextColor(muted);
        trimStart.setInputType( android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        trimEnd = new EditText(this);
        trimEnd.setSingleLine(true);
        trimEnd.setText("0");
        trimEnd.setHint("শেষ (0 = পুরো ভিডিও)");
        trimEnd.setTextColor(Color.WHITE);
        trimEnd.setHintTextColor(muted);
        trimEnd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        fields.addView(trimStart, new LinearLayout.LayoutParams(0, dp(54), 1));
        fields.addView(trimEnd, new LinearLayout.LayoutParams(0, dp(54), 1));
        root.addView(fields);

        status = addText("ভিডিও প্রস্তুত। পুরো ভিডিও রাখতে শেষ সময় 0 রাখুন।", 13, muted);
        gap(10);
        addButton("▶ Preview আবার চালান", panel, Color.WHITE, () -> {
            if (player != null) { player.seekTo(0); player.play(); }
        });
        addButton("Export MP4", accent, Color.BLACK, this::startExport);
        addButton("অন্য ভিডিও নির্বাচন", panel, Color.WHITE, this::pickVideo);
        addButton("হোম", panel, Color.WHITE, this::showHome);
    }

    private void startExport() {
        if (sourceUri == null) return;
        long startMs, endMs;
        try {
            startMs = (long)(Double.parseDouble(trimStart.getText().toString().trim()) * 1000);
            endMs = (long)(Double.parseDouble(trimEnd.getText().toString().trim()) * 1000);
        } catch (Exception e) {
            toast("সময় সঠিকভাবে লিখুন।"); return;
        }
        if (startMs < 0 || (endMs > 0 && endMs <= startMs)) {
            toast("শেষ সময় শুরুর সময়ের চেয়ে বেশি হতে হবে।"); return;
        }

        try {
            MediaItem.Builder mediaBuilder = new MediaItem.Builder().setUri(sourceUri);
            if (endMs > 0) {
                mediaBuilder.setClippingConfiguration(
                    new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build());
            } else if (startMs > 0) {
                // A non-zero start still needs an end; use the player duration when available.
                long duration = player == null ? 0 : player.getDuration();
                if (duration <= startMs) { toast("ভিডিওর দৈর্ঘ্য পাওয়া যায়নি। শেষ সময় লিখুন।"); return; }
                mediaBuilder.setClippingConfiguration(
                    new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(duration)
                        .build());
            }

            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "exports");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("Export folder তৈরি হয়নি");
            pendingExport = new File(dir, "HAMID_EDIT_" + System.currentTimeMillis() + ".mp4");

            transformer = new Transformer.Builder(this)
                .addListener(new Transformer.Listener() {
                    @Override public void onCompleted(Composition composition, ExportResult result) {
                        status.setText("Export সম্পন্ন। এখন কোথায় সংরক্ষণ করবেন নির্বাচন করুন।");
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("video/mp4");
                        intent.putExtra(Intent.EXTRA_TITLE, pendingExport.getName());
                        startActivityForResult(intent, CREATE_EXPORT);
                    }
                    @Override public void onError(Composition composition, ExportResult result, ExportException error) {
                        status.setText("Export ব্যর্থ: " + error.getMessage());
                        toast("Export ব্যর্থ হয়েছে। অন্য ভিডিও দিয়ে চেষ্টা করুন।");
                    }
                }).build();

            status.setText("ভিডিও Export হচ্ছে… অ্যাপ বন্ধ করবেন না।");
            transformer.start(new EditedMediaItem.Builder(mediaBuilder.build()).build(), pendingExport.getAbsolutePath());
        } catch (Exception e) {
            status.setText("সমস্যা: " + e.getMessage());
            toast("Export শুরু করা যায়নি।");
        }
    }

    private void pickVideo() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, PICK_VIDEO);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == PICK_VIDEO && data.getData() != null) {
            sourceUri = data.getData();
            try { getContentResolver().takePersistableUriPermission(sourceUri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) {}
            openEditor(sourceUri);
        } else if (requestCode == CREATE_EXPORT && data.getData() != null && pendingExport != null) {
            copyExport(pendingExport, data.getData());
        }
    }

    private void copyExport(File file, Uri destination) {
        new Thread(() -> {
            try (InputStream in = new FileInputStream(file);
                 OutputStream out = getContentResolver().openOutputStream(destination)) {
                if (out == null) throw new IOException("ফাইল সংরক্ষণ করা যায়নি");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
                runOnUiThread(() -> {
                    status.setText("ভিডিও সংরক্ষিত হয়েছে।");
                    toast("ভিডিও সফলভাবে সংরক্ষিত হয়েছে।");
                });
            } catch (Exception e) {
                runOnUiThread(() -> { status.setText("সংরক্ষণ ব্যর্থ: " + e.getMessage()); toast("ফাইল সংরক্ষণ করা যায়নি।"); });
            }
        }).start();
    }

    private void page(String title) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(22), dp(16), dp(18));
        root.setBackgroundColor(bg);
        setContentView(root);
        TextView heading = addText(title, 24, Color.WHITE);
        heading.setTypeface(null, 1);
        gap(12);
    }

    private TextView addText(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        root.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private void addButton(String label, int color, int textColor, Runnable action) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(textColor);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52));
        p.topMargin = dp(8); root.addView(b, p);
        b.setOnClickListener(v -> action.run());
    }

    private void gap(int h) { View v = new View(this); root.addView(v, new LinearLayout.LayoutParams(1, dp(h))); }
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void info(String s) { toast(s); }

    @Override protected void onDestroy() {
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
