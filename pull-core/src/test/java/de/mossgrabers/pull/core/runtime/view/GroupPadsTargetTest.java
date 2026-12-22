// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.testing.TestTrack;
import de.mossgrabers.pull.core.api.TrackType;
import de.mossgrabers.pull.core.api.ClipCatalogSnapshot;
import de.mossgrabers.pull.core.api.ControllerBridgeSnapshot;
import de.mossgrabers.pull.core.api.ControllerLayoutSnapshot;
import de.mossgrabers.pull.core.api.ControllerNoteView;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DesiredNoteInputRoute;
import de.mossgrabers.pull.core.api.DesiredPadsTarget;
import de.mossgrabers.pull.core.api.DrumContextSnapshot;
import de.mossgrabers.pull.core.api.DrumPadSnapshot;
import de.mossgrabers.pull.core.api.GridPressureConfiguration;
import de.mossgrabers.pull.core.api.GroupChildrenSnapshot;
import de.mossgrabers.pull.core.api.MasterSnapshot;
import de.mossgrabers.pull.core.api.NoteRepeatSnapshot;
import de.mossgrabers.pull.core.api.NoteViewSnapshot;
import de.mossgrabers.pull.core.api.ParameterBridgeSnapshot;
import de.mossgrabers.pull.core.api.ProjectSnapshot;
import de.mossgrabers.pull.core.api.ShellCapabilities;
import de.mossgrabers.pull.core.api.TrackMonitorMode;
import de.mossgrabers.pull.core.api.TransportSnapshot;
import de.mossgrabers.pull.core.api.output.RgbColor;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;


/**
 * Which track the pads address while a group is selected. The shell reports the group's children
 * and, separately, the track it has engaged; these tests keep the request, the engaged track and
 * the drum state apart so that asking for a child is never taken as having it.
 */
class GroupPadsTargetTest
{
    private static final RgbColor WHITE = new RgbColor (255, 255, 255);
    private static final GroupChildrenSnapshot.Child AUDIO = new GroupChildrenSnapshot.Child ("audio", false, false);
    private static final GroupChildrenSnapshot.Child SYNTH = new GroupChildrenSnapshot.Child ("synth", true, false);
    private static final GroupChildrenSnapshot.Child DRUMS = new GroupChildrenSnapshot.Child ("drums", true, true);
    private static final GroupChildrenSnapshot.Child SAMPLES = new GroupChildrenSnapshot.Child ("samples", true, true);


    @Test
    void asksForTheFirstChildThatTakesNotesAndHoldsADrumMachine ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (AUDIO, SYNTH, DRUMS, SAMPLES);

        assertEquals (new DesiredPadsTarget (7, "group", "drums"), GroupPadsTargetView.choose (fixture.snapshot ()));
    }


    @Test
    void asksForNothingWhenNoChildHoldsADrumMachine ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (AUDIO, SYNTH);

        assertEquals (DesiredPadsTarget.inactive (), GroupPadsTargetView.choose (fixture.snapshot ()));
    }


    @Test
    void asksForNothingFromChildrenReadUnderAnotherSelection ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (DRUMS);
        fixture.childrenSelectionId = "earlier-group";
        assertEquals (DesiredPadsTarget.inactive (), GroupPadsTargetView.choose (fixture.snapshot ()));

        fixture.childrenSelectionId = "group";
        fixture.childrenGeneration = 6;
        assertEquals (DesiredPadsTarget.inactive (), GroupPadsTargetView.choose (fixture.snapshot ()));
    }


    @Test
    void asksForNothingWhileAnOrdinaryTrackIsSelected ()
    {
        final Fixture fixture = new Fixture ();
        fixture.group = false;
        fixture.children = List.of (DRUMS);

        assertEquals (DesiredPadsTarget.inactive (), GroupPadsTargetView.choose (fixture.snapshot ()));
    }


    @Test
    void aRequestedChildIsNotThePadsTrackUntilTheShellEngagesIt ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (DRUMS);
        assertTrue (GroupPadsTargetView.choose (fixture.snapshot ()).active ());

        assertEquals ("group", PadsTrack.of (fixture.snapshot ()).channelId ());
        assertFalse (PadsTrack.onGroupChild (fixture.snapshot ()));
        assertFalse (DrumTarget.engaged (fixture.snapshot ()), "the group has no Drum Machine of its own");
        final ResolvedNoteViewer viewer = ResolvedNoteViewer.resolve (fixture.snapshot (), false);
        assertEquals (ControllerNoteView.NONE, viewer.layout (), "the group is not played while its child is being engaged");
        assertEquals (DesiredNoteInputRoute.disabled (), viewer.noteInputRoute ());
        assertEquals (DesiredNoteInputRoute.disabled (), ResolvedNoteViewer.resolveCompositeDrum (fixture.snapshot ()).noteInputRoute ());
    }


    @Test
    void aGroupWithoutAKitChildIsPlayedLikeAnyTrackThatTakesNotes ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (AUDIO, SYNTH);

        final ResolvedNoteViewer viewer = ResolvedNoteViewer.resolve (fixture.snapshot (), false);
        assertEquals (ControllerNoteView.PLAY, viewer.layout ());
        assertEquals (DesiredNoteInputRoute.selectedTrack (7, "group"), viewer.noteInputRoute ());
    }


    @Test
    void theEngagedChildCarriesTheDrumLayoutAndTheNoteRoute ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (DRUMS);
        fixture.engage ("drums", 3);

        final ControllerSnapshot snapshot = fixture.snapshot ();
        assertEquals ("drums", PadsTrack.of (snapshot).channelId ());
        assertTrue (PadsTrack.onGroupChild (snapshot));
        assertTrue (DrumTarget.machinesObserved (snapshot));
        final ResolvedNoteViewer viewer = ResolvedNoteViewer.resolve (snapshot, false);
        assertEquals (ControllerNoteView.DRUM_PAD, viewer.layout ());
        assertEquals (DesiredNoteInputRoute.selectedTrack (3, "drums"), viewer.noteInputRoute ());
        assertEquals (DesiredNoteInputRoute.selectedTrack (3, "drums"), ResolvedNoteViewer.resolveCompositeDrum (snapshot).noteInputRoute ());
    }


    @Test
    void drumStateReadFromAnotherTrackDoesNotCountForTheEngagedChild ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (DRUMS);
        fixture.engage ("drums", 3);

        fixture.drumTargetId = "group";
        assertFalse (DrumTarget.machinesObserved (fixture.snapshot ()));

        fixture.drumTargetId = "drums";
        fixture.drumTargetGeneration = 2;
        assertFalse (DrumTarget.machinesObserved (fixture.snapshot ()));
    }


    @Test
    void anEngagedChildWithoutAnApplicableDrumMachineGetsNoLayoutOfItsOwn ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (DRUMS);
        fixture.engage ("drums", 3);
        fixture.drumApplicable = false;

        final ResolvedNoteViewer viewer = ResolvedNoteViewer.resolve (fixture.snapshot (), false);
        assertEquals (ControllerNoteView.NONE, viewer.layout (), "a child is addressed for its Drum Machine only");
        assertEquals (DesiredNoteInputRoute.disabled (), viewer.noteInputRoute ());
    }


    @Test
    void aPadsTrackPublishedUnderAnotherSelectionIsIgnored ()
    {
        final Fixture fixture = new Fixture ();
        fixture.children = List.of (DRUMS);
        fixture.engage ("drums", 3);
        fixture.noteTargetId = "earlier-group";

        assertEquals ("group", PadsTrack.of (fixture.snapshot ()).channelId ());
        assertFalse (DrumTarget.machinesObserved (fixture.snapshot ()), "the child's drum state is not the group's");
        assertEquals (DesiredNoteInputRoute.disabled (), ResolvedNoteViewer.resolve (fixture.snapshot (), false).noteInputRoute ());
    }


    private static final class Fixture
    {
        private boolean group = true;
        private List<GroupChildrenSnapshot.Child> children = List.of ();
        private String childrenSelectionId = "group";
        private long childrenGeneration = 7;
        private String noteTargetId = "group";
        private TrackSnapshot padsTrack = TrackSnapshot.empty ();
        private boolean drumApplicable;
        private String drumTargetId = "";
        private long drumTargetGeneration;


        /** The shell reports the child as the pads track, with drum state read from it. */
        private void engage (final String childId, final long padsGeneration)
        {
            this.padsTrack = track (padsGeneration, childId, false, true);
            this.drumApplicable = true;
            this.drumTargetId = childId;
            this.drumTargetGeneration = padsGeneration;
        }


        private ControllerSnapshot snapshot ()
        {
            // Bitwig reports that a group takes notes. The Drum controller is engaged only on a track with a Drum Machine.
            final TrackSnapshot selected = track (7, "group", this.group, true);
            final ControllerLayoutSnapshot layout = new ControllerLayoutSnapshot (1, "DRUM_PAD", "TRACK", true, this.drumApplicable, 36, GridPressureConfiguration.OFF);
            final NoteViewSnapshot note = new NoteViewSnapshot (7, this.noteTargetId, 0, ControllerNoteView.NONE, this.drumApplicable, false, this.padsTrack,
                new GroupChildrenSnapshot (this.childrenGeneration, this.childrenSelectionId, this.children));
            final DrumPadSnapshot pad = new DrumPadSnapshot (0, 36, "pad-a", true, "Kick", WHITE, true, true, false, false, false, 0.5, 0.5, 0);
            final DrumContextSnapshot drum = this.drumTargetId.isEmpty () ? DrumContextSnapshot.empty () : new DrumContextSnapshot (1, this.drumTargetGeneration, this.drumTargetId, "kit", true, 36, List.of (pad));
            final ControllerBridgeSnapshot bridge = new ControllerBridgeSnapshot (TransportSnapshot.empty (), selected, layout, note, NoteRepeatSnapshot.empty (), drum, ParameterBridgeSnapshot.empty (), MasterSnapshot.empty (), ProjectSnapshot.empty ());
            return new ControllerSnapshot (1, 1, ShellCapabilities.empty (), bridge, ClipCatalogSnapshot.empty (), Map.of (), Map.of (), Optional.empty (), Set.of (), Set.of ());
        }


        private static TrackSnapshot track (final long generation, final String id, final boolean group, final boolean canHoldNotes)
        {
            return TestTrack.track (id).generation (generation).type (group ? TrackType.GROUP : TrackType.INSTRUMENT).holds (canHoldNotes, false).selected (true).monitor (TrackMonitorMode.AUTO, false).color (WHITE).build ();
        }
    }
}
