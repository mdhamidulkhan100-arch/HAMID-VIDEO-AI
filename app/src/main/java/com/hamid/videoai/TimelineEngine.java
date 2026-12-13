package com.hamid.videoai;

import android.net.Uri;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.ArrayDeque;
import java.util.List;

public class TimelineEngine {

    public static final String VIDEO = "VIDEO";
    public static final String PHOTO = "PHOTO";
    public static final String AUDIO = "AUDIO";
    public static final String TEXT = "TEXT";

    private static final int MAX_HISTORY = 50;
    private final Deque<ArrayList<Track>> undoStack = new ArrayDeque<>();
    private final Deque<ArrayList<Track>> redoStack = new ArrayDeque<>();

    public static class Clip {
        public String id, type, name;
        public Uri uri;
        public long startMs, durationMs, sourceInMs;
        public long mediaDurationMs = Long.MAX_VALUE;

        public Clip(String id, String type, String name,
                    Uri uri, long startMs, long durationMs) {
            this(id, type, name, uri, startMs, durationMs, Long.MAX_VALUE);
        }

        public Clip(String id, String type, String name,
                    Uri uri, long startMs, long durationMs,
                    long mediaDurationMs) {
            this.id = id;
            this.type = type;
            this.name = name;
            this.uri = uri;
            this.startMs = Math.max(0, startMs);
            this.durationMs = Math.max(1, durationMs);
            this.sourceInMs = 0;
            this.mediaDurationMs = Math.max(1, mediaDurationMs);
        }

        public long endMs() {
            if (durationMs > 0 && startMs > Long.MAX_VALUE - durationMs)
                return Long.MAX_VALUE;
            return startMs + durationMs;
        }

        public long sourceEndMs() {
            return sourceInMs > Long.MAX_VALUE - durationMs
                    ? Long.MAX_VALUE : sourceInMs + durationMs;
        }

        Clip copy() {
            Clip c = new Clip(id, type, name, uri,
                    startMs, durationMs, mediaDurationMs);
            c.sourceInMs = sourceInMs;
            return c;
        }
    }

    public static class Track {
        public String name, type;
        public boolean muted, locked;
        public final ArrayList<Clip> clips = new ArrayList<>();

        public Track(String name, String type) {
            this.name = name;
            this.type = type;
        }

        Track copy() {
            Track t = new Track(name, type);
            t.muted = muted;
            t.locked = locked;
            for (Clip c : clips) t.clips.add(c.copy());
            return t;
        }
    }

    public final ArrayList<Track> tracks = new ArrayList<>();

    public TimelineEngine() {
        tracks.add(new Track("Video", VIDEO));
        tracks.add(new Track("Overlay", PHOTO));
        tracks.add(new Track("Audio", AUDIO));
        tracks.add(new Track("Text", TEXT));
    }

    private ArrayList<Track> snapshot() {
        ArrayList<Track> result = new ArrayList<>();
        for (Track t : tracks) result.add(t.copy());
        return result;
    }

    private void restore(ArrayList<Track> state) {
        tracks.clear();
        for (Track t : state) tracks.add(t.copy());
    }

    private void saveHistory() {
        undoStack.push(snapshot());
        while (undoStack.size() > MAX_HISTORY) undoStack.removeLast();
        redoStack.clear();
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public boolean undo() {
        if (!canUndo()) return false;
        redoStack.push(snapshot());
        restore(undoStack.pop());
        return true;
    }

    public boolean redo() {
        if (!canRedo()) return false;
        undoStack.push(snapshot());
        restore(redoStack.pop());
        return true;
    }

    public void clearHistory() {
        undoStack.clear();
        redoStack.clear();
    }

    public Track getTrack(String type) {
        if (type == null) return null;
        for (Track t : tracks)
            if (type.equals(t.type)) return t;
        return null;
    }

    private boolean validClip(Clip c, String type) {
        return c != null && c.id != null && !c.id.trim().isEmpty()
                && c.type != null && type.equals(c.type)
                && c.durationMs > 0 && c.startMs >= 0
                && c.sourceInMs >= 0 && c.mediaDurationMs > 0
                && c.sourceInMs <= c.mediaDurationMs
                && c.durationMs <= c.mediaDurationMs - c.sourceInMs
                && c.startMs <= Long.MAX_VALUE - c.durationMs;
    }

    private boolean idExists(String id) {
        return findClip(id) != null;
    }

    private boolean validVideoTotal(Track t, long extra) {
        long total = extra;
        if (total < 0) return false;
        for (Clip c : t.clips) {
            if (c.durationMs < 1 || total > Long.MAX_VALUE - c.durationMs)
                return false;
            total += c.durationMs;
        }
        return true;
    }

    private boolean reflowVideoTrack(Track t) {
        if (t == null || !VIDEO.equals(t.type)) return true;
        if (!validVideoTotal(t, 0)) return false;

        long cursor = 0;
        for (Clip c : t.clips) {
            c.startMs = cursor;
            cursor += c.durationMs;
        }
        return true;
    }

    private void sortTrack(Track t) {
        if (t != null) {
            Collections.sort(t.clips,
                    (a, b) -> Long.compare(a.startMs, b.startMs));
        }
    }

    public boolean addClip(String type, Clip clip) {
        Track t = getTrack(type);
        if (t == null || t.locked || !validClip(clip, type)
                || idExists(clip.id)) return false;

        if (VIDEO.equals(type) && !validVideoTotal(t, clip.durationMs))
            return false;

        saveHistory();
        t.clips.add(clip.copy());
        if (VIDEO.equals(type)) reflowVideoTrack(t);
        else sortTrack(t);
        return true;
    }

    public boolean removeClip(String id) {
        Track t = findTrack(id);
        Clip c = findClip(id);
        if (t == null || c == null || t.locked) return false;

        saveHistory();
        t.clips.remove(c);
        if (VIDEO.equals(t.type)) reflowVideoTrack(t);
        return true;
    }

    public boolean moveClip(String id, long newStartMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked) return false;

        long target = Math.max(0, newStartMs);
        if (VIDEO.equals(t.type)) {
            int old = t.clips.indexOf(c);
            int index = 0;
            for (Clip other : t.clips) {
                if (other != c && target >= other.endMs()) index++;
            }
            if (old == index || old == index - 1) return false;

            saveHistory();
            t.clips.remove(c);
            index = Math.min(index, t.clips.size());
            t.clips.add(index, c);
            reflowVideoTrack(t);
        } else {
            if (target > Long.MAX_VALUE - c.durationMs
                    || target == c.startMs) return false;
            saveHistory();
            c.startMs = target;
            sortTrack(t);
        }
        return true;
    }

    public boolean reorderClip(String id, String targetId) {
        Clip moving = findClip(id);
        Clip target = findClip(targetId);
        Track t = findTrack(id);

        if (moving == null || target == null || t == null
                || findTrack(targetId) != t || t.locked
                || moving == target) return false;

        int a = t.clips.indexOf(moving);
        int b = t.clips.indexOf(target);
        if (a < 0 || b < 0 || a == b) return false;

        saveHistory();
        Collections.swap(t.clips, a, b);
        if (VIDEO.equals(t.type)) reflowVideoTrack(t);
        else sortTrack(t);
        return true;
    }

    // Set the exact visible source range. This also restores previously
    // trimmed material when the requested range is inside the source file.
    public boolean setClipSourceRange(String id, long sourceIn, long sourceOut) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked
                || sourceIn < 0 || sourceOut <= sourceIn
                || sourceOut > c.mediaDurationMs) return false;

        long duration = sourceOut - sourceIn;
        if (duration == c.durationMs && sourceIn == c.sourceInMs)
            return false;

        if (VIDEO.equals(t.type) && !validVideoTotal(t, 0))
            return false;

        saveHistory();
        c.sourceInMs = sourceIn;
        c.durationMs = duration;
        if (VIDEO.equals(t.type)) reflowVideoTrack(t);
        return true;
    }

    public boolean trimStart(String id, long newSourceInMs) {
        Clip c = findClip(id);
        if (c == null || newSourceInMs <= c.sourceInMs
                || newSourceInMs >= c.sourceEndMs()) return false;
        return setClipSourceRange(id, newSourceInMs, c.sourceEndMs());
    }

    public boolean trimEnd(String id, long newDurationMs) {
        Clip c = findClip(id);
        if (c == null || newDurationMs < 1
                || newDurationMs >= c.durationMs) return false;
        return setClipSourceRange(id, c.sourceInMs,
                c.sourceInMs + newDurationMs);
    }

    public boolean trimClip(String id, long newStartMs,
                            long newDurationMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked
                || newStartMs < c.startMs || newDurationMs < 1)
            return false;

        long removed = newStartMs - c.startMs;
        if (removed >= c.durationMs || removed > Long.MAX_VALUE - c.sourceInMs)
            return false;

        long source = c.sourceInMs + removed;
        if (source > c.mediaDurationMs
                || newDurationMs > c.mediaDurationMs - source)
            return false;

        return updateClipGeometry(id, newStartMs, newDurationMs, source);
    }

    // One atomic history entry per completed canvas gesture.
    public boolean updateClipGeometry(String id, long newStartMs,
                                      long newDurationMs, long newSourceInMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked
                || newStartMs < 0 || newDurationMs < 1
                || newSourceInMs < 0
                || newSourceInMs > c.mediaDurationMs
                || newDurationMs > c.mediaDurationMs - newSourceInMs
                || newStartMs > Long.MAX_VALUE - newDurationMs
                || (c.startMs == newStartMs
                    && c.durationMs == newDurationMs
                    && c.sourceInMs == newSourceInMs))
            return false;

        if (VIDEO.equals(t.type)) {
            long total = 0;
            for (Clip item : t.clips) {
                long duration = item == c ? newDurationMs : item.durationMs;
                if (duration < 1 || total > Long.MAX_VALUE - duration)
                    return false;
                total += duration;
            }
        }

        saveHistory();
        c.durationMs = newDurationMs;
        c.sourceInMs = newSourceInMs;

        if (VIDEO.equals(t.type)) {
            if (newStartMs != c.startMs) {
                t.clips.remove(c);
                int index = 0;
                while (index < t.clips.size()
                        && newStartMs >= t.clips.get(index).endMs()) index++;
                t.clips.add(index, c);
            }
            reflowVideoTrack(t);
        } else {
            c.startMs = newStartMs;
            sortTrack(t);
        }
        return true;
    }

    public Clip splitClip(String id, long positionMs) {
        Clip original = findClip(id);
        Track t = findTrack(id);
        if (original == null || t == null || t.locked
                || positionMs <= original.startMs
                || positionMs >= original.endMs()) return null;

        long offset = positionMs - original.startMs;
        if (offset <= 0 || offset >= original.durationMs
                || original.sourceInMs > Long.MAX_VALUE - offset)
            return null;

        String base = original.id + "_split_" + positionMs;
        String newId = base;
        int suffix = 1;
        while (idExists(newId)) newId = base + "_" + suffix++;

        saveHistory();

        Clip second = new Clip(newId, original.type, original.name,
                original.uri, positionMs, original.durationMs - offset,
                original.mediaDurationMs);
        second.sourceInMs = original.sourceInMs + offset;
        original.durationMs = offset;

        t.clips.add(second);
        if (VIDEO.equals(t.type)) reflowVideoTrack(t);
        else sortTrack(t);
        return second.copy();
    }

    // Insert one or more clips at the video playhead. If playhead is inside
    // an existing clip, that clip is split while preserving both source ranges.
    public boolean insertClipAtPlayhead(Clip clip, long playheadMs) {
        ArrayList<Clip> batch = new ArrayList<>();
        batch.add(clip);
        return insertClipsAtPlayhead(batch, playheadMs);
    }

    public boolean insertClipsAtPlayhead(List<Clip> incoming,
                                         long playheadMs) {
        Track t = getTrack(VIDEO);
        if (t == null || t.locked || incoming == null || incoming.isEmpty())
            return false;

        ArrayList<Clip> copies = new ArrayList<>();
        long extra = 0;
        for (Clip c : incoming) {
            if (!validClip(c, VIDEO) || idExists(c.id)) return false;
            for (Clip prior : copies)
                if (prior.id.equals(c.id)) return false;
            if (extra > Long.MAX_VALUE - c.durationMs) return false;
            extra += c.durationMs;
            copies.add(c.copy());
        }
        if (!validVideoTotal(t, extra)) return false;

        long total = getTrackDurationMs(VIDEO);
        long at = Math.max(0, Math.min(playheadMs, total));

        saveHistory();

        int insertIndex = 0;
        long cursor = 0;
        while (insertIndex < t.clips.size()) {
            Clip current = t.clips.get(insertIndex);
            long end = cursor + current.durationMs;

            if (at == cursor) break;

            if (at > cursor && at < end) {
                long leftDuration = at - cursor;
                long rightDuration = end - at;
                long rightSource = current.sourceInMs + leftDuration;

                String rightId = current.id + "_insert_" + at;
                int n = 1;
                String base = rightId;
                while (idExists(rightId)) rightId = base + "_" + n++;

                Clip right = new Clip(rightId, VIDEO, current.name,
                        current.uri, at, rightDuration,
                        current.mediaDurationMs);
                right.sourceInMs = rightSource;
                current.durationMs = leftDuration;
                t.clips.add(insertIndex + 1, right);
                insertIndex++;
                break;
            }

            cursor = end;
            insertIndex++;
        }

        t.clips.addAll(insertIndex, copies);
        return reflowVideoTrack(t);
    }

    public Clip findClip(String id) {
        if (id == null) return null;
        for (Track t : tracks)
            for (Clip c : t.clips)
                if (id.equals(c.id)) return c;
        return null;
    }

    public Track findTrack(String id) {
        if (id == null) return null;
        for (Track t : tracks)
            for (Clip c : t.clips)
                if (id.equals(c.id)) return t;
        return null;
    }

    public long getTrackDurationMs(String type) {
        Track t = getTrack(type);
        if (t == null) return 0;
        long end = 0;
        for (Clip c : t.clips) end = Math.max(end, c.endMs());
        return end;
    }

    public long getDurationMs() {
        long end = 0;
        for (Track t : tracks)
            for (Clip c : t.clips) end = Math.max(end, c.endMs());
        return end;
    }

    public void sortTrack(Track t) {
        if (t != null) {
            t.clips.sort(Comparator.comparingLong(c -> c.startMs));
        }
    }
}
