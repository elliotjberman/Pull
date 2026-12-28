// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import static de.mossgrabers.pull.shell.testing.TestProxies.empty;
import static de.mossgrabers.pull.shell.testing.TestProxies.proxy;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.bitwig.extension.controller.api.ClipLauncherSlot;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.PinnableCursorClip;
import com.bitwig.extension.controller.api.Track;

import de.mossgrabers.pull.core.api.LauncherClipSnapshot;
import de.mossgrabers.pull.core.api.output.RgbColor;


/** The host's clip and playback change only when a test changes them. */
class LauncherClipTargetTest
{
    private String trackId = "track-a";
    private String clipTrackId = "track-a";
    private int sceneIndex = 3;
    private boolean exists = true;
    private boolean playing;
    private double playStart;
    private double progress;
    private int loopCount;
    private final List<String> requests = new ArrayList<> ();
    private final LauncherClipTarget target = this.createTarget ();


    @Test
    void readsTheClipAndItsTracksPlaybackTogether ()
    {
        assertEquals (new LauncherClipSnapshot ("track-a", 3, new RgbColor (255, 0, 0), true, 4, 8, 0, 12, false, 0, 0), this.target.snapshot ());
        this.playing = true;
        this.progress = 0.75;
        this.loopCount = 2;
        assertEquals (new LauncherClipSnapshot ("track-a", 3, new RgbColor (255, 0, 0), true, 4, 8, 0, 12, true, 0.75, 2), this.target.snapshot ());
    }


    @Test
    void showsNoClipWhileTheClipIsMissingOrStillOnThePreviousTrack ()
    {
        this.trackId = "track-b";
        assertEquals (LauncherClipSnapshot.empty (), this.target.snapshot ());
        this.clipTrackId = "track-b";
        assertEquals ("track-b", this.target.snapshot ().channelId ());
        this.exists = false;
        assertEquals (LauncherClipSnapshot.empty (), this.target.snapshot ());
        this.exists = true;
        this.sceneIndex = -1;
        assertEquals (LauncherClipSnapshot.empty (), this.target.snapshot ());
    }


    @Test
    void changesOnlyTheRequestedClipAndNeverLetsStartPassEnd ()
    {
        this.target.setRange ("track-a", 3, 8, 4);
        assertEquals (List.of ("loopStart 8.0", "loopLength 4.0", "playStop 12.0", "playStart 8.0"), this.requests);
        this.requests.clear ();
        this.playStart = 16;
        this.target.setRange ("track-a", 3, 8, 4);
        assertEquals (List.of ("loopStart 8.0", "loopLength 4.0", "playStart 8.0", "playStop 12.0"), this.requests);

        this.requests.clear ();
        this.target.setRange ("track-a", 4, 8, 4);
        this.target.setRange ("track-b", 3, 8, 4);
        this.clipTrackId = "track-b";
        this.target.setRange ("track-a", 3, 8, 4);
        assertEquals (List.of (), this.requests);
    }


    private LauncherClipTarget createTarget ()
    {
        final ClipLauncherSlot slot = proxy (ClipLauncherSlot.class, (p, method, args) -> this.value (method.getName (), method.getReturnType ()));
        final Track clipTrack = proxy (Track.class, (p, method, args) -> "channelId".equals (method.getName ()) ? this.value (method.getReturnType (), () -> this.clipTrackId, "") : empty (method.getReturnType ()));
        final PinnableCursorClip clip = proxy (PinnableCursorClip.class, (p, method, args) -> switch (method.getName ())
        {
            case "getTrack" -> clipTrack;
            case "clipLauncherSlot" -> slot;
            default -> this.value (method.getName (), method.getReturnType ());
        });
        final CursorTrack track = proxy (CursorTrack.class, (p, method, args) -> "createLauncherCursorClip".equals (method.getName ()) ? clip : this.value (method.getName (), method.getReturnType ()));
        final ControllerHost host = proxy (ControllerHost.class, (p, method, args) -> "createCursorTrack".equals (method.getName ()) ? track : empty (method.getReturnType ()));
        return new LauncherClipTarget (new HostImpl (host));
    }


    private Object value (final String name, final Class<?> type)
    {
        return switch (name)
        {
            case "channelId" -> this.value (type, () -> this.trackId, "");
            case "sceneIndex" -> this.value (type, () -> Integer.valueOf (this.sceneIndex), "");
            case "exists" -> this.value (type, () -> Boolean.valueOf (this.exists), "");
            case "isPlaying" -> this.value (type, () -> Boolean.valueOf (this.playing), "");
            case "isLoopEnabled" -> this.value (type, () -> Boolean.TRUE, "loopEnabled");
            case "getLoopStart" -> this.value (type, () -> Double.valueOf (4), "loopStart");
            case "getLoopLength" -> this.value (type, () -> Double.valueOf (8), "loopLength");
            case "getPlayStart" -> this.value (type, () -> Double.valueOf (this.playStart), "playStart");
            case "getPlayStop" -> this.value (type, () -> Double.valueOf (12), "playStop");
            case "launcherClipProgress" -> this.value (type, () -> Double.valueOf (this.progress), "");
            case "launcherClipLoopCount" -> this.value (type, () -> Integer.valueOf (this.loopCount), "");
            case "color" -> proxy (type, (p, method, args) -> "red".equals (method.getName ()) ? (Object) Float.valueOf (1) : empty (method.getReturnType ()));
            default -> empty (type);
        };
    }


    /** A host value; setting it records a request and changes nothing. */
    private <T> T value (final Class<T> type, final Supplier<Object> read, final String name)
    {
        return proxy (type, (p, method, args) -> {
            if ("set".equals (method.getName ()))
                this.requests.add (name + " " + args[0]);
            return "get".equals (method.getName ()) ? read.get () : empty (method.getReturnType ());
        });
    }
}
