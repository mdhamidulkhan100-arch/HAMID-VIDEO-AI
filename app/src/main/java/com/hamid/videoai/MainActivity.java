package com.hamid.videoai;

import android.media.MediaMetadataRetriever;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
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
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.util.LruCache;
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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.net.HttpURLConnection;
import java.net.URL;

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

    private final ExecutorService galleryExecutor =
            Executors.newSingleThreadExecutor();
    private final ExecutorService mediaInfoExecutor =
            Executors.newSingleThreadExecutor();
    private boolean isAddingSelected = false;

    private final ThreadPoolExecutor thumbnailExecutor =
            new ThreadPoolExecutor(2, 2, 30L, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<Runnable>(48),
                    new ThreadPoolExecutor.DiscardOldestPolicy());

    private final LruCache<String, Bitmap> thumbnailCache =
            new LruCache<String, Bitmap>(
                    (int) Math.max(1024L * 1024L,
                            Runtime.getRuntime().maxMemory() / 10L)) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value == null ? 0 : value.getByteCount();
                }
            };

    private Future<?> galleryTask;
    private int galleryRequestId = 0;
    private int shownMediaCount = 18;
    private static final int GALLERY_PAGE_SIZE = 60;

    private int imageOffset = 0, videoOffset = 0;
    private boolean imageHasMore = false, videoHasMore = false;
    private boolean isLoadingMore = false;

    private LinearLayout root, grid;
    private TextView countText;
    private String filter = "all";
    private ExoPlayer player;
    private PlayerView playerView;
    private ImageView previewImage;
    private TextView jarvisStatus;
    private com.hamid.videoai.nexus.NexusMusicEngine nexusMusic;
    private boolean nexusMusicEnabled = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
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
        showHome();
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

    private void showHome() {
        page();

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = text("HAMID VIDEO AI", 22, white, true);
        header.addView(title, new LinearLayout.LayoutParams(
                0, dp(55), 1));

        TextView version = text("VIDEO EDITOR", 10, purple, true);
        header.addView(version);
        root.addView(header);

        gap(18);

        root.addView(text("তোমার ভিডিও এডিটিং স্টুডিও", 21, white, true));
        root.addView(text("ভিডিও ও ছবি দিয়ে নতুন প্রজেক্ট তৈরি করো",
                13, muted, false));

        gap(20);

        Button newProject = button("＋  New Project", purple, white);
        newProject.setTextSize(17);
        newProject.setOnClickListener(v -> showGallery());
        root.addView(newProject, new LinearLayout.LayoutParams(
                -1, dp(58)));

        gap(22);

        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(dp(16), dp(25), dp(16), dp(25));
        preview.setBackground(round(panel, 14));

        TextView icon = text("▶", 38, purple, true);
        icon.setGravity(Gravity.CENTER);
        preview.addView(icon);

        TextView previewTitle = text("তোমার প্রজেক্ট এখানে শুরু হবে",
                16, white, true);
        previewTitle.setGravity(Gravity.CENTER);
        preview.addView(previewTitle);

        TextView previewInfo = text(
                "New Project চাপ দিয়ে Gallery থেকে ভিডিও বা ছবি নির্বাচন করো।",
                12, muted, false);
        previewInfo.setGravity(Gravity.CENTER);
        preview.addView(previewInfo);

        root.addView(preview, new LinearLayout.LayoutParams(
                -1, dp(190)));


        gap(18);

        LinearLayout jarvisCard = new LinearLayout(this);
        jarvisCard.setOrientation(LinearLayout.VERTICAL);
        jarvisCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        jarvisCard.setBackground(round(panel, 14));

        jarvisCard.addView(text("✦  JARVIS AI ASSISTANT", 17, white, true));
        jarvisCard.addView(text("তোমার ফোনের Local AI সহকারী", 12, muted, false));

        jarvisStatus = text("সার্ভারের অবস্থা পরীক্ষা হচ্ছে...", 12, muted, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(10);
        jarvisCard.addView(jarvisStatus, sp);

        Button startAi = button("▶  Start Local AI", purple, white);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(50));
        bp.topMargin = dp(12);
        jarvisCard.addView(startAi, bp);
        startAi.setOnClickListener(v -> startLocalAiServer());

        Button nexusBridge = button("LINK TERMUX • NEXUS", purple, white);
        LinearLayout.LayoutParams nexusParams =
            new LinearLayout.LayoutParams(-1, dp(50));
        nexusParams.topMargin = dp(10);
        jarvisCard.addView(nexusBridge, nexusParams);

        nexusBridge.setOnClickListener(v ->
            com.hamid.videoai.nexus.TermuxBridge.testConnection(this)
        );

        root.addView(jarvisCard, new LinearLayout.LayoutParams(-1, -2));
        checkLocalAiStatus();

        gap(14);
        Button musicButton = button("♫  NEXUS MUSIC PLAYER",
                Color.rgb(105, 75, 160), white);
        root.addView(musicButton, new LinearLayout.LayoutParams(-1, dp(54)));
        musicButton.setOnClickListener(v -> showNexusMusic());

        gap(18);
        root.addView(text("EDIT • CREATE • EXPORT", 11, muted, true));
    }



    private void showNexusMusic() {
        page();

        TextView back = text("‹  BACK TO HOME", 14, muted, true);
        back.setPadding(dp(4), dp(10), dp(4), dp(10));
        back.setOnClickListener(v -> {
            if (nexusMusic != null) nexusMusic.stop();
            nexusMusicEnabled = false;
            showHome();
        });
        root.addView(back);

        gap(16);

        TextView heading = text("NEXUS", 30, white, true);
        heading.setGravity(Gravity.CENTER);
        root.addView(heading);

        TextView subtitle = text("CINEMATIC AI MUSIC EXPERIENCE",
                11, Color.rgb(220, 180, 105), true);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle);

        gap(20);

        LinearLayout playerCard = new LinearLayout(this);
        playerCard.setOrientation(LinearLayout.VERTICAL);
        playerCard.setGravity(Gravity.CENTER);
        playerCard.setPadding(dp(18), dp(24), dp(18), dp(24));

        GradientDrawable musicBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(37, 35, 75),
                        Color.rgb(18, 24, 43),
                        Color.rgb(45, 31, 67)});
        musicBg.setCornerRadius(dp(20));
        playerCard.setBackground(musicBg);

        TextView symbol = text("♫", 58,
                Color.rgb(224, 184, 112), true);
        symbol.setGravity(Gravity.CENTER);
        playerCard.addView(symbol);

        TextView trackName = text("NEXUS • AMBIENT", 17, white, true);
        trackName.setGravity(Gravity.CENTER);
        playerCard.addView(trackName);

        TextView trackInfo = text("Original synthesized soundscape",
                11, muted, false);
        trackInfo.setGravity(Gravity.CENTER);
        playerCard.addView(trackInfo);

        root.addView(playerCard, new LinearLayout.LayoutParams(-1, dp(190)));

        gap(16);

        TextView status = text(
                nexusMusicEnabled ? "♫  MUSIC PLAYING" : "◉  MUSIC PAUSED",
                13, Color.rgb(220, 180, 105), true);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        gap(8);

        Button toggle = button(
                nexusMusicEnabled ? "Ⅱ  TURN MUSIC OFF" : "▶  TURN MUSIC ON",
                purple, white);
        root.addView(toggle, new LinearLayout.LayoutParams(-1, dp(52)));

        toggle.setOnClickListener(v -> {
            if (nexusMusic == null) {
                nexusMusic = new com.hamid.videoai.nexus.NexusMusicEngine();
            }

            if (nexusMusicEnabled) {
                nexusMusic.stop();
                nexusMusicEnabled = false;
            } else {
                nexusMusic.start();
                nexusMusicEnabled = nexusMusic.isPlaying();
            }
            showNexusMusic();
        });

        gap(18);
        root.addView(text("MASTER VOLUME", 12,
                Color.rgb(220, 184, 120), true));

        SeekBar volume = new SeekBar(this);
        volume.setMax(100);
        volume.setProgress(35);
        root.addView(volume);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (nexusMusic != null) nexusMusic.setVolume(value / 100f);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        gap(12);
        root.addView(text("SOUND TONE CONTROL", 12,
                Color.rgb(220, 184, 120), true));

        root.addView(text("BASS", 11, muted, false));
        SeekBar bass = new SeekBar(this);
        bass.setMax(100);
        bass.setProgress(65);
        root.addView(bass);
        bass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (nexusMusic != null) nexusMusic.setBass(value / 100f);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        root.addView(text("TREBLE", 11, muted, false));
        SeekBar treble = new SeekBar(this);
        treble.setMax(100);
        treble.setProgress(35);
        root.addView(treble);
        treble.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (nexusMusic != null) nexusMusic.setTreble(value / 100f);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        gap(18);
        root.addView(text("AI SOUND STATES", 13,
                Color.rgb(220, 184, 120), true));

        String[] states = {
                "✦  AI STARTUP",
                "◉  LISTENING",
                "◇  THINKING",
                "⚙  PROCESSING",
                "✓  SUCCESS"
        };

        int[] stateIds = {1, 2, 3, 4, 5};

        for (int i = 0; i < states.length; i++) {
            final int stateId = stateIds[i];
            Button stateButton = button(states[i],
                    Color.rgb(48, 43, 76), white);
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(-1, dp(46));
            params.topMargin = dp(7);
            root.addView(stateButton, params);

            stateButton.setOnClickListener(v -> {
                if (nexusMusic == null) {
                    nexusMusic = new com.hamid.videoai.nexus.NexusMusicEngine();
                }
                if (!nexusMusic.isPlaying()) {
                    nexusMusic.start();
                    nexusMusicEnabled = nexusMusic.isPlaying();
                }
                if (nexusMusicEnabled) nexusMusic.playState(stateId);
                showNexusMusic();
            });
        }

        gap(18);
        TextView note = text(
                "Music player screen • Original synthesized audio • "
                + "Bass and Treble controls",
                10, muted, false);
        note.setGravity(Gravity.CENTER);
        root.addView(note);
    }

    private void startLocalAiServer() {
        if (jarvisStatus == null) return;
        jarvisStatus.setText("Termux-এ Local AI চালু হচ্ছে...");

        try {
            Intent intent = new Intent();
            intent.setClassName("com.termux",
                    "com.termux.app.RunCommandService");
            intent.setAction("com.termux.RUN_COMMAND");
            intent.putExtra("com.termux.RUN_COMMAND_PATH",
                    "/data/data/com.termux/files/home/.termux/hamid-video-ai-server.sh");
            intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",
                    new String[]{});
            intent.putExtra("com.termux.RUN_COMMAND_WORKDIR",
                    "/data/data/com.termux/files/home");
            intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
            startService(intent);

            jarvisStatus.setText("সার্ভার চালুর অনুরোধ পাঠানো হয়েছে...");

            new Thread(() -> {
                for (int i = 0; i < 20; i++) {
                    try { Thread.sleep(1500); }
                    catch (InterruptedException e) { return; }

                    if (isLocalAiOnline()) {
                        mainHandler.post(() -> {
                            if (jarvisStatus != null)
                                jarvisStatus.setText("● Local AI Connected");
                        });
                        return;
                    }
                }
                mainHandler.post(() -> {
                    if (jarvisStatus != null)
                        jarvisStatus.setText(
                                "সার্ভার পাওয়া যায়নি। Termux log পরীক্ষা করুন।");
                });
            }).start();

        } catch (Exception e) {
            jarvisStatus.setText("Termux error: " + e.getMessage());
        }
    }

    private boolean isLocalAiOnline() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection)
                    new URL("http://127.0.0.1:8080/health").openConnection();
            c.setConnectTimeout(1800);
            c.setReadTimeout(1800);
            return c.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void checkLocalAiStatus() {
        new Thread(() -> {
            boolean online = isLocalAiOnline();
            mainHandler.post(() -> {
                if (jarvisStatus != null)
                    jarvisStatus.setText(online
                            ? "● Local AI Connected"
                            : "○ Local AI বন্ধ আছে। Start Local AI চাপুন।");
            });
        }).start();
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
        refresh.setOnClickListener(v -> checkPermission());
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
        final int requestId = ++galleryRequestId;

        if (galleryTask != null) {
            galleryTask.cancel(true);
            galleryTask = null;
        }

        media.clear();
        shownMediaCount = 18;
        imageOffset = 0;
        videoOffset = 0;
        imageHasMore = false;
        videoHasMore = false;
        isLoadingMore = false;
        renderGrid();

        boolean imageAllowed =
                hasPermission(Manifest.permission.READ_MEDIA_IMAGES);
        boolean videoAllowed =
                hasPermission(Manifest.permission.READ_MEDIA_VIDEO);
        boolean selectedAllowed = Build.VERSION.SDK_INT >= 34 &&
                hasPermission(
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        boolean oldAllowed = Build.VERSION.SDK_INT < 33 &&
                hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE);

        final boolean readImages =
                oldAllowed || imageAllowed || selectedAllowed;
        final boolean readVideos =
                oldAllowed || videoAllowed || selectedAllowed;

        if (!readImages && !readVideos) {
            if (countText != null) {
                countText.setText("Gallery Permission অনুমোদন করো।");
            }
            return;
        }

        isLoadingMore = true;
        if (countText != null) countText.setText("গ্যালারি লোড হচ্ছে...");

        galleryTask = galleryExecutor.submit(() -> {
            ArrayList<MediaFile> found = new ArrayList<>();
            int[] counts = {-1, -1};

            if (readImages && !Thread.currentThread().isInterrupted()) {
                counts[0] = readMediaPage(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        false, 0, found);
            } else {
                counts[0] = 0;
            }

            if (readVideos && !Thread.currentThread().isInterrupted()) {
                counts[1] = readMediaPage(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        true, 0, found);
            } else {
                counts[1] = 0;
            }

            if (Thread.currentThread().isInterrupted()) return;

            Collections.sort(found, (a, b) ->
                    Long.compare(b.date, a.date));

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()
                        || requestId != galleryRequestId || grid == null) {
                    return;
                }

                media.clear();
                media.addAll(found);

                imageOffset = counts[0] >= 0 ? counts[0] : 0;
                videoOffset = counts[1] >= 0 ? counts[1] : 0;

                // Keep failed collections retryable.
                imageHasMore = readImages &&
                        (counts[0] < 0 || counts[0] == GALLERY_PAGE_SIZE);
                videoHasMore = readVideos &&
                        (counts[1] < 0 || counts[1] == GALLERY_PAGE_SIZE);

                isLoadingMore = false;

                if (counts[0] < 0 || counts[1] < 0) {
                    Toast.makeText(this,
                            "কিছু মিডিয়া লোড হয়নি। আরও দেখুন চাপ দিয়ে আবার চেষ্টা করো।",
                            Toast.LENGTH_LONG).show();
                }

                renderGrid();
            });
        });
    }

    private void loadMoreGallery() {
        if (isLoadingMore || (!imageHasMore && !videoHasMore)) return;

        isLoadingMore = true;
        if (countText != null) {
            countText.setText("আরও মিডিয়া লোড হচ্ছে...");
        }
        renderGrid();

        final int requestId = galleryRequestId;
        final int nextImageOffset = imageOffset;
        final int nextVideoOffset = videoOffset;
        final boolean loadImages = imageHasMore;
        final boolean loadVideos = videoHasMore;

        // Existing media snapshot: sorting happens off the UI thread.
        final ArrayList<MediaFile> merged = new ArrayList<>(media);

        galleryTask = galleryExecutor.submit(() -> {
            ArrayList<MediaFile> found = new ArrayList<>();
            int[] counts = {-1, -1};

            if (loadImages && !Thread.currentThread().isInterrupted()) {
                counts[0] = readMediaPage(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        false, nextImageOffset, found);
            }

            if (loadVideos && !Thread.currentThread().isInterrupted()) {
                counts[1] = readMediaPage(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        true, nextVideoOffset, found);
            }

            if (Thread.currentThread().isInterrupted()) return;

            merged.addAll(found);
            Collections.sort(merged, (a, b) ->
                    Long.compare(b.date, a.date));

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()
                        || requestId != galleryRequestId || grid == null) {
                    return;
                }

                media.clear();
                media.addAll(merged);

                if (counts[0] >= 0) {
                    imageOffset += counts[0];
                    imageHasMore = counts[0] == GALLERY_PAGE_SIZE;
                } else {
                    imageHasMore = loadImages;
                }

                if (counts[1] >= 0) {
                    videoOffset += counts[1];
                    videoHasMore = counts[1] == GALLERY_PAGE_SIZE;
                } else {
                    videoHasMore = loadVideos;
                }

                isLoadingMore = false;

                if ((loadImages && counts[0] < 0) ||
                        (loadVideos && counts[1] < 0)) {
                    Toast.makeText(this,
                            "কিছু মিডিয়া লোড হয়নি। আবার চেষ্টা করো।",
                            Toast.LENGTH_SHORT).show();
                }

                renderGrid();
            });
        });
    }

    private int readMediaPage(Uri collection, boolean isVideo,
            int offset, ArrayList<MediaFile> destination) {
        String[] projection = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED
        };

        Cursor cursor = null;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                Bundle args = new Bundle();
                args.putInt(
                        android.content.ContentResolver.QUERY_ARG_LIMIT,
                        GALLERY_PAGE_SIZE);
                args.putInt(
                        android.content.ContentResolver.QUERY_ARG_OFFSET,
                        offset);
                args.putString(
                        android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                        MediaStore.MediaColumns.DATE_ADDED
                                + " DESC, " + MediaStore.MediaColumns._ID + " DESC");

                cursor = getContentResolver().query(
                        collection, projection, args, null);
            } else {
                cursor = getContentResolver().query(
                        collection, projection, null, null,
                        MediaStore.MediaColumns.DATE_ADDED
                                + " DESC, " + MediaStore.MediaColumns._ID + " DESC");
            }

            if (cursor == null) return -1;

            int idCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns._ID);
            int nameCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.DISPLAY_NAME);
            int dateCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns.DATE_ADDED);

            if (Build.VERSION.SDK_INT < 26) {
                int skipped = 0;
                while (skipped < offset
                        && !Thread.currentThread().isInterrupted()
                        && cursor.moveToNext()) {
                    skipped++;
                }
                if (skipped < offset) return 0;
            }

            int loaded = 0;
            while (loaded < GALLERY_PAGE_SIZE
                    && !Thread.currentThread().isInterrupted()
                    && cursor.moveToNext()) {
                long id = cursor.getLong(idCol);
                String name = cursor.getString(nameCol);
                long date = cursor.getLong(dateCol);

                Uri uri = ContentUris.withAppendedId(collection, id);
                destination.add(new MediaFile(uri, name, isVideo, date));
                loaded++;
            }
            return loaded;
        } catch (Exception ignored) {
            return -1;
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                    // Ignore provider cleanup errors.
                }
            }
        }
    }

    private boolean hasPermission(String permission) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED;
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
        int displayCount = Math.min(visible.size(), shownMediaCount);
        LinearLayout row = null;

        for (int i = 0; i < displayCount; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setGravity(Gravity.TOP);
                grid.addView(row);
            }

            MediaFile item = visible.get(i);
            row.addView(mediaTile(item),
                    new LinearLayout.LayoutParams(0, dp(122), 1));
        }

        int remainder = displayCount % columns;
        if (row != null && remainder != 0) {
            for (int i = remainder; i < columns; i++) {
                row.addView(new View(this),
                        new LinearLayout.LayoutParams(0, dp(122), 1));
            }
        }

        if (displayCount < visible.size()
                || imageHasMore || videoHasMore || isLoadingMore) {
            String moreLabel = isLoadingMore
                    ? "লোড হচ্ছে..."
                    : (displayCount < visible.size()
                    ? "আরও দেখুন (" + (visible.size() - displayCount) + ")"
                    : "আরও মিডিয়া লোড করো");

            Button more = button(moreLabel, panel, white);
            more.setEnabled(!isLoadingMore);
            more.setOnClickListener(v -> {
                if (displayCount < visible.size()) {
                    shownMediaCount = Math.min(
                            visible.size(), shownMediaCount + 18);
                    renderGrid();
                } else {
                    loadMoreGallery();
                }
            });
            grid.addView(more);
        }

        if (countText != null) {
            countText.setText("নির্বাচিত: " + selected.size()
                    + " টি | মিডিয়া: " + media.size());
        }
    }

    private View mediaTile(MediaFile item) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(round(panel, 9));
        tile.setClipToOutline(true);

        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(Color.DKGRAY);

        final String key = item.uri.toString();
        image.setTag(key);
        tile.addView(image, new FrameLayout.LayoutParams(-1, -1));

        Bitmap cached = thumbnailCache.get(key);
        if (cached != null && !cached.isRecycled()) {
            image.setImageBitmap(cached);
        } else {
            try {
                thumbnailExecutor.execute(() -> {
                    try {
                        Bitmap bitmap;
                        if (Build.VERSION.SDK_INT >= 29) {
                            bitmap = getContentResolver().loadThumbnail(
                                    item.uri, new Size(120, 120), null);
                        } else {
                            long id = ContentUris.parseId(item.uri);
                            if (item.video) {
                                bitmap = MediaStore.Video.Thumbnails.getThumbnail(
                                        getContentResolver(), id,
                                        MediaStore.Video.Thumbnails.MINI_KIND,
                                        null);
                            } else {
                                bitmap = MediaStore.Images.Thumbnails.getThumbnail(
                                        getContentResolver(), id,
                                        MediaStore.Images.Thumbnails.MINI_KIND,
                                        null);
                            }
                        }

                        if (bitmap != null && !bitmap.isRecycled()) {
                            thumbnailCache.put(key, bitmap);
                            image.post(() -> {
                                if (key.equals(image.getTag())
                                        && !isFinishing() && !isDestroyed()
                                        && !bitmap.isRecycled()) {
                                    image.setImageBitmap(bitmap);
                                }
                            });
                        }
                    } catch (Exception ignored) {
                        // Keep placeholder when thumbnail is unavailable.
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Never block the UI when thumbnail queue is full.
            }
        }

        TextView type = text(item.video ? "▶ VIDEO" : "PHOTO",
                10, white, true);
        type.setPadding(dp(5), dp(3), dp(5), dp(3));
        type.setBackground(round(Color.rgb(0, 0, 0), 5));
        FrameLayout.LayoutParams typeParams =
                new FrameLayout.LayoutParams(-2, -2,
                        Gravity.BOTTOM | Gravity.LEFT);
        tile.addView(type, typeParams);

        TextView check = text(selected.contains(key) ? "✓" : "＋",
                18, white, true);
        check.setGravity(Gravity.CENTER);
        check.setBackground(round(selected.contains(key)
                ? purple : Color.rgb(50, 55, 70), 30));
        FrameLayout.LayoutParams checkParams =
                new FrameLayout.LayoutParams(dp(32), dp(32),
                        Gravity.TOP | Gravity.RIGHT);
        checkParams.setMargins(dp(4), dp(4), dp(4), dp(4));
        tile.addView(check, checkParams);

        tile.setOnClickListener(v -> {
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
        if (isAddingSelected) return;

        final ArrayList<MediaFile> chosen = new ArrayList<>();
        for (MediaFile item : media) {
            if (selected.contains(item.uri.toString())) {
                chosen.add(item);
            }
        }

        if (chosen.isEmpty()) {
            Toast.makeText(this, "নতুন মিডিয়া নির্বাচন করো",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final ArrayList<MediaFile> candidates = new ArrayList<>();
        for (MediaFile item : chosen) {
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
            if (!exists) candidates.add(item);
        }

        if (candidates.isEmpty()) {
            selected.clear();
            Toast.makeText(this, "নতুন মিডিয়া নির্বাচন করো",
                    Toast.LENGTH_SHORT).show();
            renderGrid();
            return;
        }

        isAddingSelected = true;
        Toast.makeText(this, "মিডিয়া প্রস্তুত হচ্ছে...",
                Toast.LENGTH_SHORT).show();

        mediaInfoExecutor.execute(() -> {
            ArrayList<Long> durations = new ArrayList<>();
            for (MediaFile item : candidates) {
                durations.add(item.video
                        ? getVideoDurationMs(item.uri) : Long.MAX_VALUE);
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;

                int added = 0;
                int durationFailed = 0;
                for (int i = 0; i < candidates.size(); i++) {
                    MediaFile item = candidates.get(i);
                    long mediaDuration = durations.get(i);

                    if (item.video && mediaDuration <= 0) {
                        durationFailed++;
                        continue;
                    }

                    String type = item.video
                            ? TimelineEngine.VIDEO : TimelineEngine.PHOTO;
                    long duration = item.video ? mediaDuration : 5000L;

                    TimelineEngine.Clip clip = new TimelineEngine.Clip(
                            item.uri.toString(), type, item.name,
                            item.uri, timelineEngine.getTrackDurationMs(type),
                            duration,
                            item.video ? mediaDuration : Long.MAX_VALUE);

                    if (timelineEngine.addClip(type, clip)) {
                        selectedClipId = clip.id;
                        added++;
                    }
                }

                selected.clear();
                isAddingSelected = false;

                if (added > 0) {
                    String message = added
                            + " টি মিডিয়া Timeline-এ যোগ হয়েছে";
                    if (durationFailed > 0) {
                        message += "। " + durationFailed
                                + " টি ভিডিওর Duration পড়া যায়নি";
                    }
                    Toast.makeText(this, message,
                            Toast.LENGTH_LONG).show();
                    showEditor();
                } else {
                    String message = durationFailed > 0
                            ? "ভিডিওর আসল Duration পড়া যায়নি। আবার চেষ্টা করো।"
                            : "মিডিয়া যোগ করা যায়নি";
                    Toast.makeText(this, message,
                            Toast.LENGTH_LONG).show();
                    renderGrid();
                }
            });
        });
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
        root.addView(third);

        LinearLayout fourth = new LinearLayout(this);
        fourth.setGravity(Gravity.CENTER);
        addTool(fourth, "↶ Undo", () -> {
            if (timelineEngine.undo()) {
                selectedClipId = null;
                showEditor();
            } else toast("Undo করার কিছু নেই");
        });
        addTool(fourth, "↷ Redo", () -> {
            if (timelineEngine.redo()) {
                selectedClipId = null;
                showEditor();
            } else toast("Redo করার কিছু নেই");
        });
        root.addView(fourth);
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
        grid = null;
        countText = null;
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
        galleryRequestId++;
        if (galleryTask != null) {
            galleryTask.cancel(true);
            galleryTask = null;
        }
        galleryExecutor.shutdownNow();
        mediaInfoExecutor.shutdownNow();
        thumbnailExecutor.shutdownNow();
        thumbnailCache.evictAll();

        if (player != null) {
            player.release();
            player = null;
        }

        if (nexusMusic != null) {
            nexusMusic.stop();
            nexusMusic = null;
        }

        super.onDestroy();
    }
}
