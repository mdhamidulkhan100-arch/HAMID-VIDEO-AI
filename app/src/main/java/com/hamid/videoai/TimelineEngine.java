package com.hamid.videoai;

import android.net.Uri;
import java.util.ArrayList;
import java.util.Collections;
import java.util.ArrayDeque;
import java.util.Deque;

public class TimelineEngine {

    public static final String VIDEO = "VIDEO";
    public static final String PHOTO = "PHOTO";
    public static final String AUDIO = "AUDIO";
    public static final String TEXT = "TEXT";

    private final Deque<ArrayList<Track>> history = new ArrayDeque<>();
    private static final int MAX_HISTORY = 40;

    public static class Clip {
        public String id, type, name;
        public Uri uri;
        public long startMs, durationMs, sourceInMs;

        public Clip(String id, String type, String name,
                    Uri uri, long startMs, long durationMs) {
            this.id = id;
            this.type = type;
            this.name = name;
            this.uri = uri;
            this.startMs = Math.max(0, startMs);
            this.durationMs = Math.max(1, durationMs);
            this.sourceInMs = 0;
        }

        public long endMs() {
            return startMs + durationMs;
        }

        Clip copy() {
            Clip c = new Clip(id, type, name, uri, startMs, durationMs);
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

    private void saveHistory() {
        ArrayList<Track> snapshot = new ArrayList<>();
        for (Track t : tracks) snapshot.add(t.copy());
        history.push(snapshot);
        while (history.size() > MAX_HISTORY) history.removeLast();
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }

    public boolean undo() {
        if (history.isEmpty()) return false;
        ArrayList<Track> previous = history.pop();
        tracks.clear();
        for (Track t : previous) tracks.add(t.copy());
        return true;
    }

    public void clearHistory() {
        history.clear();
    }

    public Track getTrack(String type) {
        for (Track t : tracks) {
            if (t.type.equals(type)) return t;
        }
        return null;
    }

    public boolean addClip(String type, Clip clip) {
        Track t = getTrack(type);
        if (t == null || t.locked || clip == null) return false;
        saveHistory();
        t.clips.add(clip);
        sortTrack(t);
        return true;
    }

    public boolean removeClip(String id) {
        Track t = findTrack(id);
        if (t == null || t.locked) return false;
        Clip c = findClip(id);
        if (c == null) return false;
        saveHistory();
        t.clips.remove(c);
        return true;
    }

    public boolean moveClip(String id, long newStartMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked) return false;
        long target = Math.max(0, newStartMs);
        if (c.startMs == target) return false;
        saveHistory();
        c.startMs = target;
        sortTrack(t);
        return true;
    }

    public boolean reorderClip(String id, String targetId) {
        Clip moving = findClip(id);
        Clip target = findClip(targetId);
        Track t = findTrack(id);
        if (moving == null || target == null || t == null
                || findTrack(targetId) != t || t.locked
                || moving == target) return false;

        saveHistory();
        int from = t.clips.indexOf(moving);
        int to = t.clips.indexOf(target);
        t.clips.remove(from);
        if (from < to) to--;
        t.clips.add(to, moving);

        long position = 0;
        for (Clip c : t.clips) {
            c.startMs = position;
            position += c.durationMs;
        }
        return true;
    }

    public boolean trimClip(String id, long newStartMs,
                            long newDurationMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked || newDurationMs < 1)
            return false;

        long start = Math.max(0, newStartMs);
        long removed = start - c.startMs;
        if (removed < 0 || removed >= c.durationMs) return false;

        saveHistory();
        c.sourceInMs += removed;
        c.startMs = start;
        c.durationMs = newDurationMs;
        sortTrack(t);
        return true;
    }

    public boolean trimStart(String id, long newSourceInMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked) return false;

        long amount = newSourceInMs - c.sourceInMs;
        if (amount <= 0 || amount >= c.durationMs) return false;

        saveHistory();
        c.sourceInMs = newSourceInMs;
        c.startMs += amount;
        c.durationMs -= amount;
        sortTrack(t);
        return true;
    }

    public boolean trimEnd(String id, long newDurationMs) {
        Clip c = findClip(id);
        Track t = findTrack(id);
        if (c == null || t == null || t.locked
                || newDurationMs < 1 || newDurationMs >= c.durationMs)
            return false;

        saveHistory();
        c.durationMs = newDurationMs;
        return true;
    }

    public Clip splitClip(String id, long positionMs) {
        Clip original = findClip(id);
        Track t = findTrack(id);
        if (original == null || t == null || t.locked) return null;

        long offset = positionMs - original.startMs;
        if (offset <= 0 || offset >= original.durationMs) return null;

        saveHistory();
        Clip second = new Clip(
            original.id + "_split_" + positionMs + "_" + System.nanoTime(),
            original.type, original.name, original.uri,
            positionMs, original.durationMs - offset
        );
        second.sourceInMs = original.sourceInMs + offset;
        original.durationMs = offset;
        t.clips.add(second);
        sortTrack(t);
        return second;
    }

    public Clip findClip(String id) {
        if (id == null) return null;
        for (Track t : tracks) {
            for (Clip c : t.clips) {
                if (id.equals(c.id)) return c;
            }
        }
        return null;
    }

    public Track findTrack(String id) {
        if (id == null) return null;
        for (Track t : tracks) {
            for (Clip c : t.clips) {
                if (id.equals(c.id)) return t;
            }
        }
        return null;
    }

    public long getTrackDurationMs(String type) {
        Track track = getTrack(type);
        if (track == null) return 0;
        long end = 0;
        for (Clip clip : track.clips) {
            end = Math.max(end, clip.endMs());
        }
        return end;
    }

    public long getDurationMs() {
        long end = 0;
        for (Track t : tracks) {
            for (Clip c : t.clips) end = Math.max(end, c.endMs());
        }
        return end;
    }

    public void sortTrack(Track t) {
        if (t != null) {
            Collections.sort(t.clips,
                (a, b) -> Long.compare(a.startMs, b.startMs));
        }
    }
}
