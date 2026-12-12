package com.hamid.videoai;

import android.media.MediaMetadataRetriever;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;

@UnstableApi
public class MainActivity extends Activity {

    private final int bg = Color.rgb(13, 17, 29);
    private final int panel = Color.rgb(29, 37, 54);
    private final int purple = Color.rgb(139, 92, 246);
    private final int white = Color.WHITE;
    private final int muted = Color.rgb(165, 177, 199);

    private final ArrayList<MediaFile> media = new ArrayList<>();
    private final TimelineEngine timelineEngine = new TimelineEngine();
    private final HashSet<String> selected = new HashSet<>();

    private LinearLayout root, grid;
    private TextView countText;
    private String filter = "all";
    private ExoPlayer player;
    private PlayerView playerView;
    private ImageView previewImage;
    private String selectedClipId = null;
    private long playheadMs = 0;
    private TextView timelineInfo;
    private SeekBar timelineSeekBar;
    private TimelineCanvasView timelineCanvas;
    private final android.os.Handler playbackHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable playbackTicker;

    private static class MediaFile {
        Uri uri;
        String name;
        boolean video;
        long date;

        MediaFile(Uri u, String n, boolean v, long d) {
            uri = u;
            name = n;
            video = v;
            date = d;
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        showEditor();
    }

    private void checkPermission() {
        ArrayList<String> permissions = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= 34) {
            addPermission(permissions, Manifest.permission.READ_MEDIA_IMAGES);
            addPermission(permissions, Manifest.permission.READ_MEDIA_VIDEO);
            addPermission(permissions,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        } else if (Build.VERSION.SDK_INT >= 33) {
            addPermission(permissions, Manifest.permission.READ_MEDIA_IMAGES);
            addPermission(permissions, Manifest.permission.READ_MEDIA_VIDEO);
        } else {
            addPermission(permissions, Manifest.permission.READ_EXTERNAL_STORAGE);
        }

        boolean mediaAccess = false;

        if (Build.VERSION.SDK_INT >= 34) {
            mediaAccess =
                    hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
                    hasPermission(Manifest.permission.READ_MEDIA_VIDEO) ||
                    hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        } else if (Build.VERSION.SDK_INT >= 33) {
            mediaAccess =
                    hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
                    hasPermission(Manifest.permission.READ_MEDIA_VIDEO);
        } else {
            mediaAccess = hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE);
        }

        if (mediaAccess) {
            loadGallery();
        } else {
            requestPermissions(permissions.toArray(new String[0]), 100);
        }
    }

    private void addPermission(ArrayList<String> list, String permission) {
        if (ContextCompat.checkSelfPermission(this, permission)
                != PackageManager.PERMISSION_GRANTED) {
            list.add(permission);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 100) {
            boolean granted = false;
            for (int result : results) {
                if (result == PackageManager.PERMISSION_GRANTED) {
                    granted = true;
                    break;
                }
            }

            if (granted) {
                loadGallery();
            } else {
                android.widget.Toast.makeText(this,
                        "Gallery permission denied. Allow access to view media.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showGallery() {
        page();

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = text("HAMID VIDEO AI", 21, white, true);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(55), 1));

        TextView version = text("NEW EDITOR", 10, purple, true);
        header.addView(version);
        root.addView(header);

        root.addView(text("তোমার মিডিয়া লাইব্রেরি", 18, white, true));
        root.addView(text("ভিডিও ও ছবি নির্বাচন করে Timeline-এ যোগ করো",
                12, muted, false));

        gap(15);

        LinearLayout filters = new LinearLayout(this);
        filters.setGravity(Gravity.CENTER);
        addFilter(filters, "সব", "all");
        addFilter(filters, "ভিডিও", "video");
        addFilter(filters, "ছবি", "image");
        root.addView(filters);

        gap(12);

        countText = text("নির্বাচিত: ০", 15, white, true);
        root.addView(countText);

        gap(8);

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        root.addView(grid);

        gap(12);

        Button add = button("＋  ADD TO TIMELINE", purple, white);
        add.setOnClickListener(v -> addSelected());
        root.addView(add);

        gap(8);

        Button refresh = button("Gallery Refresh", panel, white);
        refresh.setOnClickListener(v -> loadGallery());
        root.addView(refresh);

        gap(20);
        checkPermission();
    }

    private void addFilter(LinearLayout row, String label, String value) {
        Button b = button(label, panel, white);
        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(0, dp(45), 1);
        p.setMargins(dp(3), 0, dp(3), 0);
        row.addView(b, p);
        b.setOnClickListener(v -> {
            filter = value;
            renderGrid();
        });
    }

    private void loadGallery() {
        media.clear();

        boolean imageAllowed = hasPermission(Manifest.permission.READ_MEDIA_IMAGES);
        boolean videoAllowed = hasPermission(Manifest.permission.READ_MEDIA_VIDEO);
        boolean selectedAllowed = Build.VERSION.SDK_INT >= 34 &&
                hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        boolean oldAllowed = Build.VERSION.SDK_INT < 33 &&
                hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE);

        if (oldAllowed || imageAllowed || videoAllowed || selectedAllowed) {
            if (oldAllowed || imageAllowed || selectedAllowed) {
                readMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false);
            }
            if (oldAllowed || videoAllowed || selectedAllowed) {
                readMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true);
            }
        } else {
            renderGrid();
            return;
        }

        Collections.sort(media, (a, b) ->
                Long.compare(b.date, a.date));

        renderGrid();
    }

    private boolean hasPermission(String permission) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void readMedia(Uri collection, boolean isVideo) {
        String[] projection = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED
        };

        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    collection, projection, null, null,
                    MediaStore.MediaColumns.DATE_ADDED + " DESC");

            if (cursor == null) return;

            int idCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns._ID);
            int nameCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.DISPLAY_NAME);
            int dateCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.DATE_ADDED);

            while (cursor.moveToNext()) {
                long id = cursor.getLong(idCol);
                String name = cursor.getString(nameCol);
                long date = cursor.getLong(dateCol);

                Uri uri = ContentUris.withAppendedId(collection, id);
                media.add(new MediaFile(uri, name, isVideo, date));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gallery পড়তে সমস্যা হয়েছে",
                    Toast.LENGTH_SHORT).show();
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    private void renderGrid() {
        if (grid == null) return;
        grid.removeAllViews();

        ArrayList<MediaFile> visible = new ArrayList<>();
        for (MediaFile item : media) {
            if (filter.equals("all") ||
                    (filter.equals("video") && item.video) ||
                    (filter.equals("image") && !item.video)) {
                visible.add(item);
            }
        }

        if (visible.isEmpty()) {
            TextView empty = text(
                    media.isEmpty()
                    ? "কোনো মিডিয়া পাওয়া যায়নি। Gallery Permission অনুমোদন করে Refresh করো।"
                    : "এই বিভাগে কোনো ফাইল নেই।",
                    14, muted, false);
            empty.setPadding(dp(12), dp(30), dp(12), dp(30));
            grid.addView(empty);
        }

        int columns = 3;
        LinearLayout row = null;

        for (int i = 0; i < visible.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setGravity(Gravity.TOP);
                grid.addView(row);
            }

            MediaFile item = visible.get(i);
            row.addView(mediaTile(item),
                    new LinearLayout.LayoutParams(0, dp(122), 1));
        }

        int remainder = visible.size() % columns;
        if (row != null && remainder != 0) {
            for (int i = remainder; i < columns; i++) {
                row.addView(new View(this),
                        new LinearLayout.LayoutParams(0, dp(122), 1));
            }
        }

        countText.setText("নির্বাচিত: " + selected.size() + " টি");
    }

    private View mediaTile(MediaFile item) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(round(panel, 9));
        tile.setClipToOutline(true);

        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.addView(image, new FrameLayout.LayoutParams(-1, -1));

        try {
            Bitmap bitmap;
            if (Build.VERSION.SDK_INT >= 29) {
                bitmap = getContentResolver().loadThumbnail(
                        item.uri, new Size(dp(120), dp(120)), null);
            } else if (item.video) {
                bitmap = MediaStore.Video.Thumbnails.getThumbnail(
                        getContentResolver(),
                        Long.parseLong(item.uri.getLastPathSegment()),
                        MediaStore.Video.Thumbnails.MINI_KIND, null);
            } else {
                bitmap = MediaStore.Images.Thumbnails.getThumbnail(
                        getContentResolver(),
                        Long.parseLong(item.uri.getLastPathSegment()),
                        MediaStore.Images.Thumbnails.MINI_KIND, null);
            }
            if (bitmap != null) image.setImageBitmap(bitmap);
        } catch (Exception ignored) {
            image.setBackgroundColor(Color.DKGRAY);
        }

        TextView type = text(item.video ? "▶ VIDEO" : "PHOTO",
                10, white, true);
        type.setPadding(dp(5), dp(3), dp(5), dp(3));
        type.setBackground(round(Color.rgb(0, 0, 0), 5));
        FrameLayout.LayoutParams typeParams =
                new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        tile.addView(type, typeParams);

        TextView check = text(selected.contains(item.uri.toString())
                ? "✓" : "＋", 18, white, true);
        check.setGravity(Gravity.CENTER);
        check.setBackground(round(selected.contains(item.uri.toString())
                ? purple : Color.rgb(50, 55, 70), 30));
        FrameLayout.LayoutParams checkParams =
                new FrameLayout.LayoutParams(dp(32), dp(32),
                        Gravity.TOP | Gravity.RIGHT);
        checkParams.setMargins(dp(4), dp(4), dp(4), dp(4));
        tile.addView(check, checkParams);

        tile.setOnClickListener(v -> {
            String key = item.uri.toString();
            if (selected.contains(key)) selected.remove(key);
            else selected.add(key);
            renderGrid();
        });

        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(-1, dp(112));
        p.setMargins(dp(3), dp(3), dp(3), dp(7));
        tile.setLayoutParams(p);

        return tile;
    }

    private long getVideoDurationMs(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            String value = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION);
            long duration = value == null ? 0 : Long.parseLong(value);
            return duration > 0 ? duration : -1L;
        } catch (Exception e) {
            return -1L;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    private void addSelected() {
        int added = 0;

        for (MediaFile item : media) {
            if (!selected.contains(item.uri.toString())) continue;

            boolean exists = false;
            for (TimelineEngine.Track track : timelineEngine.tracks) {
                for (TimelineEngine.Clip old : track.clips) {
                    if (old.uri != null && old.uri.equals(item.uri)) {
                        exists = true;
                        break;
                    }
                }
                if (exists) break;
            }

            if (exists) continue;

            String type = item.video
                    ? TimelineEngine.VIDEO : TimelineEngine.PHOTO;
            long mediaDuration = item.video
                    ? getVideoDurationMs(item.uri) : Long.MAX_VALUE;
            long duration = item.video
                    ? (mediaDuration > 0 ? mediaDuration : 10000L)
                    : 5000L;

            TimelineEngine.Clip clip = new TimelineEngine.Clip(
                    item.uri.toString(), type, item.name,
                    item.uri, timelineEngine.getTrackDurationMs(type), duration,
                    mediaDuration > 0 ? mediaDuration : Long.MAX_VALUE);

            if (timelineEngine.addClip(type, clip)) {
                selectedClipId = clip.id;
                added++;
            }
        }

        selected.clear();

        if (added == 0) {
            Toast.makeText(this, "নতুন মিডিয়া নির্বাচন করো",
                    Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, added + " টি মিডিয়া Timeline-এ যোগ হয়েছে",
                    Toast.LENGTH_SHORT).show();
            showEditor();
        }
    }



    private void showTimelineTrack(TimelineEngine.Track dataTrack) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(7), dp(6), dp(7), dp(6));
        row.setBackground(round(Color.rgb(20, 27, 42), 9));

        TextView label = text(dataTrack.name.toUpperCase(),
                11, white, true);
        row.addView(label, new LinearLayout.LayoutParams(
                dp(75), -2));

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(true);

        LinearLayout clips = new LinearLayout(this);
        clips.setGravity(Gravity.CENTER_VERTICAL);

        if (dataTrack.clips.isEmpty()) {
            clips.addView(text(
                    dataTrack.type.equals(TimelineEngine.AUDIO)
                            ? "＋ অডিও যোগ হবে"
                            : dataTrack.type.equals(TimelineEngine.TEXT)
                            ? "＋ Text যোগ হবে"
                            : "＋ Media থেকে যোগ করো",
                    11, muted, false));
        }

        for (TimelineEngine.Clip item : dataTrack.clips) {
            TextView chip = text(
                    (dataTrack.type.equals(TimelineEngine.VIDEO)
                            ? "▶ " : "▣ ") + item.name,
                    11, white, true);
            chip.setMaxWidth(dp(125));
            chip.setMaxLines(2);
            chip.setPadding(dp(9), dp(12), dp(9), dp(12));
            chip.setBackground(round(
                    dataTrack.type.equals(TimelineEngine.VIDEO)
                            ? purple : Color.rgb(36, 116, 105), 8));

            LinearLayout.LayoutParams cp =
                    new LinearLayout.LayoutParams(-2, -2);
            cp.setMargins(dp(3), 0, dp(3), 0);
            clips.addView(chip, cp);

            chip.setBackground(round(
                    item.id.equals(selectedClipId)
                            ? Color.rgb(235, 125, 45)
                            : dataTrack.type.equals(TimelineEngine.VIDEO)
                            ? purple : Color.rgb(36, 116, 105), 8));

            chip.setOnClickListener(v -> {
                selectedClipId = item.id;
                playheadMs = item.startMs;
                showEditor();
                playClip(item);
            });
        }

        scroll.addView(clips);
        row.addView(scroll, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout.LayoutParams rp =
                new LinearLayout.LayoutParams(-1, dp(62));
        rp.setMargins(0, dp(3), 0, dp(3));
        root.addView(row, rp);
    }

    private void showEditor() {
        page();

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = text("HAMID VIDEO AI", 19, white, true);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));

        Button gallery = button("＋ Media", purple, white);
        gallery.setOnClickListener(v -> showGallery());
        header.addView(gallery);
        root.addView(header);

        root.addView(text("PREVIEW", 13, muted, true));
        gap(6);

        FrameLayout previewFrame = new FrameLayout(this);
        previewFrame.setBackgroundColor(Color.BLACK);

        playerView = new PlayerView(this);
        if (player != null) playerView.setPlayer(player);
        playerView.setUseController(true);
        playerView.setBackgroundColor(Color.BLACK);
        previewFrame.addView(playerView,
                new FrameLayout.LayoutParams(-1, -1));

        previewImage = new ImageView(this);
        previewImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        previewImage.setBackgroundColor(Color.BLACK);
        previewImage.setVisibility(View.GONE);
        previewFrame.addView(previewImage,
                new FrameLayout.LayoutParams(-1, -1));

        root.addView(previewFrame,
                new LinearLayout.LayoutParams(-1, dp(190)));

        gap(12);

        root.addView(text("MULTI-TRACK TIMELINE",
                13, white, true));
        gap(6);

        timelineCanvas = new TimelineCanvasView(this, timelineEngine);
        timelineCanvas.setSelectedClip(selectedClipId);
        timelineCanvas.setPlayheadMs(playheadMs);
        timelineCanvas.setListener(new TimelineCanvasView.Listener() {
            @Override
            public void onClipSelected(TimelineEngine.Clip clip) {
                selectedClipId = clip.id;
                timelineCanvas.setSelectedClip(clip.id);
                if (timelineInfo != null) {
                    timelineInfo.setText(clip.name + "  |  "
                            + (clip.durationMs / 1000) + " সেকেন্ড");
                }
            }

            @Override
            public void onPlayheadChanged(long positionMs) {
                playheadMs = positionMs;
                if (timelineSeekBar != null) {
                    timelineSeekBar.setProgress((int) Math.min(
                            positionMs, timelineSeekBar.getMax()));
                }
                if (timelineInfo != null) {
                    timelineInfo.setText("Playhead: "
                            + (positionMs / 1000) + " সেকেন্ড");
                }
                TimelineEngine.Clip active = selectedClip();
                if (player != null && active != null
                        && TimelineEngine.VIDEO.equals(active.type)
                        && positionMs >= active.startMs
                        && positionMs <= active.endMs()) {
                    player.seekTo(Math.max(0L,
                            positionMs - active.startMs));
                }
            }

            @Override
            public void onTimelineChanged() {
                timelineCanvas.setSelectedClip(selectedClipId);
                if (timelineSeekBar != null) {
                    long total = Math.max(1, timelineEngine.getDurationMs());
                    timelineSeekBar.setMax((int) Math.min(
                            Integer.MAX_VALUE, total));
                }
                if (timelineInfo != null) {
                    TimelineEngine.Clip clip = selectedClip();
                    timelineInfo.setText(clip == null
                            ? "ক্লিপ নির্বাচন করুন"
                            : clip.name + "  |  "
                                    + (clip.durationMs / 1000) + " সেকেন্ড");
                }
            }
        });
        root.addView(timelineCanvas,
                new LinearLayout.LayoutParams(-1, dp(270)));

        gap(8);
        addTimelineTools();

        gap(8);

        Button playSelected = button(
                "▶ নির্বাচিত ক্লিপ Preview", purple, white);
        playSelected.setOnClickListener(v -> {
            TimelineEngine.Clip clip = selectedClip();
            if (clip == null) {
                Toast.makeText(this, "আগে Timeline থেকে ক্লিপ নির্বাচন করুন",
                        Toast.LENGTH_SHORT).show();
            } else {
                playClip(clip);
            }
        });
        root.addView(playSelected);

        gap(8);
        root.addView(text(
                "ক্লিপ: " + countTimelineClips() + "   |   নির্বাচিত: " + (selectedClip() == null ? "নেই" : selectedClip().name),
                12, muted, false));
    }



    private int countTimelineClips() {
        int count = 0;
        for (TimelineEngine.Track track : timelineEngine.tracks) {
            count += track.clips.size();
        }
        return count;
    }

    private TimelineEngine.Clip selectedClip() {
        return timelineEngine.findClip(selectedClipId);
    }

    private void addTimelineTools() {
        TimelineEngine.Clip clip = selectedClip();

        timelineInfo = text(
                clip == null ? "ক্লিপ নির্বাচন করুন"
                : clip.name + "  |  " + (clip.durationMs / 1000) + " সেকেন্ড",
                12, white, true);
        root.addView(timelineInfo);

        long total = Math.max(1, timelineEngine.getDurationMs());
        SeekBar seek = new SeekBar(this);
        timelineSeekBar = seek;
        seek.setMax((int) Math.min(Integer.MAX_VALUE, total));
        seek.setProgress((int) Math.min(playheadMs, total));
        root.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user) {
                    playheadMs = value;
                    if (timelineCanvas != null) timelineCanvas.setPlayheadMs(value);
                    timelineInfo.setText("Playhead: " + (value / 1000) + " সেকেন্ড");
                    TimelineEngine.Clip active = selectedClip();
                    if (player != null && active != null
                            && TimelineEngine.VIDEO.equals(active.type)
                            && value >= active.startMs && value <= active.endMs()) {
                        player.seekTo(Math.max(0L, value - active.startMs));
                    }
                }
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        LinearLayout first = new LinearLayout(this);
        first.setGravity(Gravity.CENTER);
        addTool(first, "Trim বাম", () -> {
            TimelineEngine.Clip c = selectedClip();
            if (c != null && timelineEngine.trimStart(
                    c.id, c.sourceInMs + 1000)) {

                showEditor();
            } else toast("বাম দিক Trim করা যাচ্ছে না");
        });
        addTool(first, "Trim ডান", () -> {
            TimelineEngine.Clip c = selectedClip();
            if (c != null && timelineEngine.trimEnd(
                    c.id, c.durationMs - 1000)) {

                showEditor();
            } else toast("ডান দিক Trim করা যাচ্ছে না");
        });
        root.addView(first);

        LinearLayout second = new LinearLayout(this);
        second.setGravity(Gravity.CENTER);
        addTool(second, "Split", () -> {
            TimelineEngine.Clip c = selectedClip();
            if (c == null) {
                toast("আগে ক্লিপ নির্বাচন করুন");
                return;
            }
            long at = playheadMs;
            if (at <= c.startMs || at >= c.endMs()) {
                toast("Split করতে ক্লিপের ভেতরে Playhead সরান");
                return;
            }
            TimelineEngine.Clip result = timelineEngine.splitClip(c.id, at);
            if (result != null) {

                selectedClipId = result.id;
                playheadMs = at;
                showEditor();
            } else toast("এই অবস্থানে Split করা যাবে না");
        });
        addTool(second, "Delete", () -> {
            TimelineEngine.Clip c = selectedClip();
            if (c == null) return;
            if (!timelineEngine.removeClip(c.id)) {
                toast("ক্লিপ Delete করা যায়নি");
                return;
            }
            selectedClipId = null;
            showEditor();
        });
        root.addView(second);

        LinearLayout third = new LinearLayout(this);
        third.setGravity(Gravity.CENTER);
        addTool(third, "↑ আগে", () -> reorderSelected(-1));
        addTool(third, "↓ পরে", () -> reorderSelected(1));
        addTool(third, "Undo", () -> {
            if (timelineEngine.undo()) {

                selectedClipId = null;
                showEditor();
            } else toast("Undo করার কিছু নেই");
        });
        root.addView(third);
    }

    private void addTool(LinearLayout row, String label, Runnable action) {
        Button b = button(label, panel, white);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, dp(44), 1);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(b, lp);
        b.setOnClickListener(v -> action.run());
    }

    private void reorderSelected(int direction) {
        TimelineEngine.Clip c = selectedClip();
        if (c == null) return;
        TimelineEngine.Track t = timelineEngine.findTrack(c.id);
        if (t == null) return;
        int index = t.clips.indexOf(c);
        int target = index + direction;
        if (target < 0 || target >= t.clips.size()) return;
        String targetId = t.clips.get(target).id;
        if (timelineEngine.reorderClip(c.id, targetId)) {

            showEditor();
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }



    private void playClip(TimelineEngine.Clip clip) {
        if (clip == null) {
            Toast.makeText(this, "ক্লিপ পাওয়া যায়নি",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (TimelineEngine.PHOTO.equals(clip.type)) {
            showPhotoPreview(clip);
            return;
        }

        if (!TimelineEngine.VIDEO.equals(clip.type)) {
            toast("এই ক্লিপের Preview এখনো চালু হয়নি");
            return;
        }

        if (previewImage != null) previewImage.setVisibility(View.GONE);
        if (playerView != null) playerView.setVisibility(View.VISIBLE);

        if (player != null) {
            if (playerView != null) playerView.setPlayer(null);
            player.release();
            player = null;
        }

        if (playerView == null) {
            Toast.makeText(this, "Preview প্রস্তুত নয়",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        MediaItem.ClippingConfiguration clipping =
                new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.sourceInMs)
                        .setEndPositionMs(clip.sourceInMs + clip.durationMs)
                        .build();

        MediaItem mediaItem = new MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(clipping)
                .build();

        player.setMediaItem(mediaItem);
        player.prepare();
        player.play();

        playbackHandler.removeCallbacks(playbackTicker);
        playbackTicker = new Runnable() {
            @Override public void run() {
                if (player == null || !player.isPlaying()) return;
                playheadMs = clip.startMs + player.getCurrentPosition();
                if (timelineCanvas != null) timelineCanvas.setPlayheadMs(playheadMs);
                if (timelineSeekBar != null) {
                    timelineSeekBar.setProgress((int) Math.min(
                            playheadMs, timelineSeekBar.getMax()));
                }
                if (timelineInfo != null) {
                    timelineInfo.setText("Playhead: " + (playheadMs / 1000) + " সেকেন্ড");
                }
                playbackHandler.postDelayed(this, 100);
            }
        };
        playbackHandler.post(playbackTicker);
    }

    private void showPhotoPreview(TimelineEngine.Clip clip) {
        if (previewImage == null || playerView == null) {
            toast("Photo Preview প্রস্তুত নয়");
            return;
        }

        if (playbackTicker != null) {
            playbackHandler.removeCallbacks(playbackTicker);
        }

        if (player != null) {
            playerView.setPlayer(null);
            player.release();
            player = null;
        }

        try {
            Bitmap bitmap;
            if (Build.VERSION.SDK_INT >= 29) {
                bitmap = getContentResolver().loadThumbnail(
                        clip.uri, new Size(dp(720), dp(480)), null);
            } else {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (java.io.InputStream stream =
                        getContentResolver().openInputStream(clip.uri)) {
                    if (stream == null) throw new java.io.IOException("Image unavailable");
                    BitmapFactory.decodeStream(stream, null, bounds);
                }

                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 1;
                while (bounds.outWidth / options.inSampleSize > 1440
                        || bounds.outHeight / options.inSampleSize > 1440) {
                    options.inSampleSize *= 2;
                }

                try (java.io.InputStream stream =
                        getContentResolver().openInputStream(clip.uri)) {
                    if (stream == null) throw new java.io.IOException("Image unavailable");
                    bitmap = BitmapFactory.decodeStream(stream, null, options);
                }
            }

            if (bitmap == null) {
                toast("ছবিটি Preview করা যায়নি");
                return;
            }

            previewImage.setImageBitmap(bitmap);
            playerView.setVisibility(View.GONE);
            previewImage.setVisibility(View.VISIBLE);
            if (timelineInfo != null) {
                timelineInfo.setText(clip.name + "  |  Photo Preview");
            }
        } catch (Exception e) {
            toast("ছবি লোড হয়নি: " + e.getMessage());
        }
    }

    private void playMedia(MediaFile item) {
        if (!item.video) {
            Toast.makeText(this, "ছবির Preview পরবর্তী ধাপে আসবে",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (player != null) {
            if (playerView != null) playerView.setPlayer(null);
            player.release();
            player = null;
        }

        if (playerView == null) {
            Toast.makeText(this, "Preview প্রস্তুত নয়",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(item.uri));
        player.prepare();
        player.play();
    }

    private void page() {
        if (player != null) player.pause();
        if (playerView != null) {
            playerView.setPlayer(null);
            playerView = null;
        }
        previewImage = null;

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(10), dp(10), dp(18));
        root.setBackgroundColor(bg);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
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
        b.setTextSize(12);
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

    private void gap(int height) {
        root.addView(new View(this),
                new LinearLayout.LayoutParams(1, dp(height)));
    }

    private int dp(int n) {
        return (int) (n * getResources().getDisplayMetrics().density + 0.5f);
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
