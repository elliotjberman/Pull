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
 * <p>A track's root is its first device that is an instrument or an FX Layer. The track's machine
 * is that root when it has drum pads. When it is a layer container instead, the machines are the
 * first instruments of its first eight layers that have drum pads. A Drum Machine is a leaf:
 * instruments inside its pads are not machines. Nothing else is searched: no other effects, no FX
 * slots, no device after the root and no container inside a layer.</p>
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
    private final Position root;
    private final DeviceLayerBank layers;
    private final List<Position> positions = new ArrayList<> ();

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
     * @param reportsDeeperMachines False to leave out the banks that only detect a machine one
     *        container further down, for an instance that is asked only whether machines exist
     */
    public DrumMachines (final ControllerHost host, final Track track, final boolean reportsDeeperMachines)
    {
        this.track = track;
        final DeviceMatcher instrument = host.createInstrumentMatcher ();
        final DeviceMatcher rootDevice = host.createOrDeviceMatcher (instrument, host.createBitwigDeviceMatcher (FX_LAYER));
        final DeviceMatcher drumMachine = host.createBitwigDeviceMatcher (ModelImpl.INSTRUMENT_DRUM_MACHINE);

        track.exists ().markInterested ();
        track.channelId ().markInterested ();

        this.root = new Position (first (track, rootDevice), null, List.of ());
        this.positions.add (this.root);
        this.layers = this.root.device.createLayerBank (LAYERS);
        this.layers.itemCount ().markInterested ();
        for (int i = 0; i < LAYERS; i++)
        {
            final DeviceLayer layer = this.layers.getItemAt (i);
            layer.exists ().markInterested ();
            layer.channelId ().markInterested ();
            final Device device = first (layer, instrument);
            final List<BooleanValue> deeper = new ArrayList<> ();
            if (reportsDeeperMachines)
            {
                // Detection only: a machine one level further down is reported, never controlled.
                final DeviceLayerBank inner = device.createLayerBank (LAYERS);
                for (int j = 0; j < LAYERS; j++)
                {
                    final BooleanValue exists = first (inner.getItemAt (j), drumMachine).exists ();
                    exists.markInterested ();
                    deeper.add (exists);
                }
            }
            this.positions.add (new Position (device, layer, deeper));
        }
    }

    private static Device first (final DeviceChain chain, final DeviceMatcher matcher)
    {
        final DeviceBank bank = chain.createDeviceBank (1);
        bank.setDeviceMatcher (matcher);
        return bank.getItemAt (0);
    }

    /** Every fixed position, the root first and then the eight layers in order. */
    public List<Position> positions () { return List.copyOf (this.positions); }

    /** The positions that hold a Drum Machine now, in tree order: one root or up to eight layers. */
    public List<Position> machines ()
    {
        final List<Position> found = new ArrayList<> ();
        for (final Position position : this.positions)
            if (position.present ()) found.add (position);
        return found;
    }

    /** A Drum Machine sits, or may sit, outside the positions read here. */
    public boolean limited ()
    {
        if (!this.rootIsContainer ()) return false;
        if (this.layers.itemCount ().get () > LAYERS) return true;
        for (final Position position : this.positions)
            if (position.hidesDeeperMachine ()) return true;
        return false;
    }

    private String trackId ()
    {
        if (!this.track.exists ().get ()) return "";
        final String id = this.track.channelId ().get ();
        return id == null ? "" : id;
    }

    private boolean rootIsContainer ()
    {
        return !this.trackId ().isBlank () && this.root.device.exists ().get () && !this.root.device.hasDrumPads ().get () &&
            this.root.device.hasLayers ().get ();
    }

    /** One fixed place a Drum Machine can be: the track's root, or a layer's first instrument. */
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
            device.exists ().markInterested ();
            device.hasDrumPads ().markInterested ();
            device.hasLayers ().markInterested ();
        }

        /** The permanent device proxy at this position. */
        public Device device () { return this.device; }

        /** True while a Drum Machine is at this position. */
        public boolean present () { return !this.identity ().isBlank (); }

        /**
         * The address of the machine here, or empty while there is none. A layer is addressed by
         * its channel UUID, so reordering layers moves the address with the layer.
         */
        public String identity ()
        {
            final String trackId = DrumMachines.this.trackId ();
            if (trackId.isBlank () || !this.device.exists ().get () || !this.device.hasDrumPads ().get ()) return "";
            if (this.layer == null) return trackId + "/drum";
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
