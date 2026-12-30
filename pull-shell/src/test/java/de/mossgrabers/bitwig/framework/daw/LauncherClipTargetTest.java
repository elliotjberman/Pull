// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import static de.mossgrabers.pull.shell.testing.TestProxies.empty;
import static de.mossgrabers.pull.shell.testing.TestProxies.proxy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.bitwig.extension.controller.api.ClipLauncherSlot;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.PinnableCursorClip;
import com.bitwig.extension.controller.api.Track;

import de.mossgrabers.pull.core.api.LauncherClipSnapshot;
import de.mossgrabers.pull.core.api.output.RgbColor;


/**
 * The host's clips, cursors and playback change only when a test changes them, or lets the host
 * carry out what it was asked for. The shown cursor follows the selection, whatever is pinned.
 */
class LauncherClipTargetTest
{
    private static final long SECOND = 1_000_000_000L;
    private static final List<String> OWN_RANGE = List.of ("held loopStart 4.0", "held loopLength 8.0", "held playStart 0.0", "held playStop 12.0");

    private boolean playing;
    private double progress;
    private int loopCount;
    private long nanos;
    private final Map<String, Map<String, Double>> clips = new HashMap<> ();
    private final List<String> requests = new ArrayList<> ();
    private final List<Runnable> submitted = new ArrayList<> ();
    private final FakeCursor shown = new FakeCursor ("shown", "track-a", 3);
    private final FakeCursor held = new FakeCursor ("held", "", -1);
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
        this.shown.trackId = "track-b";
        assertEquals (LauncherClipSnapshot.empty (), this.target.snapshot ());
        this.shown.clipTrackId = "track-b";
        assertEquals ("track-b", this.target.snapshot ().channelId ());
        this.shown.exists = false;
        assertEquals (LauncherClipSnapshot.empty (), this.target.snapshot ());
        this.shown.exists = true;
        this.shown.scene = -1;
        assertEquals (LauncherClipSnapshot.empty (), this.target.snapshot ());
    }


    @Test
    void changesOnlyTheRequestedClipAndNeverLetsStartPassEnd ()
    {
        this.target.setRange ("track-a", 3, 8, 4, false);
        assertEquals (List.of ("shown loopStart 8.0", "shown loopLength 4.0", "shown playStop 12.0", "shown playStart 8.0"), this.requests);
        this.advanceHost ();
        this.shown.range ().put ("playStart", 16.0);
        this.target.setRange ("track-a", 3, 8, 4, false);
        assertEquals (List.of ("shown loopStart 8.0", "shown loopLength 4.0", "shown playStart 8.0", "shown playStop 12.0"), this.requests);

        this.requests.clear ();
        this.target.setRange ("track-a", 4, 8, 4, false);
        this.target.setRange ("track-b", 3, 8, 4, false);
        this.shown.clipTrackId = "track-b";
        this.target.setRange ("track-a", 3, 8, 4, false);
        assertEquals (List.of (), this.requests);
    }


    @Test
    void theSecondCursorFollowsTheClipShownOneConfirmedStepAtATime ()
    {
        this.target.snapshot ();
        this.target.snapshot ();
        assertEquals (List.of ("held track track-a", "held track pinned true"), this.requests);
        this.advanceHost ();
        this.target.snapshot ();
        assertEquals (List.of ("held clip 3", "held clip pinned true"), this.requests);
        this.advanceHost ();
        this.target.snapshot ();
        assertEquals (List.of (), this.requests);

        this.shown.scene = 4;
        this.target.snapshot ();
        assertEquals (List.of ("held clip 4", "held clip pinned true"), this.requests);
        this.submitted.clear ();
        this.requests.clear ();
        this.nanos += SECOND;
        this.target.snapshot ();
        assertEquals (List.of ("held clip 4", "held clip pinned true"), this.requests, "a lost step is asked for again");
    }


    @Test
    void aTemporaryRangeWaitsForTheSecondCursor ()
    {
        this.target.setRange ("track-a", 3, 8, 4, true);
        assertEquals (List.of (), this.requests, "it could not be restored for certain");
        assertTrue (this.target.restoreRange ());
        assertEquals (List.of (), this.requests);
    }


    @Test
    void aTemporaryRangeGivesTheClipItsOwnRangeBackWhateverIsSelected ()
    {
        this.reachClip ();
        this.target.setRange ("track-a", 3, 8, 4, true);
        assertEquals (List.of ("shown loopStart 8.0", "shown loopLength 4.0", "shown playStop 12.0", "shown playStart 8.0"), this.requests);
        this.advanceHost ();
        this.target.setRange ("track-a", 3, 16, 4, true);
        this.advanceHost ();
        this.target.snapshot ();

        this.shown.select ("track-b", 0);
        assertEquals ("track-b", this.target.snapshot ().channelId ());
        assertEquals (List.of (), this.requests, "the second cursor stays on the clip");
        assertTrue (this.target.restoreRange ());
        assertEquals (OWN_RANGE, this.requests);
        this.advanceHost ();
        assertTrue (this.target.restoreRange ());
        assertEquals (List.of (), this.requests, "there is nothing left to restore");
        this.target.snapshot ();
        assertEquals (List.of ("held track track-b", "held track pinned true"), this.requests);
    }


    @Test
    void pressingAgainBeforeBitwigShowsTheRestoredRangeKeepsIt ()
    {
        this.reachClip ();
        this.target.setRange ("track-a", 3, 8, 4, true);
        this.advanceHost ();
        this.target.restoreRange ();
        this.target.setRange ("track-a", 3, 8, 4, true);
        this.requests.clear ();
        this.target.restoreRange ();
        assertEquals (OWN_RANGE, this.requests);
    }


    @Test
    void aRangeChangedInBitwigAfterARestoreIsTheOneToRestoreNext ()
    {
        this.reachClip ();
        this.target.setRange ("track-a", 3, 8, 4, true);
        this.target.restoreRange ();
        this.advanceHost ();
        this.shown.range ().put ("loopLength", 6.0);
        this.target.setRange ("track-a", 3, 8, 4, true);
        this.advanceHost ();
        this.target.restoreRange ();
        assertEquals (List.of ("held loopStart 4.0", "held loopLength 6.0", "held playStart 0.0", "held playStop 12.0"), this.requests);
    }


    @Test
    void neverWritesOneClipsRangeToAnother ()
    {
        this.reachClip ();
        this.target.setRange ("track-a", 3, 8, 4, true);
        this.advanceHost ();
        this.held.scene = 4;
        assertFalse (this.target.restoreRange ());
        assertEquals (List.of (), this.requests);
        assertTrue (this.target.restoreRange (), "it is given up once");
    }


    /** Let the second cursor arrive on the clip shown. */
    private void reachClip ()
    {
        for (int step = 0; step < 2; step++)
        {
            this.target.snapshot ();
            this.advanceHost ();
        }
    }


    /** Bitwig carries out what it was asked for, and shows it. */
    private void advanceHost ()
    {
        this.submitted.forEach (Runnable::run);
        this.submitted.clear ();
        this.requests.clear ();
        this.nanos += SECOND;
    }


    private LauncherClipTarget createTarget ()
    {
        final ControllerHost host = proxy (ControllerHost.class, (p, method, args) -> "createCursorTrack".equals (method.getName ()) ? (Boolean.TRUE.equals (args[4]) ? this.shown : this.held).track : empty (method.getReturnType ()));
        return new LauncherClipTarget (new HostImpl (host), () -> this.nanos);
    }


    private final class FakeCursor
    {
        private final String name;
        private String trackId;
        private String clipTrackId;
        private int scene;
        private boolean exists = true;
        private final CursorTrack track;


        FakeCursor (final String name, final String trackId, final int scene)
        {
            this.name = name;
            this.select (trackId, scene);
            final ClipLauncherSlot slot = proxy (ClipLauncherSlot.class, (p, method, args) -> this.value (method.getName (), method.getReturnType ()));
            final Track clipTrack = proxy (Track.class, (p, method, args) -> "channelId".equals (method.getName ()) ? this.value (method.getReturnType (), () -> this.clipTrackId, null, null) : empty (method.getReturnType ()));
            final PinnableCursorClip clip = proxy (PinnableCursorClip.class, (p, method, args) -> switch (method.getName ())
            {
                case "getTrack" -> clipTrack;
                case "clipLauncherSlot" -> slot;
                case "isPinned" -> this.value (method.getReturnType (), () -> Boolean.FALSE, "clip pinned", null);
                case "selectClip" -> this.submit ("clip " + LauncherClipTargetTest.this.shown.scene, () -> this.select (this.trackId, LauncherClipTargetTest.this.shown.scene));
                default -> this.value (method.getName (), method.getReturnType ());
            });
            this.track = proxy (CursorTrack.class, (p, method, args) -> switch (method.getName ())
            {
                case "createLauncherCursorClip" -> clip;
                case "isPinned" -> this.value (method.getReturnType (), () -> Boolean.FALSE, "track pinned", null);
                case "selectChannel" -> this.submit ("track " + LauncherClipTargetTest.this.shown.trackId, () -> this.select (LauncherClipTargetTest.this.shown.trackId, -1));
                default -> this.value (method.getName (), method.getReturnType ());
            });
        }


        void select (final String trackId, final int scene)
        {
            this.trackId = trackId;
            this.clipTrackId = trackId;
            this.scene = scene;
        }


        /** The range of the clip this cursor is on; two cursors on one clip share it. */
        Map<String, Double> range ()
        {
            return LauncherClipTargetTest.this.clips.computeIfAbsent (this.trackId + "/" + this.scene, key -> new HashMap<> (Map.of ("loopStart", 4.0, "loopLength", 8.0, "playStart", 0.0, "playStop", 12.0)));
        }


        private Object submit (final String request, final Runnable action)
        {
            LauncherClipTargetTest.this.requests.add (this.name + " " + request);
            LauncherClipTargetTest.this.submitted.add (action);
            return null;
        }


        private Object value (final String name, final Class<?> type)
        {
            final LauncherClipTargetTest test = LauncherClipTargetTest.this;
            return switch (name)
            {
                case "channelId" -> this.value (type, () -> this.trackId, null, null);
                case "sceneIndex" -> this.value (type, () -> Integer.valueOf (this.scene), null, null);
                case "exists" -> this.value (type, () -> Boolean.valueOf (this.exists), null, null);
                case "isPlaying" -> this.value (type, () -> Boolean.valueOf (test.playing), null, null);
                case "isLoopEnabled" -> this.value (type, () -> Boolean.TRUE, "loopEnabled", null);
                case "getLoopStart" -> this.rangeValue (type, "loopStart");
                case "getLoopLength" -> this.rangeValue (type, "loopLength");
                case "getPlayStart" -> this.rangeValue (type, "playStart");
                case "getPlayStop" -> this.rangeValue (type, "playStop");
                case "launcherClipProgress" -> this.value (type, () -> Double.valueOf (test.progress), null, null);
                case "launcherClipLoopCount" -> this.value (type, () -> Integer.valueOf (test.loopCount), null, null);
                case "color" -> proxy (type, (p, method, args) -> "red".equals (method.getName ()) ? (Object) Float.valueOf (1) : empty (method.getReturnType ()));
                default -> empty (type);
            };
        }


        private Object rangeValue (final Class<?> type, final String name)
        {
            return this.value (type, () -> this.range ().get (name), name, value -> this.range ().put (name, (Double) value));
        }


        /** A host value; setting it submits a request and changes nothing yet. */
        private <T> T value (final Class<T> type, final Supplier<Object> read, final String name, final Consumer<Object> write)
        {
            return proxy (type, (p, method, args) -> {
                if ("set".equals (method.getName ()))
                    return this.submit (name + " " + args[0], () -> {
                        if (write != null)
                            write.accept (args[0]);
                    });
                return "get".equals (method.getName ()) ? read.get () : empty (method.getReturnType ());
            });
        }
    }
}
