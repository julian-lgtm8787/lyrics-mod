package dev.lyricsky.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Zeitlich synchronisierte Lyrics (LRC) mit Timing-Heuristiken für Wort-für-Wort-Anzeige. */
public final class Lyrics {
    public final long[] times;
    public final String[] texts;

    private Lyrics(long[] times, String[] texts) {
        this.times = times;
        this.texts = texts;
    }

    public int size() {
        return times.length;
    }

    public boolean isBlank(int i) {
        return texts[i].isEmpty();
    }

    /** Index der letzten Zeile mit Startzeit &lt;= posMs, sonst -1. */
    public int indexAt(long posMs) {
        int lo = 0, hi = times.length - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (times[mid] <= posMs) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }

    public long nextStart(int i) {
        return i + 1 < times.length ? times[i + 1] : times[i] + 8000;
    }

    /** Wie lange die Zeile "gesungen" wird (Wörter erscheinen innerhalb dieser Zeit). */
    public long sungDuration(int i) {
        long gap = nextStart(i) - times[i];
        long natural = Math.max(700, texts[i].length() * 65L + 450);
        return Math.max(400, Math.min(gap - 150, natural));
    }

    /** Ab wann die Zeile ausgeblendet wird. */
    public long visibleEnd(int i) {
        long gap = nextStart(i) - times[i];
        return times[i] + Math.min(gap, sungDuration(i) + 2500);
    }

    /** Startzeitpunkte der Wörter als Anteil (0..1) der Sing-Dauer, gewichtet nach Wortlänge. */
    public static float[] wordStartFractions(String[] words) {
        float total = 0;
        for (String w : words) total += Math.max(1, w.length());
        float[] out = new float[words.length];
        float acc = 0;
        for (int i = 0; i < words.length; i++) {
            out[i] = total <= 0 ? 0 : acc / total;
            acc += Math.max(1, words[i].length());
        }
        return out;
    }

    public static String[] splitWords(String text) {
        String t = text.trim();
        return t.isEmpty() ? new String[0] : t.split("\\s+");
    }

    // ---------------------------------------------------------------- Parser

    /** Parst LRC-Text. Gibt null zurück, wenn keine Zeitstempel gefunden wurden. */
    public static Lyrics parseLrc(String lrc) {
        if (lrc == null || lrc.isBlank()) return null;
        List<long[]> stamps = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.charAt(0) != '[') continue;
            List<Long> ts = new ArrayList<>();
            int pos = 0;
            while (pos < line.length() && line.charAt(pos) == '[') {
                int end = line.indexOf(']', pos);
                if (end < 0) break;
                long t = parseStamp(line.substring(pos + 1, end));
                if (t >= 0) ts.add(t);
                pos = end + 1;
            }
            if (ts.isEmpty()) continue; // Metadaten wie [ar:...]
            String text = line.substring(pos)
                    .replaceAll("<\\d+:\\d+(?:[.:]\\d+)?>", "") // Enhanced-LRC Wort-Tags
                    .trim();
            for (long t : ts) {
                stamps.add(new long[]{t, lines.size()});
                lines.add(text);
            }
        }
        if (stamps.isEmpty()) return null;
        stamps.sort((a, b) -> Long.compare(a[0], b[0]));
        long[] times = new long[stamps.size()];
        String[] texts = new String[stamps.size()];
        for (int i = 0; i < times.length; i++) {
            times[i] = stamps.get(i)[0];
            texts[i] = lines.get((int) stamps.get(i)[1]);
        }
        boolean any = Arrays.stream(texts).anyMatch(s -> !s.isEmpty());
        return any ? new Lyrics(times, texts) : null;
    }

    private static long parseStamp(String s) {
        // mm:ss, mm:ss.x, mm:ss.xx, mm:ss.xxx
        int colon = s.indexOf(':');
        if (colon <= 0) return -1;
        try {
            long min = Long.parseLong(s.substring(0, colon).trim());
            String rest = s.substring(colon + 1).trim();
            long ms = 0;
            int dot = Math.max(rest.indexOf('.'), rest.indexOf(':'));
            String secPart = dot < 0 ? rest : rest.substring(0, dot);
            long sec = Long.parseLong(secPart);
            if (dot >= 0) {
                String frac = rest.substring(dot + 1);
                if (frac.length() > 3) frac = frac.substring(0, 3);
                while (frac.length() < 3) frac += "0";
                ms = Long.parseLong(frac);
            }
            return min * 60_000 + sec * 1000 + ms;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
