// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.bitwig.framework.daw;

import com.bitwig.extension.controller.api.BooleanValue;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.Device;
import com.bitwig.extension.controller.api.DeviceBank;
import com.bitwig.extension.controller.api.DeviceChain;
import com.bitwig.extension.controller.api.DeviceLayer;
import com.bitwig.extension.controller.api.DeviceLayerBank;
import com.bitwig.extension.controller.api.DeviceMatcher;
import com.bitwig.extension.controller.api.Track;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Drum Machines in one track's instrument tree, read from fixed bank positions.
 *
 * <p>A track's root is its first device that is an instrument or an FX Layer. When the root is a
 * layer container, the machines are the first instruments of its first eight layers that have drum
 * pads. When that gives none, the machine is the first Drum Machine directly in the track's chain,
 * whatever stands in front of it. A Drum Machine is a leaf: instruments inside its pads are not
 * machines.</p>
 *
 * <p>Nothing else is read. {@link #limited()} reports a machine left out in the places a kit is
 * most likely to be: a ninth layer, a container inside a layer, and the next instrument or FX
 * Layer behind the root. FX slots, an FX Layer inside a layer and anything further back are
 * neither read nor reported.</p>
 *
 * <p>Every position is a permanent bank item. Bitwig keeps each one on the device at that place,
 * so there is nothing to acquire or acknowledge, and the same class works on any track proxy,
 * selected or not. A position is an address, not a device identity: replacing the device at a
 * position keeps the address, and its pad channel IDs are what tell the two devices apart.</p>
 */
public final class DrumMachines
{
    /** Layers searched beneath a root layer container. */
    public static final int LAYERS = 8;

    /** Bitwig's FX Layer, the one effect container a track may keep its kits in. */
    public static final UUID FX_LAYER = UUID.fromString ("a0913b7f-096b-4ac9-bddd-33c775314b42");

    private final Track track;
    private final Device root;
    private final DeviceLayerBank layers;
    private final List<Position> positions = new ArrayList<> ();
    /** The next instrument or FX Layer behind the root, or null when only presence is asked. */
    private final Device second;
    private final List<BooleanValue> secondLayerMachines;

    /**
     * Install the fixed positions. Must run during extension initialization.
     *
     * @param host The controller host
     * @param track The track whose instrument tree is read
     */
    public DrumMachines (final ControllerHost host, final Track track)
    {
        this (host, track, true);
    }

    /**
     * Install the fixed positions. Must run during extension initialization.
     *
     * @param host The controller host
     * @param track The track whose instrument tree is read
     * @param reportsUnreadMachines False to leave out the banks that only detect machines outside
     *        the positions, for an instance that is asked only whether machines exist
     */
    public DrumMachines (final ControllerHost host, final Track track, final boolean reportsUnreadMachines)
    {
        this.track = track;
        final DeviceMatcher instrument = host.createInstrumentMatcher ();
        final DeviceMatcher rootDevice = host.createOrDeviceMatcher (instrument, host.createBitwigDeviceMatcher (FX_LAYER));
        final DeviceMatcher drumMachine = host.createBitwigDeviceMatcher (ModelImpl.INSTRUMENT_DRUM_MACHINE);

        track.exists ().markInterested ();
        track.channelId ().markInterested ();

        final DeviceBank roots = track.createDeviceBank (reportsUnreadMachines ? 2 : 1);
        roots.setDeviceMatcher (rootDevice);
        this.root = roots.getItemAt (0);
        markContainer (this.root);
        this.positions.add (new Position (first (track, drumMachine), null, List.of ()));
        this.layers = this.root.createLayerBank (LAYERS);
        this.layers.itemCount ().markInterested ();
        for (int i = 0; i < LAYERS; i++)
        {
            final DeviceLayer layer = this.layers.getItemAt (i);
            layer.exists ().markInterested ();
            layer.channelId ().markInterested ();
            final Device device = first (layer, instrument);
            this.positions.add (new Position (device, layer, reportsUnreadMachines ? layerMachines (device, drumMachine) : List.of ()));
        }

        this.second = reportsUnreadMachines ? roots.getItemAt (1) : null;
        this.secondLayerMachines = reportsUnreadMachines ? layerMachines (this.second, drumMachine) : List.of ();
        if (reportsUnreadMachines) markContainer (this.second);
    }

    /** Detection only: whether each layer of a container holds a Drum Machine directly. */
    private static List<BooleanValue> layerMachines (final Device container, final DeviceMatcher drumMachine)
    {
        final List<BooleanValue> machines = new ArrayList<> ();
        final DeviceLayerBank inner = container.createLayerBank (LAYERS);
        for (int i = 0; i < LAYERS; i++)
        {
            final BooleanValue exists = first (inner.getItemAt (i), drumMachine).exists ();
            exists.markInterested ();
            machines.add (exists);
        }
        return machines;
    }

    private static void markContainer (final Device device)
    {
        device.exists ().markInterested ();
        device.hasDrumPads ().markInterested ();
        device.hasLayers ().markInterested ();
    }

    private static Device first (final DeviceChain chain, final DeviceMatcher matcher)
    {
        final DeviceBank bank = chain.createDeviceBank (1);
        bank.setDeviceMatcher (matcher);
        return bank.getItemAt (0);
    }

    /** Every fixed position: the machine directly in the chain, then the eight layers in order. */
    public List<Position> positions () { return List.copyOf (this.positions); }

    /** The positions whose Drum Machine is read now: up to eight layers, or one in the chain. */
    public List<Position> machines ()
    {
        final List<Position> found = new ArrayList<> ();
        for (final Position position : this.positions)
            if (position.present ()) found.add (position);
        return found;
    }

    /** A Drum Machine sits, or may sit, on this track without being read. */
    public boolean limited ()
    {
        if (this.trackId ().isBlank ()) return false;
        if (this.rootIsContainer ())
        {
            if (this.layers.itemCount ().get () > LAYERS) return true;
            for (final Position position : this.positions)
                if (position.hidesDeeperMachine ()) return true;
        }
        // The layers' machines come first, so one directly in the chain is then left out.
        if (this.layerMachinePresent () && isDrumMachine (this.positions.get (0).device)) return true;
        return this.secondHidesMachine ();
    }

    /** The device behind the root is a second machine, or a container with one in its layers. */
    private boolean secondHidesMachine ()
    {
        if (this.second == null || !this.second.exists ().get ()) return false;
        // Behind anything but a machine, this one is the chain's first and is read.
        if (isDrumMachine (this.second)) return isDrumMachine (this.root);
        return this.second.hasLayers ().get () && this.secondLayerMachines.stream ().anyMatch (BooleanValue::get);
    }

    private boolean layerMachinePresent ()
    {
        for (final Position position : this.positions)
            if (position.layer != null && position.present ()) return true;
        return false;
    }

    private static boolean isDrumMachine (final Device device)
    {
        return device.exists ().get () && device.hasDrumPads ().get ();
    }

    private String trackId ()
    {
        if (!this.track.exists ().get ()) return "";
        final String id = this.track.channelId ().get ();
        return id == null ? "" : id;
    }

    private boolean rootIsContainer ()
    {
        return !this.trackId ().isBlank () && this.root.exists ().get () && !this.root.hasDrumPads ().get () && this.root.hasLayers ().get ();
    }

    /** One fixed place a Drum Machine can be: the track's own chain, or a layer's first instrument. */
    public final class Position
    {
        private final Device device;
        private final DeviceLayer layer;
        private final List<BooleanValue> deeper;

        private Position (final Device device, final DeviceLayer layer, final List<BooleanValue> deeper)
        {
            this.device = device;
            this.layer = layer;
            this.deeper = deeper;
            markContainer (device);
        }

        /** The permanent device proxy at this position. */
        public Device device () { return this.device; }

        /** True while a Drum Machine is read at this position. */
        public boolean present () { return !this.identity ().isBlank (); }

        /**
         * The address of the machine read here, or empty while there is none. A layer is addressed
         * by its channel UUID, so reordering layers moves the address with the layer. The machine
         * in the track's chain is read only while no layer holds one.
         */
        public String identity ()
        {
            final String trackId = DrumMachines.this.trackId ();
            if (trackId.isBlank () || !isDrumMachine (this.device)) return "";
            if (this.layer == null) return DrumMachines.this.layerMachinePresent () ? "" : trackId + "/drum";
            if (!DrumMachines.this.rootIsContainer () || !this.layer.exists ().get ()) return "";
            final String layerId = this.layer.channelId ().get ();
            return layerId == null || layerId.isBlank () ? "" : trackId + "/drum/" + layerId;
        }

        private boolean hidesDeeperMachine ()
        {
            if (this.layer == null || !this.layer.exists ().get () || !this.device.exists ().get () ||
                this.device.hasDrumPads ().get () || !this.device.hasLayers ().get ()) return false;
            for (final BooleanValue machine : this.deeper)
                if (machine.get ()) return true;
            return false;
        }
    }
}
