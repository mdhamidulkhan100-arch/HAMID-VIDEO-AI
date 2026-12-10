package com.hamid.videoai;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;

@UnstableApi
public class MainActivity extends Activity {

    private static final int PICK_VIDEO = 10;
    private static final int PICK_AUDIO = 11;

    private final ArrayList<Uri> videos = new ArrayList<>();
    private final ArrayList<Uri> audios = new ArrayList<>();

    private LinearLayout root, videoList, audioList;
    private PlayerView playerView;
    private ExoPlayer player;
    private TextView status;

    private final int bg = Color.rgb(13,18,29);
    private final int panel = Color.rgb(28,37,53);
    private final int accent = Color.rgb(77,211,164);
    private final int muted = Color.rgb(184,195,210);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        showHome();
    }

    private void showHome() {
        page("HAMID VIDEO AI");
        addText("ভিডিও এডিটর • সংস্করণ 0.3.0", 17, muted);
        gap(20);
        addText("আপনার ভিডিও এডিটিং শুরু করুন", 20, Color.WHITE);
        addButton("＋ নতুন ভিডিও এডিট", accent, Color.BLACK, this::openEditor);
        addText("একাধিক ভিডিও ও অডিও আলাদাভাবে যোগ করুন।", 13, muted);
    }

    private void openEditor() {
        page("ভিডিও এডিটিং টাইমলাইন");

        playerView = new PlayerView(this);
        playerView.setUseController(true);
        root.addView(playerView, new LinearLayout.LayoutParams(-1, dp(220)));

        gap(12);
        addText("VIDEO TIMELINE", 18, Color.WHITE);
        addButton("＋ ভিডিও যোগ করুন", accent, Color.BLACK, this::pickVideo);

        videoList = new LinearLayout(this);
        videoList.setOrientation(LinearLayout.VERTICAL);
        root.addView(videoList);

        gap(18);
        addText("AUDIO TIMELINE", 18, Color.WHITE);
        addButton("＋ অডিও যোগ করুন", accent, Color.BLACK, this::pickAudio);

        audioList = new LinearLayout(this);
        audioList.setOrientation(LinearLayout.VERTICAL);
        root.addView(audioList);

        gap(12);
        status = addText("প্রথমে ভিডিও যোগ করুন।", 14, muted);

        addButton("▶ সব ভিডিও Preview", panel, Color.WHITE, this::playAll);
        addButton("MP4 Export", panel, Color.WHITE,
                () -> info("একাধিক ভিডিও ও অডিও Export পরবর্তী ধাপে যুক্ত হবে।"));
        addButton("হোম", panel, Color.WHITE, this::showHome);

        refreshTimeline();
    }

    private void pickVideo() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                   Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, PICK_VIDEO);
    }

    private void pickAudio() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                   Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, PICK_AUDIO);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null ||
                data.getData() == null) return;

        Uri uri = data.getData();

        try {
            getContentResolver().takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {}

        if (requestCode == PICK_VIDEO) {
            videos.add(uri);
            refreshTimeline();
            playAll();
        } else if (requestCode == PICK_AUDIO) {
            audios.add(uri);
            refreshTimeline();
        }
    }

    private void refreshTimeline() {
        if (videoList == null || audioList == null) return;

        videoList.removeAllViews();
        audioList.removeAllViews();

        for (int n = 0; n < videos.size(); n++) {
            final int index = n;
            addTimelineItem(videoList, "ভিডিও " + (n + 1),
                () -> {
                    videos.remove(index);
                    refreshTimeline();
                    playAll();
                });
        }

        for (int n = 0; n < audios.size(); n++) {
            final int index = n;
            addTimelineItem(audioList, "অডিও " + (n + 1),
                () -> {
                    audios.remove(index);
                    refreshTimeline();
                });
        }

        if (status != null) {
            status.setText("ভিডিও: " + videos.size() +
                    " টি | অডিও: " + audios.size() + " টি");
        }
    }

    private void addTimelineItem(LinearLayout list, String name,
                                 Runnable deleteAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(8), dp(5));
        row.setBackgroundColor(panel);

        TextView label = new TextView(this);
        label.setText(name);
        label.setTextColor(Color.WHITE);
        label.setTextSize(15);
        row.addView(label, new LinearLayout.LayoutParams(0, dp(48), 1));

        Button remove = new Button(this);
        remove.setText("মুছুন");
        remove.setTextSize(12);
        remove.setAllCaps(false);
        remove.setOnClickListener(v -> deleteAction.run());
        row.addView(remove);

        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(5);
        list.addView(row, p);
    }

    private void playAll() {
        if (videos.isEmpty()) {
            info("আগে ভিডিও যোগ করুন।");
            return;
        }

        if (player != null) {
            player.release();
            player = null;
        }

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        ArrayList<MediaItem> items = new ArrayList<>();
        for (Uri uri : videos) {
            items.add(MediaItem.fromUri(uri));
        }

        player.setMediaItems(items);
        player.prepare();
        player.play();

        if (status != null) status.setText("ভিডিও Preview চলছে।");
    }

    private void page(String title) {
        if (player != null) {
            player.release();
            player = null;
        }

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(22));
        root.setBackgroundColor(bg);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        TextView heading = addText(title, 23, Color.WHITE);
        heading.setTypeface(null, 1);
        gap(12);
    }

    private TextView addText(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        root.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private void addButton(String label, int color, int textColor,
                           Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(textColor);
        b.setBackgroundTintList(
            android.content.res.ColorStateList.valueOf(color));

        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, dp(52));
        p.topMargin = dp(7);
        root.addView(b, p);
        b.setOnClickListener(v -> action.run());
    }

    private void gap(int h) {
        View v = new View(this);
        root.addView(v, new LinearLayout.LayoutParams(1, dp(h)));
    }

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics()
                .density + 0.5f);
    }

    private void info(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
