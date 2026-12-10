package com.hamid.videoai;

import android.app.Activity;
import android.content.Intent;
import android.content.ClipData;
import android.view.DragEvent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.view.Gravity;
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
    private static final int PICK_IMAGE = 12;

    private final ArrayList<Uri> videos = new ArrayList<>();
    private final ArrayList<Uri> images = new ArrayList<>();
    private final ArrayList<Uri> audios = new ArrayList<>();

    private LinearLayout root, videoTrack, imageTrack, audioTrack;
    private PlayerView playerView;
    private ExoPlayer player;
    private TextView status;

    private final int bg = Color.rgb(10, 15, 26);
    private final int panel = Color.rgb(25, 34, 49);
    private final int purple = Color.rgb(133, 91, 255);
    private final int teal = Color.rgb(26, 205, 177);
    private final int white = Color.WHITE;
    private final int muted = Color.rgb(165, 178, 198);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        showEditor();
    }

    private void showEditor() {
        page();

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text("HAMID VIDEO AI", 20, white, true);
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        Button export = button("Export", purple, white);
        export.setOnClickListener(v -> info("MP4 Export পরবর্তী ধাপে যুক্ত হবে।"));
        top.addView(export);
        root.addView(top);

        gap(10);
        playerView = new PlayerView(this);
        playerView.setUseController(true);
        playerView.setBackgroundColor(Color.BLACK);
        root.addView(playerView, new LinearLayout.LayoutParams(-1, dp(205)));

        gap(10);
        LinearLayout time = new LinearLayout(this);
        time.setGravity(Gravity.CENTER_VERTICAL);
        time.addView(text("00:00", 13, white, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        time.addView(text("1080P", 13, muted, true));
        root.addView(time);

        gap(12);
        addRuler();

        addTrackTitle("VIDEO TRACK", "＋ ভিডিও", this::pickVideo, purple);
        videoTrack = trackContainer();
        root.addView(videoTrack);

        gap(12);
        addTrackTitle("AUDIO TRACK", "＋ অডিও", this::pickAudio, teal);
        audioTrack = trackContainer();
        root.addView(audioTrack);

        gap(12);
        addTrackTitle("IMAGE TRACK", "＋ ছবি", this::pickImage, teal);
        imageTrack = trackContainer();
        root.addView(imageTrack);

        gap(12);
        status = text("ভিডিও: ০ | ছবি: ০ | অডিও: ০", 14, muted, false);
        root.addView(status);

        gap(12);
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        String[] labels = {"Media", "Audio", "Text", "Effect", "Filter", "Adjust", "Speed"};
        for (String s : labels) {
            TextView t = text(s, 11, white, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(7), dp(12), dp(7), dp(12));
            tools.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            t.setOnClickListener(v -> {
                if (s.equals("Media")) pickVideo();
                else if (s.equals("Audio")) pickAudio();
                else info(s + " টুল পরবর্তী ধাপে যুক্ত হবে।");
            });
        }
        root.addView(tools);

        Button preview = button("▶ সব ভিডিও Preview", panel, white);
        preview.setOnClickListener(v -> playAll());
        root.addView(preview);

        refreshTracks();
    }

    private void addRuler() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout ruler = new LinearLayout(this);
        ruler.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 0; i <= 12; i++) {
            TextView tick = text(String.format("%02d:%02d", i / 2, (i % 2) * 30),
                    11, muted, false);
            tick.setGravity(Gravity.CENTER);
            ruler.addView(tick, new LinearLayout.LayoutParams(dp(68), dp(28)));
        }
        scroll.addView(ruler);
        root.addView(scroll);
    }

    private void addTrackTitle(String title, String add,
                               Runnable action, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(title, 14, white, true);
        row.addView(label, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button plus = button(add, color, Color.BLACK);
        plus.setOnClickListener(v -> action.run());
        row.addView(plus);
        root.addView(row);
    }

    private LinearLayout trackContainer() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(5), dp(7), dp(5), dp(7));
        box.setBackground(round(panel, 12));
        return box;
    }

    private void openMediaPicker(String mime, String title, int requestCode) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType(mime);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(Intent.createChooser(i, title), requestCode);
    }

    private void pickVideo() {
        openMediaPicker("video/*", "Gallery থেকে ভিডিও নির্বাচন করুন", PICK_VIDEO);
    }

    private void pickImage() {
        openMediaPicker("image/*", "Gallery থেকে ছবি নির্বাচন করুন", PICK_IMAGE);
    }

    private void pickAudio() {
        openMediaPicker("audio/*", "অডিও নির্বাচন করুন", PICK_AUDIO);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        ArrayList<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                selected.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }

        int permissionFlags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        for (Uri u : selected) {
            try {
                getContentResolver().takePersistableUriPermission(u, permissionFlags);
            } catch (Exception ignored) {
            }
        }

        if (requestCode == PICK_VIDEO) {
            for (Uri u : selected) if (!videos.contains(u)) videos.add(u);
        } else if (requestCode == PICK_IMAGE) {
            for (Uri u : selected) if (!images.contains(u)) images.add(u);
        } else if (requestCode == PICK_AUDIO) {
            for (Uri u : selected) if (!audios.contains(u)) audios.add(u);
        }
        refreshTracks();
    }

    private void refreshTracks() {
        if (videoTrack == null || imageTrack == null || audioTrack == null) return;
        videoTrack.removeAllViews();
        imageTrack.removeAllViews();
        audioTrack.removeAllViews();

        HorizontalScrollView vScroll = new HorizontalScrollView(this);
        vScroll.setHorizontalScrollBarEnabled(true);
        LinearLayout vRow = new LinearLayout(this);
        for (int i = 0; i < videos.size(); i++) {
            final int index = i;
            vRow.addView(clipCard("VIDEO " + (i + 1), fileName(videos.get(i)),
                    purple, videos, index, () -> playMedia(videos.get(index)),
                    () -> { videos.remove(index); refreshTracks(); }));
        }
        vScroll.addView(vRow);
        videoTrack.addView(vScroll);

        HorizontalScrollView aScroll = new HorizontalScrollView(this);
        aScroll.setHorizontalScrollBarEnabled(true);
        LinearLayout aRow = new LinearLayout(this);
        for (int i = 0; i < audios.size(); i++) {
            final int index = i;
            aRow.addView(clipCard("AUDIO " + (i + 1), fileName(audios.get(i)),
                    teal, audios, index, () -> playMedia(audios.get(index)),
                    () -> { audios.remove(index); refreshTracks(); }));
        }
        aScroll.addView(aRow);
        audioTrack.addView(aScroll);

        HorizontalScrollView iScroll = new HorizontalScrollView(this);
        iScroll.setHorizontalScrollBarEnabled(true);
        LinearLayout iRow = new LinearLayout(this);
        for (int i = 0; i < images.size(); i++) {
            final int index = i;
            iRow.addView(clipCard("IMAGE " + (i + 1), fileName(images.get(i)),
                    teal, images, index,
                    () -> info("ছবি নির্বাচন করা হয়েছে"),
                    () -> { images.remove(index); refreshTracks(); }));
        }
        iScroll.addView(iRow);
        imageTrack.addView(iScroll);

        if (status != null) {
            status.setText("ভিডিও: " + videos.size() + " টি  |  ছবি: " +
                    images.size() + " টি  |  অডিও: " + audios.size() + " টি");
        }
    }

    private View clipCard(String title, String filename, int color,
                          ArrayList<Uri> items, int index,
                          Runnable select, Runnable remove) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(9), dp(7), dp(9), dp(7));
        card.setBackground(round(color, 10));
        card.setOnClickListener(v -> {
            card.setBackground(round(Color.rgb(255, 205, 80), 10));
            select.run();
        });
        card.setOnLongClickListener(v -> {
            ClipData data = ClipData.newPlainText("clip-index", String.valueOf(index));
            v.startDragAndDrop(data, new View.DragShadowBuilder(v), null, 0);
            return true;
        });
        card.setOnDragListener((v, event) -> {
            if (event.getAction() == DragEvent.ACTION_DROP) {
                try {
                    int from = Integer.parseInt(event.getClipData().getItemAt(0).getText().toString());
                    int to = index;
                    if (from >= 0 && from < items.size() && to >= 0 && to < items.size() && from != to) {
                        Uri moving = items.remove(from);
                        items.add(to, moving);
                        refreshTracks();
                    }
                } catch (Exception ignored) {}
                return true;
            }
            return true;
        });
        card.addView(text(title, 11, Color.BLACK, true));
        TextView f = text(filename, 11, Color.BLACK, false);
        f.setMaxWidth(dp(115));
        f.setMaxLines(2);
        card.addView(f);
        card.addView(text("Tap: Select • Hold: Move", 9, Color.BLACK, false));
        Button x = button("✕ Remove", Color.rgb(235, 235, 245), Color.BLACK);
        x.setTextSize(10);
        x.setOnClickListener(v -> remove.run());
        card.addView(x);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(145), dp(112));
        p.setMargins(dp(4), dp(3), dp(4), dp(3));
        card.setLayoutParams(p);
        return card;
    }

    private void playMedia(Uri uri) {
        if (player != null) player.release();
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(uri));
        player.prepare();
        player.play();
    }

    private String fileName(Uri uri) {
        String result = "Media file";
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) result = c.getString(index);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return result;
    }

    private void playAll() {
        if (videos.isEmpty()) {
            info("আগে Gallery থেকে ভিডিও যোগ করুন।");
            return;
        }
        if (player != null) player.release();

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        ArrayList<MediaItem> items = new ArrayList<>();
        for (Uri uri : videos) items.add(MediaItem.fromUri(uri));
        player.setMediaItems(items);
        player.prepare();
        player.play();
    }

    private void page() {
        if (player != null) {
            player.release();
            player = null;
        }
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(20));
        root.setBackgroundColor(bg);

        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.addView(root);
        setContentView(page);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private Button button(String value, int color, int textColor) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(textColor);
        b.setBackground(round(color, 10));
        return b;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private void gap(int h) {
        View v = new View(this);
        root.addView(v, new LinearLayout.LayoutParams(1, dp(h)));
    }

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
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
