// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot.Progress;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot.Target;
import de.mossgrabers.pull.core.api.effect.SetLauncherClipRangeEffect;
import de.mossgrabers.pull.core.api.effect.ShowHostNotificationEffect;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The ordinary Note composition, routed pad/scene edges and complete desired light frames. */
class ClipTimelineTest
{
    private static final Target A = new Target ("project", "audio", 0, 1);
    private static final Target B = new Target ("project", "audio", 1, 2);
    private static final RgbColor TEAL = new RgbColor (0, 135, 128);
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final ControlId FIRST = PushControlIds.pad (57);
    private static final ControlId SECOND = PushControlIds.pad (58);
    private static final ControlId FINE = PushControlIds.button ("SCENE3");

    @Test
    void selectedAudioOwnsSilentPadAndSceneRoutesAndOnlyPulsesOnFreshSlotProgress ()
    {
        final var host = start (clip (A, 8, 14, 0));
        final var out = host.effects ();
        assertTrue (out.desiredBridgeSubscriptions ().includes (BridgeSubscription.LAUNCHER_CLIP));
        assertEquals (InputRouteMode.EXCLUSIVE, out.desiredInputRoutes ().modeOrNull (FIRST, InputKind.PAD));
        assertEquals (InputRouteMode.EXCLUSIVE, out.desiredInputRoutes ().modeOrNull (FINE, InputKind.BUTTON));
        assertEquals (DesiredNoteInputTranslation.silent (), out.desiredNotePerformance ().translation ());
        assertFalse (out.desiredNoteInputRoute ().active ());
        assertEquals (TEAL, light (host, FIRST));
        host.controllerTick ();
        assertEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (A, 8, 15, 0)));
        assertNotEquals (TEAL, light (host, FIRST));
        assertEquals (TEAL, light (host, SECOND));
        host.bridge (bridge (clip (A, 8, 16, 0)));
        assertEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (A, 8, 32, 0)));
        assertNotEquals (TEAL, light (host, SECOND));
        host.bridge (bridge (clip (A, 8, 63, 0)));
        host.bridge (bridge (clip (A, 8, 0, 1)));
        assertNotEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (B, 8, 0, 1)));
        assertEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (B, 8, 1, 1)));
        assertNotEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (B, 8, -1, 0)));
        assertEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (LauncherClipSnapshot.empty ()));
        assertEquals (OFF, light (host, FIRST));
    }

    @Test
    void sixteenthGridDistinguishesPulsesFromSolidMarkersAndAmbiguousSteps ()
    {
        final var host = start (clip (A, 8, 0, 0));
        host.controllerButton (FINE, true);
        host.controllerButton (FINE, false);
        assertEquals (List.of (new ShowHostNotificationEffect ("1/16")), host.effects ().executionOrder ());
        host.bridge (bridge (clip (A, 8, 2, 0)));
        assertNotEquals (TEAL, light (host, SECOND));
        host.bridge (bridge (clip (A, 8, 3, 0)));
        assertEquals (TEAL, light (host, SECOND));
        host.bridge (bridge (clip (A, 16, 0, 0)));
        for (int step = 1; step <= 64; step++)
        {
            host.bridge (bridge (clip (A, 16, step % 64, step / 64)));
            assertEquals (1, changedPads (host));
        }
        host.bridge (bridge (clip (A, 12, 0, 0)));
        host.bridge (bridge (clip (A, 12, 1, 0))); // 3/4 through 1 1/2 pads
        assertEquals (0, changedPads (host));
        host.bridge (bridge (clip (A, 32, 0, 0)));
        host.bridge (bridge (clip (A, 32, 1, 0)));
        assertEquals (0, changedPads (host));
    }

    @Test
    void splitWrapNotificationsAndRelaunchWaitForConsistentMovement ()
    {
        final var host = start (clip (A, 16, 62, 0));
        host.controllerButton (FINE, true);
        host.controllerButton (FINE, false);
        host.bridge (bridge (clip (A, 16, 63, 0)));
        assertNotEquals (TEAL, light (host, PushControlIds.pad (8)));

        // Progress wraps before the counter catches up. A repeated sample isn't a new step.
        host.bridge (bridge (clip (A, 16, 0, 0)));
        assertEquals (0, changedPads (host));
        host.controllerTick ();
        assertEquals (0, changedPads (host));
        host.bridge (bridge (clip (A, 16, 0, 1)));
        assertNotEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (A, 16, 1, 1)));
        assertNotEquals (TEAL, light (host, SECOND));

        // The counter arrives first on the next wrap.
        host.bridge (bridge (clip (A, 16, 62, 1)));
        host.bridge (bridge (clip (A, 16, 62, 2)));
        assertNotEquals (TEAL, light (host, PushControlIds.pad (7)));
        host.bridge (bridge (clip (A, 16, 63, 2)));
        assertNotEquals (TEAL, light (host, PushControlIds.pad (8)));
        host.bridge (bridge (clip (A, 16, 0, 2)));
        assertNotEquals (TEAL, light (host, FIRST));
        host.bridge (bridge (clip (A, 16, 2, 2)));
        assertEquals (1, changedPads (host));

        host.bridge (bridge (clip (A, 16, 0, 0)));
        assertEquals (0, changedPads (host));
        host.bridge (bridge (clip (A, 16, 1, 0)));
        assertNotEquals (TEAL, light (host, SECOND));
    }

    @Test
    void rangeRequestNeedsLaterReadbackAndHeldPadCannotFollowSelection ()
    {
        final var host = start (clip (A, 16, -1, 0));
        host.controllerPad (SECOND, true);
        host.controllerPad (FIRST, true);
        host.controllerPad (FIRST, false);
        host.controllerPad (SECOND, false);
        assertEquals (List.of (new SetLauncherClipRangeEffect (A, 0, 8)), host.effects ().executionOrder ());
        assertEquals (TEAL, light (host, PushControlIds.pad (59)));
        host.bridge (bridge (clip (A, 8, -1, 0)));
        assertEquals (OFF, light (host, PushControlIds.pad (59)));
        host.controllerPad (FIRST, true);
        host.bridge (bridge (clip (B, 8, -1, 0)));
        host.bridge (bridge (clip (A, 8, -1, 0)));
        host.controllerPad (FIRST, false);
        assertEquals (1, host.effects ().executionOrder ().size ());
        host.controllerPad (SECOND, true);
        host.controllerPad (SECOND, false);
        assertEquals (new SetLauncherClipRangeEffect (A, 4, 4), host.effects ().executionOrder ().getLast ());
    }

    @Test
    void offsetLoopUsesClipCoordinatesAndUncertainFirstPassAndOneShotsStaySteady ()
    {
        final var host = start (clip (A, 8, 2, 0));
        for (int step = 0; step < 3; step++)
        {
            final var progress = Optional.of (new Progress (step, 0));
            host.bridge (bridge (new LauncherClipSnapshot (Optional.of (A), 2, 12, true, 4, 8, TEAL, progress)));
            assertEquals (0, changedPads (host));
        }
        for (int step = 0; step < 3; step++)
        {
            host.bridge (bridge (new LauncherClipSnapshot (Optional.of (A), 4, 12, false, 4, 8, TEAL, Optional.of (new Progress (step, 0)))));
            assertEquals (0, changedPads (host));
        }
        for (int step = 0; step < 2; step++)
            host.bridge (bridge (new LauncherClipSnapshot (Optional.of (A), 4, 12, true, 4, 8, TEAL, Optional.of (new Progress (step, 0)))));
        assertEquals (OFF, light (host, FIRST));
        assertNotEquals (TEAL, light (host, SECOND));
        assertEquals (1, changedPads (host));
    }

    @Test
    void changedResolutionAndLeavingNoteBothCancelHeldEdits ()
    {
        final var host = start (clip (A, 8, -1, 0));
        host.controllerPad (FIRST, true);
        host.controllerButton (FINE, true);
        host.controllerButton (FINE, false);
        host.controllerPad (FIRST, false);
        host.controllerPad (SECOND, true);
        host.controllerButton (PushControlIds.button ("SESSION"), true);
        assertFalse (host.effects ().desiredBridgeSubscriptions ().includes (BridgeSubscription.LAUNCHER_CLIP));
        host.controllerPad (SECOND, false);
        assertTrue (host.effects ().executionOrder ().stream ().noneMatch (SetLauncherClipRangeEffect.class::isInstance));
    }

    private static long changedPads (final FakeCoreHost host)
    {
        return java.util.stream.IntStream.rangeClosed (1, 64).mapToObj (PushControlIds::pad).map (id -> light (host, id))
            .filter (color -> !color.equals (TEAL) && !color.equals (OFF)).count ();
    }

    private static RgbColor light (final FakeCoreHost host, final ControlId control)
    {
        return Objects.requireNonNull (host.effects ().desiredOutput ().lights ().get (control));
    }

    private static FakeCoreHost start (final LauncherClipSnapshot clip)
    {
        final var provider = new PullCoreProvider ();
        final var host = new FakeCoreHost (provider.create (), provider.descriptor ().requiredCapabilities (), ClipCatalogSnapshot.empty (), Map.of (), Set.of ());
        host.initialBridge (bridge (clip));
        host.resumeOrdinaryWorkspace ();
        return host;
    }

    private static LauncherClipSnapshot clip (final Target target, final int beats, final int step, final int loops)
    {
        return new LauncherClipSnapshot (Optional.of (target), 0, beats, true, 0, beats, TEAL, step < 0 ? Optional.empty () : Optional.of (new Progress (step, loops)));
    }

    private static ControllerBridgeSnapshot bridge (final LauncherClipSnapshot clip)
    {
        final var transport = new TransportSnapshot (true, true, true, false, false, false, false, false, false, 120, 37, 4, 4);
        final var audio = new TrackSnapshot ("audio", "Audio", 0, TrackType.AUDIO, true, true, false, false, true, true, false, TrackMonitorMode.OFF, false, false, false, false, true, TEAL);
        final var layout = new ControllerLayoutSnapshot (1, "CLIP_LENGTH", "TRACK", false, false, 0, GridPressureConfiguration.OFF, DesiredNoteInputTranslation.silent ());
        final var note = new NoteViewSnapshot ("audio", 0, ControllerNoteView.CLIP_LENGTH, false);
        final var b = ControllerBridgeSnapshot.empty ();
        return new ControllerBridgeSnapshot (transport, audio, b.sessionBank (), layout, note, b.noteRepeat (), b.drum (), b.parameters (),
            b.controllerMappingFeedback (), b.master (), b.project (), b.automation (), b.encoderConfiguration (), b.currentTrackBank (),
            b.transportSettings (), b.controllerSettings (), b.applicationUi (), b.controllerPages (), b.browser (), b.controllerHardware (), b.pageDisplay (), clip);
    }
}
