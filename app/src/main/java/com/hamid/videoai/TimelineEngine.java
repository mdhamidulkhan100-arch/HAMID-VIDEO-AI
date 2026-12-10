package com.hamid.videoai;

import android.net.Uri;
import java.util.ArrayList;
import java.util.Collections;

public class TimelineEngine {

    public static final String VIDEO = "VIDEO";
    public static final String PHOTO = "PHOTO";
    public static final String AUDIO = "AUDIO";
    public static final String TEXT = "TEXT";

    public static class Clip {
        public String id;
        public String type;
        public String name;
        public Uri uri;
        public long startMs;
        public long durationMs;
        public long sourceInMs;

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
    }

    public static class Track {
        public String name;
        public String type;
        public boolean muted;
        public boolean locked;
        public final ArrayList<Clip> clips = new ArrayList<>();

        public Track(String name, String type) {
            this.name = name;
            this.type = type;
        }
    }

    public final ArrayList<Track> tracks = new ArrayList<>();

    public TimelineEngine() {
        tracks.add(new Track("Video", VIDEO));
        tracks.add(new Track("Overlay", PHOTO));
        tracks.add(new Track("Audio", AUDIO));
        tracks.add(new Track("Text", TEXT));
    }

    public Track getTrack(String type) {
        for (Track track : tracks) {
            if (track.type.equals(type)) return track;
        }
        return null;
    }

    public boolean addClip(String type, Clip clip) {
        Track track = getTrack(type);
        if (track == null || track.locked || clip == null) return false;

        track.clips.add(clip);
        sortTrack(track);
        return true;
    }

    public boolean removeClip(String id) {
        for (Track track : tracks) {
            for (int i = 0; i < track.clips.size(); i++) {
                if (track.clips.get(i).id.equals(id)) {
                    track.clips.remove(i);
                    return true;
                }
            }
        }
        return false;
    }

    public boolean moveClip(String id, long newStartMs) {
        Clip clip = findClip(id);
        if (clip == null) return false;

        Track track = findTrack(id);
        if (track == null || track.locked) return false;

        clip.startMs = Math.max(0, newStartMs);
        sortTrack(track);
        return true;
    }

    public boolean trimClip(String id, long newStartMs,
                            long newDurationMs) {
        Clip clip = findClip(id);
        if (clip == null || newDurationMs < 1) return false;

        Track track = findTrack(id);
        if (track == null || track.locked) return false;

        long removed = Math.max(0, newStartMs - clip.startMs);
        clip.sourceInMs += removed;
        clip.startMs = Math.max(0, newStartMs);
        clip.durationMs = newDurationMs;
        return true;
    }

    public Clip splitClip(String id, long positionMs) {
        Clip original = findClip(id);
        if (original == null) return null;

        Track track = findTrack(id);
        if (track == null || track.locked) return null;

        long offset = positionMs - original.startMs;
        if (offset <= 0 || offset >= original.durationMs) return null;

        Clip second = new Clip(
            original.id + "_split_" + positionMs,
            original.type,
            original.name,
            original.uri,
            positionMs,
            original.durationMs - offset
        );

        second.sourceInMs = original.sourceInMs + offset;
        original.durationMs = offset;

        track.clips.add(second);
        sortTrack(track);
        return second;
    }

    public Clip findClip(String id) {
        for (Track track : tracks) {
            for (Clip clip : track.clips) {
                if (clip.id.equals(id)) return clip;
            }
        }
        return null;
    }

    public Track findTrack(String id) {
        for (Track track : tracks) {
            for (Clip clip : track.clips) {
                if (clip.id.equals(id)) return track;
            }
        }
        return null;
    }

    public long getDurationMs() {
        long end = 0;
        for (Track track : tracks) {
            for (Clip clip : track.clips) {
                end = Math.max(end, clip.endMs());
            }
        }
        return end;
    }

    public void sortTrack(Track track) {
        Collections.sort(track.clips,
            (a, b) -> Long.compare(a.startMs, b.startMs));
    }
}
