// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.*;
import de.mossgrabers.pull.core.view.*;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/** Drives the production gesture router; the clip changes only when a test advances the host. */
class ClipLengthViewTest
{
    private static final RgbColor BLUE = new RgbColor (0, 85, 255);
    private static final RgbColor GREEN = new RgbColor (0, 89, 0);
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final ControlId BARS = PushControlIds.button ("SCENE1");
    private static final ControlId BEATS = PushControlIds.button ("SCENE2");
    private static final ControlId SIXTEENTHS = PushControlIds.button ("SCENE3");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final List<CoreEffect> RESTORE = List.of (new RestoreLauncherClipRangeEffect ());

    @Test
    void drawsTheLoopFromTheTopLeftAndWrapsToTheRowBelow ()
    {
        final Fixture f = new Fixture ();
        f.loop (6 * 4, 4 * 4);
        assertEquals (Set.of (6, 7, 8, 9), f.lit (BLUE));
        assertEquals (Set.of (), f.lit (GREEN));
    }

    @Test
    void thePlayingBarIsGreenForItsFirstHalfFromLaterHostProgressEvenWhenTheClipWasAlreadyRunning ()
    {
        final Fixture f = new Fixture ();
        f.loop (4, 16);
        f.playing = true;
        f.loopCount = 7;
        f.progress = 0;
        assertEquals (Set.of (1), f.lit (GREEN));
        assertEquals (Set.of (2, 3, 4), f.lit (BLUE));
        f.progress = 7 / 64.0;
        assertEquals (Set.of (1), f.lit (GREEN));
        f.progress = 8 / 64.0;
        assertEquals (Set.of (), f.lit (GREEN), "the second half of the bar");
        assertEquals (Set.of (1, 2, 3, 4), f.lit (BLUE));
        f.progress = 15 / 64.0;
        assertEquals (Set.of (), f.lit (GREEN));
        f.progress = 16 / 64.0;
        assertEquals (Set.of (2), f.lit (GREEN));
    }

    @Test
    void thePlayingPadStaysGreenWhenProgressStepsAreTooCoarseToPulse ()
    {
        final Fixture f = new Fixture ();
        f.playing = true;
        f.loop (0, 32 * 4);
        f.progress = 3 / 64.0;
        assertEquals (Set.of (), f.lit (GREEN), "two steps in a bar are enough");
        f.loop (0, 48 * 4);
        f.progress = 2 / 64.0;
        assertEquals (Set.of (1), f.lit (GREEN), "the only step in this bar is in its second half");
        f.loopEnabled = false;
        assertEquals (Set.of (1), f.lit (GREEN));
    }

    @Test
    void sceneKeysChooseTheGridAndThePulseKeepsUpWithIt ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 8);
        f.playing = true;
        f.progress = 0.5;
        assertEquals (Set.of (1), f.lit (GREEN));

        assertEquals (List.of (new ShowHostNotificationEffect ("1/4")), f.edge (BEATS, true));
        f.edge (BEATS, false);
        assertEquals (Set.of (4), f.lit (GREEN));
        assertEquals (Set.of (0, 1, 2, 3, 5, 6, 7), f.lit (BLUE));
        f.progress = 0.5 + 4 / 64.0;
        assertEquals (Set.of (), f.lit (GREEN), "the second half of the beat");

        assertEquals (List.of (new ShowHostNotificationEffect ("1/16")), f.edge (SIXTEENTHS, true));
        f.edge (SIXTEENTHS, false);
        assertEquals (Set.of (18), f.lit (GREEN));
        f.progress += 1 / 64.0;
        assertEquals (Set.of (18), f.lit (GREEN), "a sixteenth is too short to pulse");
        assertEquals (31, f.lit (BLUE).size ());

        assertEquals (List.of (), f.edge (PushControlIds.button ("SCENE4"), true));
        assertEquals (List.of (new ShowHostNotificationEffect ("1/1")), f.edge (BARS, true));
        final var lights = f.render ().desiredOutput ().lights ();
        assertEquals (new RgbColor (255, 84, 0), lights.get (BARS));
        assertEquals (new RgbColor (89, 29, 0), lights.get (BEATS));
        assertEquals (OFF, lights.get (PushControlIds.button ("SCENE4")));
    }

    @Test
    void showsNoPlayingPadWhileThisClipIsNotPlayingOrPlaysPastTheGrid ()
    {
        final Fixture f = new Fixture ();
        f.loop (4, 16);
        f.progress = 0.25;
        assertEquals (Set.of (), f.lit (GREEN), "another clip may be the one with this progress");
        f.playing = true;
        assertEquals (Set.of (2), f.lit (GREEN));
        f.transportPlaying = false;
        assertEquals (Set.of (), f.lit (GREEN));
        f.transportPlaying = true;
        f.loop (0, 1000);
        f.progress = 0.75;
        assertEquals (Set.of (), f.lit (GREEN), "a position past the last pad has no pad");
    }

    @Test
    void anIntroBeforeTheLoopIsPartOfTheProgressOnEveryRepeat ()
    {
        final Fixture f = new Fixture ();
        f.loop (16, 8);
        f.playStart = 8;
        f.playing = true;
        f.progress = 0;
        assertEquals (Set.of (2), f.lit (GREEN));
        f.progress = 8 / 64.0;
        assertEquals (Set.of (), f.lit (GREEN));
        assertEquals (Set.of (4, 5), f.lit (BLUE), "a bar outside the loop pulses from dark");
        f.progress = 48 / 64.0;
        assertEquals (Set.of (5), f.lit (GREEN));
        f.loopCount = 1;
        f.progress = 0.5;
        assertEquals (Set.of (4), f.lit (GREEN), "the first repeat begins at the loop start");
        assertEquals (Set.of (5), f.lit (BLUE));
    }

    @Test
    void progressRoundedDownBelowTheLoopStillMarksTheLoopStart ()
    {
        final Fixture f = new Fixture ();
        f.loop (4, 8);
        f.playStart = -5;
        f.playing = true;
        f.loopCount = 1;
        f.progress = 33 / 64.0;
        assertEquals (Set.of (1), f.lit (GREEN));
    }

    @Test
    void aClipThatStartsInsideItsLoopShowsNoPadBeforeItsStart ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 16);
        f.playStart = 8;
        f.playing = true;
        f.progress = 0;
        assertEquals (Set.of (), f.lit (GREEN), "just launched, no step played yet");
        f.progress = 0.5;
        assertEquals (Set.of (2), f.lit (GREEN));
        f.loopCount = 1;
        f.progress = 0;
        assertEquals (Set.of (0), f.lit (GREEN));
    }

    @Test
    void aClipWithoutLoopPlaysFromItsPlayStart ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 16);
        f.loopEnabled = false;
        f.playStart = 8;
        f.playStop = 16;
        f.playing = true;
        f.progress = 0.5;
        assertEquals (Set.of (3), f.lit (GREEN));
    }

    @Test
    void aHeldPadAndAnotherPadChooseTheRangeAndOnlyReadbackRedrawsIt ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 4);
        assertEquals (List.of (), f.edge (pad (5), true));
        assertEquals (List.of (), f.edge (pad (2), true));
        assertEquals (List.of (f.range (8, 16)), f.edge (pad (2), false));
        assertEquals (Set.of (0), f.lit (BLUE), "the request is not the clip's range yet");
        f.loop (8, 16);
        assertEquals (Set.of (2, 3, 4, 5), f.lit (BLUE));

        f.edge (pad (6), true);
        assertEquals (List.of (f.range (20, 8)), f.edge (pad (6), false), "the held pad stays one end");
        assertEquals (List.of (), f.edge (pad (5), false), "it already chose a range");
        f.edge (pad (9), true);
        assertEquals (List.of (f.range (36, 4)), f.edge (pad (9), false), "one pad alone is a range too");
    }

    @Test
    void aPadLeftOverAfterTheHeldPadWasReleasedChangesNothing ()
    {
        final Fixture f = new Fixture ();
        f.edge (pad (1), true);
        f.edge (pad (3), true);
        assertEquals (List.of (f.range (4, 4)), f.edge (pad (1), false));
        assertEquals (List.of (), f.edge (pad (3), false));
    }

    @Test
    void anotherClipCancelsTheGestureInsteadOfReceivingIt ()
    {
        for (final boolean track: List.of (true, false))
        {
            final Fixture f = new Fixture ();
            f.edge (pad (1), true);
            if (track) f.channelId = "other"; else f.sceneIndex++;
            assertEquals (List.of (), f.edge (pad (4), true));
            assertEquals (List.of (), f.edge (pad (1), false));
            assertEquals (List.of (f.range (16, 4)), f.edge (pad (4), false), "a press on the new clip is its own gesture");
        }
    }

    @Test
    void aPadWithShiftLoopsItsPartUntilReleased ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 16);
        f.playing = true;
        f.edge (SHIFT, true);
        assertEquals (List.of (f.temporary (4, 4)), f.edge (pad (1), true));
        f.edge (SHIFT, false);
        assertEquals (Set.of (1, 2, 3), f.lit (BLUE), "only the host changes the clip");
        f.loop (4, 4);
        assertEquals (Set.of (1), f.lit (GREEN));
        assertEquals (Set.of (), f.lit (BLUE));
        assertEquals (RESTORE, f.edge (pad (1), false), "Shift may go first");

        f.loop (0, 16);
        assertEquals (List.of (), f.edge (pad (2), true));
        assertEquals (List.of (f.range (8, 4)), f.edge (pad (2), false), "without Shift the range stays");
    }

    @Test
    void theLastPadPressedWithShiftIsTheOneThatLoops ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 16);
        f.playing = true;
        f.edge (SHIFT, true);
        f.edge (pad (1), true);
        assertEquals (List.of (f.temporary (8, 4)), f.edge (pad (2), true));
        assertEquals (List.of (), f.edge (pad (1), false));
        f.edge (SHIFT, false);
        assertEquals (List.of (), f.edge (pad (3), true));
        assertEquals (List.of (), f.edge (pad (3), false), "no range is chosen while a pad loops");
        assertEquals (RESTORE, f.edge (pad (2), false));
    }

    @Test
    void shiftDoesNothingWithoutAPlayingLoopOrDuringARangeGesture ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 16);
        f.edge (SHIFT, true);
        assertEquals (List.of (), f.edge (pad (1), true), "the clip is stopped");
        assertEquals (List.of (), f.edge (pad (1), false));
        f.playing = true;
        f.transportPlaying = false;
        assertEquals (List.of (), f.edge (pad (1), true));
        f.edge (pad (1), false);
        f.transportPlaying = true;
        f.loopEnabled = false;
        assertEquals (List.of (), f.edge (pad (1), true));
        f.edge (pad (1), false);
        f.loopEnabled = true;

        f.edge (SHIFT, false);
        f.edge (pad (0), true);
        f.edge (SHIFT, true);
        assertEquals (List.of (), f.edge (pad (1), true));
        assertEquals (List.of (f.range (0, 8)), f.edge (pad (1), false));
    }

    @Test
    void losingTheClipRestoresItAtOnce ()
    {
        final Fixture f = new Fixture ();
        f.loop (0, 16);
        f.playing = true;
        f.edge (SHIFT, true);
        f.edge (pad (1), true);
        f.channelId = "other";
        assertEquals (RESTORE, f.render ().effects ());
        assertEquals (List.of (), f.edge (pad (1), false));
        assertEquals (List.of (f.temporary (4, 4)), f.edge (pad (1), true));
    }

    @Test
    void withoutAClipPadsAreDarkAndDoNothing ()
    {
        final Fixture f = new Fixture ();
        f.channelId = "";
        assertEquals (List.of (), f.edge (pad (1), true));
        assertEquals (List.of (), f.edge (pad (1), false));
        assertEquals (64, f.lit (OFF).size ());
    }

    @Test
    void aPadCoversTheWholeBarInOddMeters ()
    {
        final Fixture f = new Fixture ();
        f.numerator = 7;
        f.denominator = 8;
        f.edge (pad (2), true);
        assertEquals (List.of (f.range (7, 3.5)), f.edge (pad (2), false));
    }

    /** The pad for a position in playing order, from the top left. */
    private static ControlId pad (final int position)
    {
        return PushControlIds.pad ((7 - position / 8) * 8 + position % 8 + 1);
    }

    private static final class Fixture
    {
        final RoutedWorkspace workspace = new RoutedWorkspace (CompiledWorkspace.compile ("Clip Length", List.of (new ClipLengthView ())));
        final Set<ControlId> pressed = new HashSet<> ();
        long sequence = 1;
        String channelId = "audio";
        int sceneIndex = 3;
        int numerator = 4;
        int denominator = 4;
        boolean loopEnabled = true;
        double loopStart;
        double loopLength = 4;
        double playStart;
        double playStop = 4;
        boolean transportPlaying = true;
        boolean playing;
        double progress;
        int loopCount;

        Fixture () { this.workspace.start (this.snapshot ()); }

        /** Advance the host to this range. */
        void loop (final double start, final double length)
        {
            this.loopStart = start;
            this.loopLength = length;
            this.playStart = start;
            this.playStop = start + length;
        }

        SetLauncherClipRangeEffect range (final double start, final double length)
        {
            return new SetLauncherClipRangeEffect (this.channelId, this.sceneIndex, start, length, false);
        }

        SetLauncherClipRangeEffect temporary (final double start, final double length)
        {
            return new SetLauncherClipRangeEffect (this.channelId, this.sceneIndex, start, length, true);
        }

        List<CoreEffect> edge (final ControlId control, final boolean down)
        {
            if (down) this.pressed.add (control); else this.pressed.remove (control);
            this.sequence++;
            return this.workspace.handle (new ControllerInputEvent (this.sequence, this.sequence, control,
                control.value ().startsWith ("push.pad.") ? InputKind.PAD : InputKind.BUTTON, down ? InputPhase.BEGIN : InputPhase.END, down ? 100 : 0), this.snapshot ()).effects ();
        }

        CoreResult render ()
        {
            this.sequence++;
            return this.workspace.handle (new SnapshotChangedEvent (this.sequence, this.sequence), this.snapshot ());
        }

        Set<Integer> lit (final RgbColor color)
        {
            final var lights = this.render ().desiredOutput ().lights ();
            return IntStream.range (0, 64).filter (position -> color.equals (lights.get (pad (position)))).boxed ().collect (java.util.stream.Collectors.toSet ());
        }

        ControllerSnapshot snapshot ()
        {
            final var e = ControllerBridgeSnapshot.empty ();
            final var transport = new TransportSnapshot (true, true, this.transportPlaying, false, false, false, false, false, false, 120, 0, this.numerator, this.denominator);
            final var clip = this.channelId.isEmpty () ? LauncherClipSnapshot.empty () : new LauncherClipSnapshot (this.channelId, this.sceneIndex, BLUE, this.loopEnabled, this.loopStart, this.loopLength, this.playStart, this.playStop, this.playing, this.progress, this.loopCount);
            final var bridge = new ControllerBridgeSnapshot (transport, e.selectedTrack (), e.sessionBank (), e.layout (), e.noteView (), e.noteRepeat (), e.drum (), e.parameters (), e.controllerMappingFeedback (), e.master (), e.project (), e.automation (), e.encoderConfiguration (), e.currentTrackBank (), e.transportSettings (), e.controllerSettings (), e.applicationUi (), e.controllerPages (), e.browser (), e.controllerHardware (), e.pageDisplay (), e.selectedDevice (), e.deviceLayers (), clip);
            return new ControllerSnapshot (this.sequence, this.sequence, new ShellCapabilities (Map.of ()), bridge, ClipCatalogSnapshot.empty (), Map.of (), Map.of (), Optional.empty (), this.pressed, Set.of ());
        }
    }
}
