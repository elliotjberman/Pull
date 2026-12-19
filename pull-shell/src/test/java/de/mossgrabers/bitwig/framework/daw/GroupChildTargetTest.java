// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.bitwig.framework.daw;

import static de.mossgrabers.pull.shell.testing.TestProxies.nativeProxy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bitwig.extension.controller.api.BooleanValue;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.Device;
import com.bitwig.extension.controller.api.DeviceBank;
import com.bitwig.extension.controller.api.DeviceLayer;
import com.bitwig.extension.controller.api.DeviceLayerBank;
import com.bitwig.extension.controller.api.DeviceMatcher;
import com.bitwig.extension.controller.api.IntegerValue;
import com.bitwig.extension.controller.api.SettableBooleanValue;
import com.bitwig.extension.controller.api.StringValue;
import com.bitwig.extension.controller.api.Track;
import com.bitwig.extension.controller.api.TrackBank;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;


/**
 * The selected group's child rows and the one proxy that is moved onto a child. The fake keeps a
 * submitted move apart from where the host shows the proxy: a test advances the host itself, so
 * a move can never count as having arrived. Every API call outside the fake's list fails.
 */
class GroupChildTargetTest
{
    @Test
    void listsTheSelectedGroupsChildrenWithWhatEachCanDo ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.rows.add (new Row ("synth", "group", true, false, false));
        fake.rows.add (new Row ("audio", "group", false, false, false));
        fake.rows.add (nestedGroup ("inner-group"));
        fake.rows.add (masterOf ("group", false));

        assertEquals (List.of (
            new GroupChildTarget.Child ("drums", true, true),
            new GroupChildTarget.Child ("synth", true, false),
            new GroupChildTarget.Child ("audio", false, false),
            new GroupChildTarget.Child ("inner-group", false, false)), fake.target.children ());
        assertFalse (fake.target.limited ());

        fake.childCount = GroupChildTarget.CHILDREN + 1;
        assertFalse (fake.target.limited (), "eight children and the group's own master row");
        fake.childCount = GroupChildTarget.CHILDREN + 2;
        assertTrue (fake.target.limited ());
    }


    @Test
    void theGroupsOwnMasterRowIsNeverAChild ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (masterOf ("group", true));

        assertEquals (List.of (), fake.target.children (), "a kit on the group's own chain is not a child's kit");

        fake.target.request ("group", "group");
        assertEquals (List.of (), fake.moves);
    }


    @Test
    void aNestedGroupIsListedButNeverMovedTo ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (nestedGroup ("inner-group"));
        fake.rows.add (new Row ("drums", "group", true, false, true));

        assertEquals (List.of (
            new GroupChildTarget.Child ("inner-group", false, false),
            new GroupChildTarget.Child ("drums", true, true)), fake.target.children (), "a nested group cannot vouch for the rows, and must not empty them");

        fake.target.request ("group", "inner-group");
        assertEquals (List.of (), fake.moves);
    }


    @Test
    void anOrdinaryTrackHasNoChildren ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.selectedIsGroup = false;

        assertEquals (List.of (), fake.target.children ());
        assertFalse (fake.target.limited ());
    }


    @Test
    void rowsStillShowingAnEarlierGroupAreNotReported ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.rows.add (masterOf ("group", false));
        fake.selectedId = "other-group";

        assertEquals (List.of (), fake.target.children (), "the rows have not caught up with the selection");

        fake.rows.remove (0);
        assertEquals (List.of (), fake.target.children (), "the earlier group's master row is not the new group's child");
    }


    @Test
    void movesTheProxyOnceAndIsEngagedOnlyAfterTheHostShowsItThere ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("synth", "group", true, false, false));
        fake.rows.add (new Row ("drums", "group", true, false, true));

        // As Bitwig creates it the proxy is on no track, where a pin does not take.
        fake.target.request ("group", "drums");
        assertEquals (List.of ("select drums"), fake.moves);
        assertFalse (fake.target.engaged (), "a submitted move is not an observed one");
        fake.target.request ("group", "drums");
        assertEquals (1, fake.moves.size (), "an unanswered move is not repeated every refresh");

        fake.proxyId = "drums";
        fake.proxyParentId = "group";
        assertFalse (fake.target.engaged (), "on the child but not pinned there");
        fake.target.request ("group", "drums");
        assertEquals (List.of ("select drums", "pin"), fake.moves);
        fake.target.request ("group", "drums");
        assertEquals (2, fake.moves.size (), "an unanswered pin is not repeated every refresh");

        fake.proxyPinned = true;
        assertTrue (fake.target.engaged ());
        fake.target.request ("group", "drums");
        assertEquals (2, fake.moves.size ());
    }


    @Test
    void anUnpinnedProxyOnATrackIsPinnedBeforeItIsMoved ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.proxyId = "group";
        fake.proxyParentId = "group";

        fake.target.request ("group", "drums");
        assertEquals (List.of ("pin"), fake.moves, "unpinned on a track it may be the editor's selection, which a move would change");
        fake.target.request ("group", "drums");
        assertEquals (1, fake.moves.size ());

        fake.proxyPinned = true;
        fake.target.request ("group", "drums");
        assertEquals (List.of ("pin", "select drums"), fake.moves);
    }


    @Test
    void aPinnedProxyIsMovedAtOnce ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("synth", "group", true, false, false));
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.hostShowsProxyOn ("synth", "group");

        fake.target.request ("group", "drums");

        assertEquals (List.of ("select drums"), fake.moves);
    }


    @Test
    void disengagesWithoutARequestWhenTheSelectionOrTheChildsParentChanges ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.target.request ("group", "drums");
        fake.hostShowsProxyOn ("drums", "group");
        assertTrue (fake.target.engaged ());

        fake.selectedId = "other-group";
        assertFalse (fake.target.engaged ());
        fake.selectedId = "group";
        assertTrue (fake.target.engaged ());

        fake.proxyParentId = "elsewhere";
        assertFalse (fake.target.engaged (), "the child was moved out of the group");
        fake.proxyParentId = "group";

        fake.selectedIsGroup = false;
        assertFalse (fake.target.engaged ());
        fake.selectedIsGroup = true;

        fake.proxyPinned = false;
        assertFalse (fake.target.engaged ());
    }


    @Test
    void anEmptyRequestDisengagesAtOnce ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.target.request ("group", "drums");
        fake.hostShowsProxyOn ("drums", "group");

        fake.target.request ("", "");

        assertFalse (fake.target.engaged ());
        assertEquals (List.of ("select drums"), fake.moves, "the proxy is left where it is, still pinned");
    }


    @Test
    void doesNotMoveForAnotherGroupOrAChildOutsideTheRows ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));

        fake.target.request ("other-group", "drums");
        fake.target.request ("group", "not-a-row");

        assertEquals (List.of (), fake.moves);
        assertFalse (fake.target.engaged ());
    }


    @Test
    void submitsThePinAndTheMoveAgainWhenTheyAreNotObservedForManyRefreshes ()
    {
        final Fake fake = new Fake ();
        fake.rows.add (new Row ("drums", "group", true, false, true));
        fake.target.request ("group", "drums");
        for (int refresh = 0; refresh < 63; refresh++)
            fake.target.request ("group", "drums");
        assertEquals (List.of ("select drums"), fake.moves);
        fake.target.request ("group", "drums");
        assertEquals (List.of ("select drums", "select drums"), fake.moves);

        fake.proxyId = "drums";
        fake.proxyParentId = "group";
        fake.target.request ("group", "drums");
        for (int refresh = 0; refresh < 63; refresh++)
            fake.target.request ("group", "drums");
        assertEquals (List.of ("select drums", "select drums", "pin"), fake.moves);
        fake.target.request ("group", "drums");

        assertEquals (List.of ("select drums", "select drums", "pin", "pin"), fake.moves);
    }


    private record Row (String id, String parentId, boolean notes, boolean group, boolean drums) { }


    /** Bitwig reports a group's parent as the group's own master, under the group's ID. */
    private static Row nestedGroup (final String id)
    {
        return new Row (id, id, true, true, false);
    }


    /** Bitwig ends a group's rows with the group's own master: a note track under the group's ID. */
    private static Row masterOf (final String groupId, final boolean drums)
    {
        return new Row (groupId, groupId, true, false, drums);
    }


    private static final class Fake
    {
        private final List<Row> rows = new ArrayList<> ();
        private final List<String> moves = new ArrayList<> ();
        private final List<Track> rowProxies = new ArrayList<> ();
        private String selectedId = "group";
        private boolean selectedExists = true;
        private boolean selectedIsGroup = true;
        private int childCount = -1;
        private String proxyId = "";
        private String proxyParentId = "";
        private boolean proxyPinned;
        private final GroupChildTarget target;


        private Fake ()
        {
            final DeviceMatcher matcher = nativeProxy (DeviceMatcher.class, Fake::unexpected);
            final TrackBank bank = nativeProxy (TrackBank.class, (name, args) -> switch (name)
            {
                case "itemCount" -> integer ( () -> this.childCount < 0 ? this.rows.size () : this.childCount);
                case "getItemAt" -> this.rowProxies.get (((Integer) args[0]).intValue ());
                default -> unexpected (name, args);
            });
            for (int index = 0; index < GroupChildTarget.CHILDREN; index++)
                this.rowProxies.add (this.row (index));
            final CursorTrack selection = nativeProxy (CursorTrack.class, (name, args) -> switch (name)
            {
                case "exists" -> bool ( () -> this.selectedExists);
                case "channelId" -> string ( () -> this.selectedId);
                case "isGroup" -> bool ( () -> this.selectedIsGroup);
                case "createTrackBank" -> {
                    assertEquals (List.of (Integer.valueOf (GroupChildTarget.CHILDREN), Integer.valueOf (0), Integer.valueOf (0), Boolean.FALSE), List.of (args), "direct children only");
                    yield bank;
                }
                default -> unexpected (name, args);
            });
            final SettableBooleanValue pinned = nativeProxy (SettableBooleanValue.class, (name, args) -> switch (name)
            {
                case "get" -> Boolean.valueOf (this.proxyPinned);
                case "set" -> {
                    assertEquals (Boolean.TRUE, args[0], "unpinning would put the proxy on the editor's selection");
                    this.moves.add ("pin");
                    yield null;
                }
                default -> unexpected (name, args);
            });
            final CursorTrack proxy = nativeProxy (CursorTrack.class, (name, args) -> switch (name)
            {
                case "exists" -> bool ( () -> !this.proxyId.isEmpty ());
                case "channelId" -> string ( () -> this.proxyId);
                case "isPinned" -> pinned;
                case "createParentTrack" -> parent ( () -> this.proxyParentId);
                case "selectChannel" -> {
                    assertTrue (this.proxyPinned || this.proxyId.isEmpty (), "moving an unpinned proxy that is on a track could select the child in the editor");
                    this.moves.add ("select " + this.rows.get (this.rowProxies.indexOf (args[0])).id ());
                    yield null;
                }
                default -> unexpected (name, args);
            });
            final ControllerHost host = nativeProxy (ControllerHost.class, (name, args) -> switch (name)
            {
                case "createInstrumentMatcher", "createBitwigDeviceMatcher", "createOrDeviceMatcher" -> matcher;
                case "createCursorTrack" -> {
                    assertEquals (Boolean.FALSE, args[4], "the proxy must not follow selection");
                    yield proxy;
                }
                default -> unexpected (name, args);
            });
            this.target = new GroupChildTarget (host, selection);
        }


        /** Advance the host: the proxy is now observed pinned on that child. */
        private void hostShowsProxyOn (final String childId, final String parentId)
        {
            this.proxyId = childId;
            this.proxyParentId = parentId;
            this.proxyPinned = true;
        }


        private Track row (final int index)
        {
            final Supplier<Row> at = () -> index < this.rows.size () ? this.rows.get (index) : null;
            final Track parent = parent ( () -> at.get () == null ? "" : at.get ().parentId ());
            // The drum lookup on a row reads its first root device and that device's layers.
            final DeviceBank devices = deviceBank ( () -> at.get () != null && at.get ().drums ());
            return nativeProxy (Track.class, (name, args) -> switch (name)
            {
                case "exists" -> bool ( () -> at.get () != null);
                case "channelId" -> string ( () -> at.get () == null ? "" : at.get ().id ());
                case "canHoldNoteData" -> nativeProxy (SettableBooleanValue.class, (valueName, valueArgs) -> "get".equals (valueName) ? Boolean.valueOf (at.get () != null && at.get ().notes ()) : unexpected (valueName, valueArgs));
                case "isGroup" -> bool ( () -> at.get () != null && at.get ().group ());
                case "createParentTrack" -> parent;
                case "createDeviceBank" -> devices;
                default -> unexpected (name, args);
            });
        }


        private static Track parent (final Supplier<String> id)
        {
            return nativeProxy (Track.class, (name, args) -> switch (name)
            {
                case "exists" -> bool ( () -> !id.get ().isEmpty ());
                case "channelId" -> string (id);
                default -> unexpected (name, args);
            });
        }


        private static DeviceBank deviceBank (final BooleanSupplier drumMachine)
        {
            final DeviceLayerBank layers = nativeProxy (DeviceLayerBank.class, (name, args) -> switch (name)
            {
                case "itemCount" -> integer ( () -> 0);
                case "getItemAt" -> nativeProxy (DeviceLayer.class, (layerName, layerArgs) -> switch (layerName)
                {
                    case "exists" -> bool ( () -> false);
                    case "channelId" -> string ( () -> "");
                    case "createDeviceBank" -> emptyDeviceBank ();
                    default -> unexpected (layerName, layerArgs);
                });
                default -> unexpected (name, args);
            });
            final Device device = nativeProxy (Device.class, (name, args) -> switch (name)
            {
                case "exists", "hasDrumPads" -> bool (drumMachine);
                case "hasLayers" -> bool ( () -> false);
                case "createLayerBank" -> layers;
                default -> unexpected (name, args);
            });
            return nativeProxy (DeviceBank.class, (name, args) -> switch (name)
            {
                case "setDeviceMatcher" -> null;
                case "getItemAt" -> device;
                default -> unexpected (name, args);
            });
        }


        private static DeviceBank emptyDeviceBank ()
        {
            final Device none = nativeProxy (Device.class, (name, args) -> switch (name)
            {
                case "exists", "hasDrumPads", "hasLayers" -> bool ( () -> false);
                default -> unexpected (name, args);
            });
            return nativeProxy (DeviceBank.class, (name, args) -> switch (name)
            {
                case "setDeviceMatcher" -> null;
                case "getItemAt" -> none;
                default -> unexpected (name, args);
            });
        }


        private static BooleanValue bool (final BooleanSupplier value)
        {
            return nativeProxy (BooleanValue.class, (name, args) -> "get".equals (name) ? Boolean.valueOf (value.getAsBoolean ()) : unexpected (name, args));
        }


        private static StringValue string (final Supplier<String> value)
        {
            return nativeProxy (StringValue.class, (name, args) -> "get".equals (name) ? value.get () : unexpected (name, args));
        }


        private static IntegerValue integer (final IntSupplier value)
        {
            return nativeProxy (IntegerValue.class, (name, args) -> "get".equals (name) ? Integer.valueOf (value.getAsInt ()) : unexpected (name, args));
        }


        private static Object unexpected (final String name, final Object [] args)
        {
            throw new AssertionError ("unexpected host call: " + name);
        }
    }
}
