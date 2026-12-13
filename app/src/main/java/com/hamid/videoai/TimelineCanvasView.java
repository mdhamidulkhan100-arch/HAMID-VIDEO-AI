package com.hamid.videoai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.Locale;

public final class TimelineCanvasView extends View {

    public interface Listener {
        void onClipSelected(TimelineEngine.Clip clip);
        void onPlayheadChanged(long positionMs);
        void onTimelineChanged();
    }

    private final TimelineEngine engine;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d, labelW, rowH, rulerH;
    private final ScaleGestureDetector scale;

    private Listener listener;
    private String selectedId;

    private float pxPerSecond, scrollX, downX, downY;
    private long playhead;

    private int gesture;
    private TimelineEngine.Clip active;

    private long start0, duration0, source0;
    private long previewStart, previewDuration, previewSource;
    private boolean changed;
    private boolean scaling;

    private static final int NONE = 0;
    private static final int SEEK = 1;
    private static final int DRAG = 2;
    private static final int TRIM_LEFT = 3;
    private static final int TRIM_RIGHT = 4;
    private static final int SCROLL = 5;
    private static final int EMPTY = 6;

    public TimelineCanvasView(Context context, TimelineEngine engine) {
        super(context);
        this.engine = engine;

        d = getResources().getDisplayMetrics().density;
        labelW = 82 * d;
        rowH = 68 * d;
        rulerH = 32 * d;
        pxPerSecond = 48 * d;

        scale = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(ScaleGestureDetector detector) {
                        scaling = true;
                        gesture = NONE;
                        active = null;
                        changed = false;
                        return true;
                    }

                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float old = pxPerSecond;
                        float factor = detector.getScaleFactor();

                        pxPerSecond = Math.max(0.0001f * d,
                                Math.min(240 * d, pxPerSecond * factor));

                        float focus = detector.getFocusX() - labelW + scrollX;
                        scrollX = focus * pxPerSecond / old
                                - (detector.getFocusX() - labelW);

                        clampScroll();
                        invalidate();
                        return true;
                    }

                    @Override
                    public void onScaleEnd(ScaleGestureDetector detector) {
                        scaling = false;
                        clampScroll();
                    }
                });

        setMinimumHeight((int) (rulerH + rowH * 4));
        setClickable(true);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setSelectedClip(String id) {
        selectedId = id;
        invalidate();
    }

    public void setPlayheadMs(long ms) {
        playhead = Math.max(0, ms);
        invalidate();
    }

    public long getPlayheadMs() {
        return playhead;
    }

    public void zoomIn() {
        setZoom(pxPerSecond * 1.25f, getWidth() / 2f);
    }

    public void zoomOut() {
        setZoom(pxPerSecond / 1.25f, getWidth() / 2f);
    }

    public void zoomToFit() {
        float available = Math.max(1, getWidth() - labelW - 16 * d);
        long duration = Math.max(1000, engine.getDurationMs());

        float seconds = duration / 1000f;
        float target = available / Math.max(1, seconds);

        pxPerSecond = Math.max(0.0001f * d,
                Math.min(240 * d, target));

        scrollX = 0;
        clampScroll();
        invalidate();
    }

    private void setZoom(float value, float focusX) {
        float old = pxPerSecond;
        pxPerSecond = Math.max(0.0001f * d,
                Math.min(240 * d, value));

        float timeAtFocus = focusX - labelW + scrollX;
        scrollX = timeAtFocus * pxPerSecond / old
                - (focusX - labelW);

        clampScroll();
        invalidate();
    }

    private float xAt(long ms) {
        return labelW + ms / 1000f * pxPerSecond - scrollX;
    }

    private long msAt(float x) {
        double value = (x - labelW + scrollX)
                / pxPerSecond * 1000.0;

        if (value <= 0) return 0;
        if (value >= Long.MAX_VALUE) return Long.MAX_VALUE;
        return (long) value;
    }

    private void clampScroll() {
        long duration = Math.max(engine.getDurationMs(), 30000);
        float contentWidth = labelW
                + duration / 1000f * pxPerSecond + 80 * d;

        float maxScroll = Math.max(0, contentWidth - getWidth());
        scrollX = Math.max(0, Math.min(scrollX, maxScroll));
    }

    private String time(long ms) {
        long seconds = ms / 1000;
        if (seconds >= 3600) {
            return String.format(Locale.US, "%d:%02d:%02d",
                    seconds / 3600, (seconds % 3600) / 60,
                    seconds % 60);
        }
        return String.format(Locale.US, "%d:%02d",
                seconds / 60, seconds % 60);
    }

    private long clipStart(TimelineEngine.Clip clip) {
        return clip == active ? previewStart : clip.startMs;
    }

    private long clipDuration(TimelineEngine.Clip clip) {
        return clip == active ? previewDuration : clip.durationMs;
    }

    private long clipEnd(TimelineEngine.Clip clip) {
        long start = clipStart(clip);
        long duration = clipDuration(clip);
        return start > Long.MAX_VALUE - duration
                ? Long.MAX_VALUE : start + duration;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(0xFF101522);

        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(10 * d);
        p.setStyle(Paint.Style.FILL);

        canvas.drawRect(0, 0, getWidth(), rulerH,
                fill(0xFF202B40));

        long end = Math.max(engine.getDurationMs(), 30000);
        long step = pxPerSecond < 0.5f * d ? 3600
                : pxPerSecond < 2 * d ? 600
                : pxPerSecond < 6 * d ? 60
                : pxPerSecond < 24 * d ? 5
                : pxPerSecond < 55 * d ? 2 : 1;

        for (long seconds = 0;
             seconds <= end / 1000 + 10;
             seconds += step) {

            float x = xAt(seconds * 1000);
            if (x < labelW || x > getWidth()) continue;

            canvas.drawLine(x, rulerH, x, getHeight(),
                    stroke(0xFF344159, 1 * d));

            p.setColor(0xFFE0E7F2);
            canvas.drawText(time(seconds * 1000),
                    x + 3 * d, 19 * d, p);
        }

        String[] types = {
                TimelineEngine.VIDEO,
                TimelineEngine.PHOTO,
                TimelineEngine.AUDIO,
                TimelineEngine.TEXT
        };

        String[] labels = {
                "VIDEO", "OVERLAY", "AUDIO", "TEXT"
        };

        int[] colors = {
                0xFF7956D8,
                0xFF218E80,
                0xFFB47A35,
                0xFF367DB5
        };

        for (int i = 0; i < 4; i++) {
            float top = rulerH + i * rowH;

            canvas.drawRect(0, top, getWidth(),
                    top + rowH - 2 * d,
                    fill(i % 2 == 0
                            ? 0xFF182235 : 0xFF1D293D));

            canvas.drawRect(0, top, labelW - 3 * d,
                    top + rowH - 2 * d,
                    fill(0xFF29364D));

            p.setColor(0xFFFFFFFF);
            p.setTextSize(10 * d);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText(labels[i],
                    8 * d, top + 38 * d, p);

            TimelineEngine.Track track = engine.getTrack(types[i]);
            if (track == null) continue;

            for (TimelineEngine.Clip clip : track.clips) {
                long start = clipStart(clip);
                long finish = clipEnd(clip);

                float left = xAt(start);
                float right = xAt(finish);

                if (right < labelW || left > getWidth()) continue;

                RectF rect = new RectF(
                        Math.max(labelW, left),
                        top + 7 * d,
                        Math.max(left + 12 * d, right),
                        top + rowH - 8 * d
                );

                boolean selectedClip = clip.id.equals(selectedId);

                canvas.drawRoundRect(rect, 7 * d, 7 * d,
                        fill(selectedClip
                                ? 0xFFFF9844 : colors[i]));

                p.setColor(0xFFFFFFFF);
                p.setTextSize(10 * d);
                p.setTypeface(Typeface.DEFAULT);

                canvas.save();
                canvas.clipRect(rect.left + 5 * d,
                        rect.top, rect.right - 5 * d, rect.bottom);

                canvas.drawText(
                        clip.name == null ? labels[i] : clip.name,
                        rect.left + 8 * d,
                        rect.centerY() + 4 * d, p);

                canvas.restore();

                if (selectedClip) {
                    canvas.drawRoundRect(
                            new RectF(rect.left, rect.top,
                                    rect.left + 5 * d, rect.bottom),
                            2 * d, 2 * d, fill(0xFFFFFFFF));

                    canvas.drawRoundRect(
                            new RectF(rect.right - 5 * d, rect.top,
                                    rect.right, rect.bottom),
                            2 * d, 2 * d, fill(0xFFFFFFFF));
                }
            }
        }

        float playX = xAt(playhead);

        canvas.drawLine(playX, 0, playX, getHeight(),
                stroke(0xFFFF4D68, 2 * d));

        canvas.drawCircle(playX, rulerH - 1 * d,
                5 * d, fill(0xFFFF4D68));
    }

    private Paint fill(int color) {
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    private Paint stroke(int color, float width) {
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        return p;
    }

    private TimelineEngine.Clip hit(float x, float y) {
        int row = (int) ((y - rulerH) / rowH);
        if (row < 0 || row > 3) return null;

        String[] types = {
                TimelineEngine.VIDEO,
                TimelineEngine.PHOTO,
                TimelineEngine.AUDIO,
                TimelineEngine.TEXT
        };

        TimelineEngine.Track track = engine.getTrack(types[row]);
        if (track == null) return null;

        for (int i = track.clips.size() - 1; i >= 0; i--) {
            TimelineEngine.Clip clip = track.clips.get(i);

            if (x >= xAt(clipStart(clip))
                    && x <= xAt(clipEnd(clip))) {
                return clip;
            }
        }

        return null;
    }

    private void updatePreview(float x) {
        if (active == null) return;

        long delta = (long) ((x - downX)
                / pxPerSecond * 1000);

        if (gesture == DRAG) {
            previewStart = Math.max(0, start0 + delta);
            changed = previewStart != start0;
        }

        if (gesture == TRIM_LEFT) {
            long sourceEnd = source0 + duration0;
            long newSource = Math.max(0,
                    Math.min(sourceEnd - 1, source0 + delta));

            previewSource = newSource;
            previewDuration = sourceEnd - newSource;

            if (!TimelineEngine.VIDEO.equals(active.type)) {
                previewStart = Math.max(0,
                        start0 + (newSource - source0));
            }

            changed = previewSource != source0;
        }

        if (gesture == TRIM_RIGHT) {
            long sourceEnd = source0 + duration0;
            long newEnd;

            if (delta > 0 && sourceEnd > Long.MAX_VALUE - delta) {
                newEnd = active.mediaDurationMs;
            } else {
                newEnd = sourceEnd + delta;
            }

            newEnd = Math.max(source0 + 1,
                    Math.min(active.mediaDurationMs, newEnd));

            previewSource = source0;
            previewDuration = newEnd - source0;
            changed = previewDuration != duration0;
        }

        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scale.onTouchEvent(event);

        if (event.getPointerCount() > 1 || scaling) {
            return true;
        }

        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {

            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                changed = false;
                active = null;

                if (x < labelW || y < rulerH) {
                    gesture = SEEK;
                    playhead = msAt(x);
                    notifyPlayhead();
                } else {
                    active = hit(x, y);

                    if (active == null) {
                        gesture = EMPTY;
                    } else {
                        selectedId = active.id;

                        start0 = active.startMs;
                        duration0 = active.durationMs;
                        source0 = active.sourceInMs;

                        previewStart = start0;
                        previewDuration = duration0;
                        previewSource = source0;

                        float left = xAt(start0);
                        float right = xAt(start0 + duration0);
                        float edge = 15 * d;

                        gesture = Math.abs(x - left) <= edge
                                ? TRIM_LEFT
                                : Math.abs(x - right) <= edge
                                ? TRIM_RIGHT : DRAG;

                        if (listener != null) {
                            listener.onClipSelected(active);
                        }
                    }
                }

                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }

                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (gesture == SEEK) {
                    playhead = msAt(x);
                    notifyPlayhead();

                } else if (gesture == EMPTY) {
                    float dx = x - downX;
                    float touchSlop = ViewConfiguration.get(getContext())
                            .getScaledTouchSlop();

                    if (Math.abs(dx) > touchSlop) {
                        gesture = SCROLL;
                        scrollX -= dx;
                        downX = x;
                        clampScroll();
                    } else {
                        playhead = msAt(x);
                        notifyPlayhead();
                    }

                } else if (gesture == SCROLL) {
                    scrollX -= (x - downX);
                    downX = x;
                    clampScroll();

                } else if (active != null) {
                    updatePreview(x);
                }

                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
                if (active != null && changed) {
                    boolean committed = engine.updateClipGeometry(
                            active.id,
                            previewStart,
                            previewDuration,
                            previewSource);

                    if (committed) {
                        TimelineEngine.Clip updated =
                                engine.findClip(active.id);

                        if (updated != null && listener != null) {
                            listener.onClipSelected(updated);
                        }

                        if (listener != null) {
                            listener.onTimelineChanged();
                        }
                    }
                }

                if (gesture == SEEK || gesture == EMPTY) {
                    playhead = msAt(x);
                    notifyPlayhead();
                }

                finishGesture();
                performClick();
                return true;

            case MotionEvent.ACTION_CANCEL:
                // Preview was local. Engine has not been changed.
                finishGesture();
                return true;

            default:
                return true;
        }
    }

    private void notifyPlayhead() {
        if (listener != null) {
            listener.onPlayheadChanged(playhead);
        }
        invalidate();
    }

    private void finishGesture() {
        gesture = NONE;
        active = null;
        changed = false;

        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }

        clampScroll();
        invalidate();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
