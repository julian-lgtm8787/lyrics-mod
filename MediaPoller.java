package dev.lyricsky.media;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lyricsky.core.TrackInfo;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Liest den aktuell laufenden Song über die Windows-Mediensteuerung (SMTC) aus.
 * Ein einziger, schlafender PowerShell-Prozess liefert ca. alle 0,7 s eine JSON-Zeile –
 * dadurch entsteht praktisch keine CPU-Last und die Spielschleife wird nie blockiert.
 */
public final class MediaPoller {
    private static final String SCRIPT = """
            $ErrorActionPreference='SilentlyContinue'
            [Console]::OutputEncoding=[System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            $m=([System.WindowsRuntimeSystemExtensions].GetMethods()|?{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]
            function Aw($t,$r){$n=$m.MakeGenericMethod($r).Invoke($null,@($t));$n.Wait(-1)|Out-Null;$n.Result}
            $null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]
            $null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]
            $mgr=Aw ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            while($true){
              $o=$null
              try{
                $s=$mgr.GetCurrentSession()
                if($s){
                  $p=Aw ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
                  $t=$s.GetTimelineProperties()
                  $i=$s.GetPlaybackInfo()
                  $o=[ordered]@{app=$s.SourceAppUserModelId;title=$p.Title;artist=$p.Artist;album=$p.AlbumTitle;status=$i.PlaybackStatus.ToString();pos=[long]$t.Position.TotalMilliseconds;end=[long]$t.EndTime.TotalMilliseconds;upd=$t.LastUpdatedTime.ToUnixTimeMilliseconds()}
                }
              }catch{}
              if($o){[Console]::Out.WriteLine(($o|ConvertTo-Json -Compress))}else{[Console]::Out.WriteLine('{}')}
              [Console]::Out.Flush()
              Start-Sleep -Milliseconds 700
            }
            """;

    private volatile TrackInfo latest;
    private volatile boolean running;
    private Process process;
    private Thread thread;

    public static boolean supported() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** Letzter bekannter Song oder null, wenn nichts läuft. */
    public TrackInfo latest() {
        return latest;
    }

    public synchronized void start() {
        if (running || !supported()) return;
        running = true;
        thread = new Thread(this::loop, "LyricSky-Media");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        latest = null;
        Process p = process;
        if (p != null) p.destroyForcibly();
        process = null;
    }

    private void loop() {
        int fails = 0;
        while (running) {
            long began = System.currentTimeMillis();
            try {
                String b64 = Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
                ProcessBuilder pb = new ProcessBuilder(List.of(
                        "powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
                        "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-EncodedCommand", b64));
                pb.redirectError(ProcessBuilder.Redirect.DISCARD);
                Process p = pb.start();
                synchronized (this) {
                    if (!running) {
                        p.destroyForcibly();
                        return;
                    }
                    process = p;
                }
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (running && (line = r.readLine()) != null) {
                        handle(line.trim());
                    }
                }
                p.destroyForcibly();
            } catch (Exception ignored) {
                // PowerShell nicht verfügbar o. Ä. -> unten erneut versuchen
            }
            latest = null;
            if (!running) return;
            // Lief der Prozess lange, war es ein normaler Abbruch -> Fehlerzähler zurücksetzen
            fails = System.currentTimeMillis() - began > 15_000 ? 1 : fails + 1;
            if (fails > 5) {
                running = false;
                return;
            }
            try {
                Thread.sleep(Math.min(30_000L, 2000L * fails));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void handle(String line) {
        if (line.isEmpty() || line.charAt(0) != '{') return;
        try {
            JsonObject o = JsonParser.parseString(line).getAsJsonObject();
            if (!o.has("title")) {
                latest = null;
                return;
            }
            latest = new TrackInfo(
                    str(o, "app"), str(o, "title"), str(o, "artist"), str(o, "album"),
                    num(o, "pos"), num(o, "end"), num(o, "upd"),
                    "Playing".equalsIgnoreCase(str(o, "status")));
        } catch (Exception ignored) {
            // kaputte Zeile ignorieren
        }
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static long num(JsonObject o, String k) {
        JsonElement e = o.get(k);
        try {
            return e == null || e.isJsonNull() ? 0 : e.getAsLong();
        } catch (Exception ex) {
            return 0;
        }
    }
}
