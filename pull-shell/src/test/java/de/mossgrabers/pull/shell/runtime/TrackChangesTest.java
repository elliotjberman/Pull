// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.controller.valuechanger.TwosComplementValueChanger;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.daw.data.ICursorTrack;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.daw.data.bank.ITrackBank;
import de.mossgrabers.framework.daw.midi.ISelectedTrackNoteTarget;
import de.mossgrabers.framework.daw.resource.ChannelType;
import de.mossgrabers.pull.core.api.TrackMonitorMode;
import de.mossgrabers.pull.core.api.effect.TrackEffect;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Action;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Change;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Property;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Switch;
import de.mossgrabers.pull.core.api.output.RgbColor;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


class TrackChangesTest
{
    private static final RgbColor TEAL = new RgbColor (0, 255, 255);


    /** Every change there is, and what must reach Bitwig for it. */
    private static Map<Change, String> changes ()
    {
        final Map<Change, String> changes = new LinkedHashMap<> ();
        for (final boolean on: List.of (Boolean.TRUE, Boolean.FALSE))
        {
            changes.put (new Switch (Property.ACTIVATED, on), "setIsActivated " + on);
            changes.put (new Switch (Property.GROUP_EXPANDED, on), "setGroupExpanded " + on);
            changes.put (new Switch (Property.RECORD_ARMED, on), "setRecArm " + on);
            changes.put (new Switch (Property.MONITORING, on), "setMonitorMode " + (on ? TrackMonitorMode.ON : TrackMonitorMode.OFF));
            changes.put (new Switch (Property.MUTED, on), "setMute " + on);
            changes.put (new Switch (Property.SOLOED, on), "setSolo " + on);
        }
        changes.put (new TrackEffect.Color (TEAL), "setColor " + ColorEx.fromRGB (0, 255, 255));
        changes.put (Action.SELECT, "select");
        changes.put (Action.DUPLICATE, "duplicate");
        changes.put (Action.REMOVE, "remove");
        changes.put (Action.MONITOR_AUTOMATICALLY, "setMonitorMode " + TrackMonitorMode.AUTO);
        changes.put (Action.STOP, "stop false");
        changes.put (Action.STOP_IMMEDIATELY, "stop true");
        changes.put (Action.RETURN_TO_ARRANGEMENT, "returnToArrangement");
        changes.put (Action.ENTER_GROUP, "enter");
        return changes;
    }


    @Test
    void theListOfChangesIsComplete ()
    {
        assertEquals (2 * Property.values ().length + 1 + Action.values ().length - 1, changes ().size (), "only the new clip is not made on the track itself");
    }


    @Test
    void anyChangeReachesAnyTrackAPullBankShowsWithoutTouchingTheSelection ()
    {
        for (final String track: List.of ("main-5", "effect-2"))
            changes ().forEach ( (change, call) -> {
                final Fixture f = new Fixture ();
                f.apply (track, change);
                assertEquals (List.of (track + " " + call), f.calls);
            });
    }


    @Test
    void anyChangeReachesTheCursorTrackOutsideTheBanks ()
    {
        changes ().forEach ( (change, call) -> {
            final Fixture f = new Fixture ();
            f.cursorId = "far-away";
            f.apply ("far-away", change);
            assertEquals (List.of ("cursor " + call), f.calls);
        });
    }


    @Test
    void theSelectedTrackIsReachedWhileTheCursorIsPinnedElsewhere ()
    {
        changes ().forEach ( (change, call) -> {
            final Fixture f = new Fixture ();
            f.selectedId = "far-away";
            f.apply ("far-away", change);
            assertEquals (List.of ("selected " + call), f.calls);
        });
    }


    @Test
    void aTrackThatMovedIsStillFoundAndOneThatIsGoneIsLeftAlone ()
    {
        final Fixture f = new Fixture ();
        f.main[5] = "replacement";
        f.apply ("main-5", Action.REMOVE);
        assertTrue (f.calls.isEmpty (), "the track now in its place must not be removed");
        f.main[0] = "main-5";
        f.apply ("main-5", Action.REMOVE);
        assertEquals (List.of ("main-5 remove"), f.calls);
    }


    @Test
    void aNewClipIsMadeOnlyWhereTheCursorIs ()
    {
        final Fixture f = new Fixture ();
        f.apply ("main-5", Action.CREATE_NEW_CLIP);
        assertTrue (f.calls.isEmpty ());
        f.cursorId = "main-5";
        f.apply ("main-5", Action.CREATE_NEW_CLIP);
        assertEquals (List.of ("new clip"), f.calls);
    }


    @Test
    void aChangeIsARequestThatShowsOnlyOnceBitwigReportsIt ()
    {
        final Fixture f = new Fixture ();
        f.banks.refresh ();
        final var before = f.banks.snapshot ();
        f.apply ("main-5", new Switch (Property.RECORD_ARMED, true));
        f.banks.refresh ();
        assertEquals (before, f.banks.snapshot ());
        f.armed.add ("main-5");
        f.banks.refresh ();
        assertTrue (f.banks.snapshot ().tracks ().get (5).recordArmed ());
        assertFalse (f.banks.snapshot ().tracks ().get (4).recordArmed ());
        assertEquals (before.generation (), f.banks.snapshot ().generation ());
    }


    private static final class Fixture
    {
        private final List<String> calls = new ArrayList<> ();
        private final List<String> armed = new ArrayList<> ();
        private final String [] main = ids ("main");
        private String cursorId = "main-0";
        private String selectedId = "main-0";
        private final CurrentTrackBankHost banks;
        private final TrackChanges changes;


        private Fixture ()
        {
            final ITrackBank mainBank = this.bank (this.main);
            final ITrackBank effects = this.bank (ids ("effect"));
            final ICursorTrack cursor = this.target (ICursorTrack.class, () -> this.cursorId, "cursor");
            final IModel model = proxy (IModel.class, (ignored, method, args) -> switch (method.getName ())
            {
                case "getTrackBank", "getCurrentTrackBank" -> mainBank;
                case "getEffectTrackBank" -> effects;
                case "getCursorTrack" -> cursor;
                case "getValueChanger" -> new TwosComplementValueChanger (128, 1);
                default -> defaultValue (method);
            });
            this.banks = new CurrentTrackBankHost (model, List.of ());
            this.changes = new TrackChanges (this.banks, this.target (ISelectedTrackNoteTarget.class, () -> this.selectedId, "selected"), () -> cursor, () -> this.calls.add ("new clip"));
        }


        private void apply (final String channelId, final Change change) { this.changes.apply (new TrackEffect (channelId, change)); }


        private ITrackBank bank (final String [] ids)
        {
            final List<ITrack> tracks = new ArrayList<> ();
            for (int index = 0; index < ids.length; index++)
            {
                final int slot = index;
                tracks.add (this.target (ITrack.class, () -> ids[slot], null));
            }
            return proxy (ITrackBank.class, (ignored, method, args) -> "getItem".equals (method.getName ()) ? tracks.get ((Integer) args[0]) : defaultValue (method));
        }


        /** Record every write under the given name, or under the track's own ID. */
        private <T> T target (final Class<T> type, final java.util.function.Supplier<String> id, final String name)
        {
            return proxy (type, (ignored, method, args) -> switch (method.getName ())
            {
                case "doesExist" -> true;
                case "getChannelID", "getName" -> id.get ();
                case "getType" -> ChannelType.INSTRUMENT;
                case "getColor" -> ColorEx.BLUE;
                case "getMonitorMode" -> TrackMonitorMode.OFF;
                case "isRecArm" -> this.armed.contains (id.get ());
                default -> {
                    if (method.getReturnType () == void.class)
                        this.calls.add ((name == null ? id.get () : name) + " " + method.getName () + (args == null ? "" : " " + args[0]));
                    yield defaultValue (method);
                }
            });
        }


        private static String [] ids (final String name)
        {
            final String [] ids = new String [8];
            for (int index = 0; index < 8; index++)
                ids[index] = name + "-" + index;
            return ids;
        }
    }


    private static <T> T proxy (final Class<T> type, final InvocationHandler handler)
    {
        return type.cast (Proxy.newProxyInstance (type.getClassLoader (), new Class<?> [] { type }, handler));
    }


    private static Object defaultValue (final Method method)
    {
        final Class<?> type = method.getReturnType ();
        return type == boolean.class ? Boolean.FALSE : type == int.class ? Integer.valueOf (0) : null;
    }
}
