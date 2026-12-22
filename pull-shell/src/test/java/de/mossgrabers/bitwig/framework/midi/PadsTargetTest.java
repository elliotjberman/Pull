// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.midi;

import static de.mossgrabers.pull.shell.testing.TestProxies.proxy;
import static de.mossgrabers.pull.shell.testing.TestProxies.relaxedProxy;
import static de.mossgrabers.pull.shell.testing.TestProxies.relaxedValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bitwig.extension.controller.api.BooleanValue;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.NoteInput;
import com.bitwig.extension.controller.api.SettableBooleanValue;
import com.bitwig.extension.controller.api.StringValue;
import com.bitwig.extension.controller.api.Track;

import de.mossgrabers.bitwig.framework.daw.HostImpl;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;


/**
 * The pads target over a selected track and a group-child proxy. Whether the child is engaged is
 * an input here; the target only reads it.
 */
class PadsTargetTest
{
    @Test
    void addressesTheSelectedTrackUntilTheChildIsEngaged ()
    {
        final Fixture fixture = new Fixture ();

        assertEquals ("group", fixture.pads.getChannelID ());
        assertFalse (fixture.pads.canHoldNotes ());
        assertEquals ("group", fixture.pads.snapshot ().channelId ());

        fixture.childEngaged.set (true);

        assertEquals ("drums", fixture.pads.getChannelID ());
        assertTrue (fixture.pads.canHoldNotes ());
        assertEquals ("drums", fixture.pads.snapshot ().channelId ());
        assertEquals (fixture.pads.getGeneration (), fixture.pads.snapshot ().generation ());
    }


    @Test
    void theSelectedTrackKeepsItsOwnGenerationAndEveryEngagementTakesANewOne ()
    {
        final Fixture fixture = new Fixture ();
        final long selected = fixture.pads.getGeneration ();
        assertEquals (fixture.selection.getGeneration (), selected, "an ordinary track has one identity everywhere");

        final List<Long> engaged = new ArrayList<> ();
        fixture.childEngaged.set (true);
        engaged.add (Long.valueOf (fixture.pads.getGeneration ()));
        assertEquals (engaged.get (0), Long.valueOf (fixture.pads.getGeneration ()), "an unchanged target keeps its generation");
        fixture.childId.set ("samples");
        engaged.add (Long.valueOf (fixture.pads.getGeneration ()));

        fixture.childEngaged.set (false);
        assertEquals (selected, fixture.pads.getGeneration ());

        fixture.childEngaged.set (true);
        engaged.add (Long.valueOf (fixture.pads.getGeneration ()));

        assertEquals (3, engaged.stream ().distinct ().count (), "an identity captured during one engagement never matches a later one: " + engaged);
        assertTrue (engaged.stream ().allMatch (generation -> generation.longValue () > PadsTarget.CHILD_GENERATIONS), "nor any selection generation");
        assertNotEquals (0L, selected);
    }


    @Test
    void theNoteInputIsAttachedToTheAddressedSideOnly ()
    {
        final Fixture fixture = new Fixture ();

        fixture.pads.submitNoteInputRoute (true);
        fixture.pads.submitNoteInputRoute (true);
        assertEquals (List.of ("attach group"), fixture.routes);

        // The child becomes the target while the input is still on the group; the lifecycle
        // owner releases and attaches again, and each call leaves only the addressed side attached.
        fixture.childEngaged.set (true);
        fixture.pads.submitNoteInputRoute (false);
        assertEquals (List.of ("attach group", "detach group"), fixture.routes);
        fixture.pads.submitNoteInputRoute (true);
        assertEquals (List.of ("attach group", "detach group", "attach drums"), fixture.routes);

        fixture.childEngaged.set (false);
        fixture.pads.submitNoteInputRoute (true);
        assertEquals (List.of ("attach group", "detach group", "attach drums", "detach drums", "attach group"), fixture.routes);
    }


    private static final class Fixture
    {
        private final AtomicBoolean childEngaged = new AtomicBoolean ();
        private final AtomicReference<String> childId = new AtomicReference<> ("drums");
        private final List<String> routes = new ArrayList<> ();
        private final SelectedTrackTargetState selection;
        private final PadsTarget pads;


        private Fixture ()
        {
            final HostImpl host = new HostImpl (relaxedProxy (ControllerHost.class));
            final NoteInputImpl input = new NoteInputImpl (relaxedProxy (NoteInput.class));
            final AtomicReference<String> groupId = new AtomicReference<> ("group");
            this.selection = new SelectedTrackTargetState (host, this.track ("group", groupId, false), input);
            final SelectedTrackTargetState child = new SelectedTrackTargetState (host, this.track ("drums", this.childId, true), input);
            this.pads = new PadsTarget (this.selection, child, this.childEngaged::get);
        }


        private Track track (final String label, final AtomicReference<String> id, final boolean notes)
        {
            final StringValue channelId = proxy (StringValue.class, (instance, method, args) -> "get".equals (method.getName ()) ? id.get () : relaxedValue (method.getReturnType ()));
            final BooleanValue exists = proxy (BooleanValue.class, (instance, method, args) -> "get".equals (method.getName ()) ? Boolean.TRUE : relaxedValue (method.getReturnType ()));
            final SettableBooleanValue canHoldNotes = proxy (SettableBooleanValue.class, (instance, method, args) -> "get".equals (method.getName ()) ? Boolean.valueOf (notes) : relaxedValue (method.getReturnType ()));
            return proxy (Track.class, (instance, method, args) -> switch (method.getName ())
            {
                case "channelId" -> channelId;
                case "exists" -> exists;
                case "canHoldNoteData" -> canHoldNotes;
                case "addNoteSource" -> {
                    this.routes.add ("attach " + label);
                    yield null;
                }
                case "removeNoteSource" -> {
                    this.routes.add ("detach " + label);
                    yield null;
                }
                default -> relaxedValue (method.getReturnType ());
            });
        }
    }
}
