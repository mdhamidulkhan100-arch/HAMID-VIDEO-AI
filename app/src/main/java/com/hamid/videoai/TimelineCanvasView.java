package com.hamid.videoai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.Locale;

/** Time-based multi-track timeline foundation. */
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
    private float pxPerSecond, scrollX, downX;
    private long playhead;
    private int gesture;
    private TimelineEngine.Clip active;
    private long start0, duration0, source0;
    private boolean changed;

    public TimelineCanvasView(Context context, TimelineEngine engine) {
        super(context);
        this.engine = engine;
        d = getResources().getDisplayMetrics().density;
        labelW = 78 * d;
        rowH = 60 * d;
        rulerH = 30 * d;
        pxPerSecond = 48 * d;

        scale = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector s) {
                        float old = pxPerSecond;
                        pxPerSecond = Math.max(18 * d,
                                Math.min(160 * d, pxPerSecond * s.getScaleFactor()));
                        float focus = s.getFocusX() - labelW + scrollX;
                        scrollX = focus * pxPerSecond / old
                                - (s.getFocusX() - labelW);
                        clampScroll();
                        invalidate();
                        return true;
                    }
                });
        setMinimumHeight((int) (rulerH + rowH * 4));
        setClickable(true);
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

    private float xAt(long ms) {
        return labelW + ms / 1000f * pxPerSecond - scrollX;
    }

    private long msAt(float x) {
        return Math.max(0, (long) ((x - labelW + scrollX) / pxPerSecond * 1000));
    }

    private void clampScroll() {
        long duration = Math.max(engine.getDurationMs(), 30000);
        float contentWidth = labelW + duration / 1000f * pxPerSecond;
        float maxScroll = Math.max(0, contentWidth - getWidth());
        scrollX = Math.max(0, Math.min(scrollX, maxScroll));
    }

    private String time(long ms) {
        long s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.drawColor(0xFF101522);

        p.setTextSize(10 * d);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(0xFFB9C5D8);
        c.drawRect(0, 0, getWidth(), rulerH, fill(0xFF202B40));

        long end = Math.max(engine.getDurationMs(), 30000);
        for (long s = 0; s <= end / 1000 + 10; s++) {
            float x = xAt(s * 1000);
            if (x < labelW || x > getWidth()) continue;

            p.setColor(0xFF536078);
            p.setStrokeWidth(1 * d);
            c.drawLine(x, rulerH, x, getHeight(), p);
            if (s % 5 == 0) {
                p.setColor(0xFFE0E7F2);
                c.drawText(time(s * 1000), x + 3 * d, 18 * d, p);
            }
        }

        String[] types = {
                TimelineEngine.VIDEO,
                TimelineEngine.PHOTO,
                TimelineEngine.AUDIO,
                TimelineEngine.TEXT
        };
        String[] labels = {"VIDEO", "OVERLAY", "AUDIO", "TEXT"};
        int[] colors = {0xFF7956D8, 0xFF218E80, 0xFFB47A35, 0xFF367DB5};

        for (int i = 0; i < 4; i++) {
            float top = rulerH + i * rowH;
            c.drawRect(0, top, getWidth(), top + rowH - 2 * d,
                    fill(i % 2 == 0 ? 0xFF182235 : 0xFF1D293D));
            c.drawRect(0, top, labelW - 3 * d, top + rowH - 2 * d,
                    fill(0xFF29364D));

            p.setColor(0xFFFFFFFF);
            p.setTextSize(10 * d);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(labels[i], 8 * d, top + 34 * d, p);

            TimelineEngine.Track t = engine.getTrack(types[i]);
            if (t == null) continue;

            for (TimelineEngine.Clip clip : t.clips) {
                float left = xAt(clip.startMs);
                float right = xAt(clip.endMs());
                if (right < labelW || left > getWidth()) continue;

                RectF r = new RectF(
                        Math.max(labelW, left),
                        top + 7 * d,
                        Math.max(left + 12 * d, right),
                        top + rowH - 8 * d
                );
                c.drawRoundRect(r, 6 * d, 6 * d,
                        fill(clip.id.equals(selectedId) ? 0xFFFF9844 : colors[i]));

                p.setColor(0xFFFFFFFF);
                p.setTextSize(10 * d);
                c.save();
                c.clipRect(r.left + 5 * d, r.top, r.right - 5 * d, r.bottom);
                c.drawText(clip.name == null ? labels[i] : clip.name,
                        r.left + 7 * d, r.centerY() + 4 * d, p);
                c.restore();

                if (clip.id.equals(selectedId)) {
                    c.drawRoundRect(new RectF(r.left, r.top,
                                    r.left + 5 * d, r.bottom),
                            2 * d, 2 * d, fill(0xFFFFFFFF));
                    c.drawRoundRect(new RectF(r.right - 5 * d, r.top,
                                    r.right, r.bottom),
                            2 * d, 2 * d, fill(0xFFFFFFFF));
                }
            }
        }

        float x = xAt(playhead);
        c.drawLine(x, 0, x, getHeight(), stroke(0xFFFF4D68, 2 * d));
        c.drawCircle(x, rulerH - 1 * d, 5 * d, fill(0xFFFF4D68));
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
        TimelineEngine.Track t = engine.getTrack(types[row]);
        if (t == null) return null;

        for (int i = t.clips.size() - 1; i >= 0; i--) {
            TimelineEngine.Clip clip = t.clips.get(i);
            if (x >= xAt(clip.startMs) && x <= xAt(clip.endMs())) return clip;
        }
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scale.onTouchEvent(e);
        if (e.getPointerCount() > 1) return true;

        float x = e.getX();
        float y = e.getY();

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                changed = false;
                active = hit(x, y);

                if (active == null && y >= rulerH && x >= labelW) {
                    gesture = 5;
                } else if (active == null || y < rulerH || x < labelW) {
                    gesture = 1;
                    playhead = msAt(x);
                    if (listener != null) listener.onPlayheadChanged(playhead);
                } else {
                    selectedId = active.id;
                    start0 = active.startMs;
                    duration0 = active.durationMs;
                    source0 = active.sourceInMs;
                    float left = xAt(start0);
                    float right = xAt(start0 + duration0);
                    float edge = 15 * d;
                    gesture = Math.abs(x - left) <= edge ? 3
                            : Math.abs(x - right) <= edge ? 4 : 2;
                    if (listener != null) listener.onClipSelected(active);
                }

                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (gesture == 1) {
                    playhead = msAt(x);
                    if (listener != null) listener.onPlayheadChanged(playhead);
                } else if (gesture == 5) {
                    scrollX -= (x - downX);
                    clampScroll();
                    downX = x;
                } else if (active != null) {
                    long delta = (long) ((x - downX) / pxPerSecond * 1000);
                    if (gesture == 2) {
                        active.startMs = Math.max(0, start0 + delta);
                    }
                    if (gesture == 3) {
                        long cut = Math.max(0, Math.min(duration0 - 1, delta));
                        active.startMs = start0 + cut;
                        active.sourceInMs = source0 + cut;
                        active.durationMs = duration0 - cut;
                    }
                    if (gesture == 4) {
                        long remaining = active.mediaDurationMs > source0
                                ? active.mediaDurationMs - source0 : 1;
                        active.durationMs = Math.max(1,
                                Math.min(remaining, duration0 + delta));
                    }
                    changed = true;
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
                if (active != null && changed) {
                    long finalStart = active.startMs;
                    long finalDuration = active.durationMs;
                    long finalSource = active.sourceInMs;

                    // Restore original geometry before creating the undo snapshot.
                    active.startMs = start0;
                    active.durationMs = duration0;
                    active.sourceInMs = source0;

                    if (engine.updateClipGeometry(active.id,
                            finalStart, finalDuration, finalSource)) {
                        if (listener != null) listener.onTimelineChanged();
                    }
                }
                if (gesture == 1 && listener != null) {
                    listener.onPlayheadChanged(playhead);
                }
                gesture = 0;
                active = null;
                changed = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                invalidate();
                performClick();
                return true;

            case MotionEvent.ACTION_CANCEL:
                if (active != null && changed) {
                    active.startMs = start0;
                    active.durationMs = duration0;
                    active.sourceInMs = source0;
                }
                gesture = 0;
                active = null;
                changed = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                invalidate();
                return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
