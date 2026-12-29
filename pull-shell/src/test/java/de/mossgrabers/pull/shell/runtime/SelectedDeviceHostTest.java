// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import com.bitwig.extension.controller.api.*;
import de.mossgrabers.framework.daw.data.ILayer;
import de.mossgrabers.framework.daw.data.bank.ILayerBank;
import de.mossgrabers.pull.core.api.DeviceLocation;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Action;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Change;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.EnterChain;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Property;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.SelectPage;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Switch;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static de.mossgrabers.pull.shell.runtime.CurrentTrackParameterBankHostTest.proxy;
import static org.junit.jupiter.api.Assertions.*;

/** A change reaches Bitwig only while the chain it named is still the one shown. */
class SelectedDeviceHostTest
{
    @Test
    void theSnapshotShowsTheChainAroundTheSelectedDevice ()
    {
        final Fixture f = new Fixture ();
        f.on.addAll (Set.of ("isEnabled", "isPinned", "isNested"));
        final var snapshot = f.host.snapshot ("owner");
        assertEquals (f.location (1), snapshot.location ());
        assertEquals (Set.of (Property.ENABLED, Property.PINNED), snapshot.on ());
        assertTrue (snapshot.nested ());
        assertFalse (snapshot.hasLayers ());
        assertEquals (List.of ("Main", "More"), snapshot.pages ());
        assertEquals (1, snapshot.selectedPage ());
        assertEquals (List.of ("Pre FX", "Post FX"), snapshot.chains ());
        assertEquals ("owner", snapshot.parameterOwnerId ());
    }

    @Test
    void aSkippedDeactivatedDeviceDoesNotShiftTheSelection ()
    {
        final Fixture f = new Fixture ();
        f.skipped = 0;
        assertEquals (new DeviceLocation ("track", List.of ("EQ", "Tool"), 0), f.host.snapshot ("").location ());
        f.skipped = 1;
        assertFalse (f.host.snapshot ("").exists (), "the selected device itself is left out");
    }

    @Test
    void withoutADeviceNothingIsShown ()
    {
        final Fixture f = new Fixture ();
        f.chain = List.of ();
        f.selected = -1;
        assertEquals (new DeviceLocation ("track", List.of (), -1), f.host.snapshot ("owner").location ());
        assertTrue (f.host.snapshot ("owner").pages ().isEmpty ());
    }

    @Test
    void changesReachTheNamedDevice ()
    {
        assertRequests (0, Action.SELECT, "Synth.selectInEditor");
        assertRequests (2, Action.REMOVE, "Tool.deleteObject");
        assertRequests (0, Action.DUPLICATE, "after Synth: copy Synth");
        assertRequests (1, Action.MOVE_LEFT, "after EQ: move Synth", "Synth.selectInEditor");
        assertRequests (1, Action.MOVE_RIGHT, "before EQ: move Tool", "Tool.selectInEditor");
        assertRequests (0, Action.MOVE_LEFT);
        assertRequests (2, Action.MOVE_RIGHT);
        assertRequests (0, new Switch (Property.ENABLED, false), "Synth.isEnabled=false");
        assertRequests (1, new Switch (Property.EXPANDED, true), "EQ.isExpanded=true");
        assertRequests (1, new Switch (Property.PARAMETERS_VISIBLE, true), "EQ.isRemoteControlsSectionVisible=true");
        assertRequests (1, new Switch (Property.WINDOW_OPEN, true), "EQ.isWindowOpen=true");
    }

    @Test
    void changesOfTheFollowedDeviceNeedItToStillBeSelected ()
    {
        assertRequests (1, new Switch (Property.PINNED, true), "selected.isPinned=true");
        assertRequests (1, new SelectPage (0), "page=0");
        assertRequests (1, new EnterChain ("Post FX"), "selected.selectFirstInSlot Post FX");
        assertRequests (1, Action.SELECT_PARENT, "selected.selectParent");
        assertRequests (1, Action.SELECT_LAYER, "layer.select");
        for (final Change change: List.of (new Switch (Property.PINNED, true), new SelectPage (0), new EnterChain ("Post FX"), Action.SELECT_PARENT, Action.SELECT_LAYER))
            assertRequests (0, change);

        final Fixture f = new Fixture ();
        f.layerSelected = true;
        f.host.apply (new DeviceEffect (f.location (1), Action.SELECT_LAYER));
        assertEquals (List.of (), f.requests);
    }

    @Test
    void aChangeIsDroppedWhenTheTrackOrChainIsAnotherOne ()
    {
        final Fixture f = new Fixture ();
        final DeviceEffect effect = new DeviceEffect (f.location (1), Action.REMOVE);
        f.chain = List.of ("Synth", "Delay", "Tool");
        f.host.apply (effect);
        f.chain = List.of ("Synth", "EQ");
        f.host.apply (effect);
        f.chain = effect.device ().chain ();
        f.track = "other";
        f.host.apply (effect);
        assertEquals (List.of (), f.requests);
        f.track = "track";
        f.host.apply (effect);
        assertEquals (List.of ("EQ.deleteObject"), f.requests);
    }

    private static void assertRequests (final int device, final Change change, final String... requests)
    {
        final Fixture f = new Fixture ();
        f.host.apply (new DeviceEffect (f.location (device), change));
        assertEquals (List.of (requests), f.requests);
    }

    private static final class Fixture
    {
        private final List<String> requests = new ArrayList<> ();
        private final Set<String> on = new java.util.HashSet<> ();
        private String track = "track";
        private List<String> chain = List.of ("Synth", "EQ", "Tool");
        private int selected = 1;
        private int skipped = -1;
        private boolean layerSelected;
        private final SelectedDeviceHost host;

        private Fixture ()
        {
            final DeviceBank bank = proxy (DeviceBank.class, (method, args) -> "getItemAt".equals (method) ? this.device ((int) args[0]) : null);
            final Channel channel = proxy (Channel.class, (method, args) -> "channelId".equals (method) ? value (StringValue.class, () -> this.track) : null);
            final PinnableCursorDevice cursor = proxy (PinnableCursorDevice.class, (method, args) -> switch (method)
            {
                case "createSiblingsDeviceBank" -> bank;
                case "channel" -> channel;
                case "exists" -> value (BooleanValue.class, () -> this.selected >= 0);
                case "position" -> value (IntegerValue.class, () -> this.selected);
                case "slotNames" -> value (StringArrayValue.class, () -> new String [] { "Pre FX", "Post FX" });
                case "isNested", "hasLayers" -> value (BooleanValue.class, () -> this.on.contains (method));
                case "selectParent" -> this.request ("selected.selectParent");
                case "selectFirstInSlot" -> this.request ("selected.selectFirstInSlot " + args[0]);
                default -> this.settable ("selected", method);
            });
            final CursorRemoteControlsPage pages = proxy (CursorRemoteControlsPage.class, (method, args) -> switch (method)
            {
                case "pageNames" -> value (StringArrayValue.class, () -> new String [] { "Main", "More" });
                case "selectedPageIndex" -> proxy (SettableIntegerValue.class, (name, values) -> "get".equals (name) ? 1 : "set".equals (name) ? this.request ("page=" + values[0]) : null);
                default -> null;
            });
            final ILayer layer = proxy (ILayer.class, (method, args) -> "select".equals (method) ? this.request ("layer.select") : null);
            final ILayerBank layers = proxy (ILayerBank.class, (method, args) -> "getItem".equals (method) ? layer : Optional.ofNullable (this.layerSelected ? layer : null));
            this.host = new SelectedDeviceHost (cursor, pages, layers);
        }

        private DeviceLocation location (final int index) { return new DeviceLocation (this.track, this.chain, index); }

        private Device device (final int slot)
        {
            return proxy (Device.class, (method, args) -> switch (method)
            {
                case "exists" -> value (BooleanValue.class, () -> this.position (slot) < this.chain.size ());
                case "position" -> value (IntegerValue.class, () -> this.position (slot));
                case "name" -> value (StringValue.class, () -> this.name (slot));
                case "selectInEditor", "deleteObject" -> this.request (this.name (slot) + "." + method);
                case "afterDeviceInsertionPoint" -> this.insertion ("after " + this.name (slot));
                case "beforeDeviceInsertionPoint" -> this.insertion ("before " + this.name (slot));
                case "toString" -> this.name (slot);
                default -> this.settable (this.name (slot), method);
            });
        }

        private int position (final int slot) { return this.skipped < 0 || slot < this.skipped ? slot : slot + 1; }
        private String name (final int slot) { return this.position (slot) < this.chain.size () ? this.chain.get (this.position (slot)) : ""; }
        private Object request (final String request) { this.requests.add (request); return null; }

        private InsertionPoint insertion (final String place)
        {
            return proxy (InsertionPoint.class, (method, args) -> this.request (place + ": " + ("copyDevices".equals (method) ? "copy " : "move ") + ((Device []) args[0])[0]));
        }

        private SettableBooleanValue settable (final String owner, final String property)
        {
            return proxy (SettableBooleanValue.class, (method, args) -> "get".equals (method) ? this.on.contains (property) : "set".equals (method) ? this.request (owner + "." + property + "=" + args[0]) : null);
        }

        private static <T> T value (final Class<T> type, final Supplier<Object> get) { return proxy (type, (method, args) -> "get".equals (method) ? get.get () : null); }
    }
}
