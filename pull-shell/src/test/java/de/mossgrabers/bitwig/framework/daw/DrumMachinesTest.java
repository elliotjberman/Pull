// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.bitwig.framework.daw;

import static de.mossgrabers.pull.shell.testing.TestProxies.nativeProxy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bitwig.extension.controller.api.BooleanValue;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.Device;
import com.bitwig.extension.controller.api.DeviceBank;
import com.bitwig.extension.controller.api.DeviceLayer;
import com.bitwig.extension.controller.api.DeviceLayerBank;
import com.bitwig.extension.controller.api.DeviceMatcher;
import com.bitwig.extension.controller.api.IntegerValue;
import com.bitwig.extension.controller.api.StringValue;
import com.bitwig.extension.controller.api.Track;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;


/**
 * Drum Machine lookup against a fake that models Bitwig's matcher-filtered bank items. The fake
 * rejects every API call the lookup is not meant to make, so a cursor device, a pin, a selection
 * or an equality value would fail these tests.
 */
class DrumMachinesTest
{
    @Test
    void aTopLevelDrumMachineIsTheTracksOnlyMachine ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (noteEffect ());
        fake.chain.add (drumMachine ());
        fake.chain.add (audioEffect ());

        assertEquals (List.of ("track-a/drum"), fake.identities ());
        assertFalse (fake.machines.limited ());
    }


    @Test
    void aDrumMachineIsALeafEvenWhenItsPadsHoldDrumMachines ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (drumMachine (layer ("pad-kick", drumMachine ()), layer ("pad-snare", layerContainer (layer ("deep", drumMachine ())))));

        assertEquals (List.of ("track-a/drum"), fake.identities ());
        assertFalse (fake.machines.limited (), "pad contents are not searched, so nothing is missing");
    }


    @Test
    void machinesInTheLayersOfTheTracksInstrumentAreFoundInLayerOrder ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (layerContainer (
            layer ("dry", noteEffect (), drumMachine (), audioEffect ()),
            layer ("bass", synth ()),
            layer ("empty"),
            layer ("spread", drumMachine ())));

        assertEquals (List.of ("track-a/drum/dry", "track-a/drum/spread"), fake.identities ());
        assertEquals (List.of (Integer.valueOf (1), Integer.valueOf (4)), fake.positionIndices ());
        assertFalse (fake.machines.limited ());
    }


    @Test
    void aLayerMachineKeepsItsAddressWhenAnotherLayerIsRemoved ()
    {
        final Fake fake = new Fake ();
        final Dev container = layerContainer (layer ("dry", drumMachine ()), layer ("spread", drumMachine ()));
        fake.chain.add (container);
        assertEquals (List.of ("track-a/drum/dry", "track-a/drum/spread"), fake.identities ());

        container.layers.remove (0);

        assertEquals (List.of ("track-a/drum/spread"), fake.identities ());
        assertEquals (List.of (Integer.valueOf (1)), fake.positionIndices (), "the bank position moved; the address did not");
    }


    @Test
    void onlyTheFirstInstrumentOfAChainIsRead ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (synth ());
        fake.chain.add (drumMachine ());
        assertEquals (List.of (), fake.identities ());

        fake.chain.remove (0);
        assertEquals (List.of ("track-a/drum"), fake.identities ());
    }


    @Test
    void aTrackWithoutAnInstrumentHasNoMachines ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (audioEffect ());

        assertEquals (List.of (), fake.identities ());
        assertFalse (fake.machines.limited ());
    }


    @Test
    void machinesInTheLayersOfAnFxLayerAreFoundWhenNoInstrumentComesBeforeIt ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (noteEffect ());
        fake.chain.add (fxLayer (layer ("kit", drumMachine ()), layer ("wet", audioEffect ())));
        fake.chain.add (audioEffect ());

        assertEquals (List.of ("track-a/drum/kit"), fake.identities ());
        assertFalse (fake.machines.limited ());
    }


    @Test
    void anFxLayerBehindTheTracksInstrumentIsNotRead ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (synth ());
        fake.chain.add (fxLayer (layer ("kit", drumMachine ())));

        assertEquals (List.of (), fake.identities ());
    }


    @Test
    void anFxLayerInsideALayerIsNotRead ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (layerContainer (layer ("outer", fxLayer (layer ("kit", drumMachine ())))));

        assertEquals (List.of (), fake.identities ());
        assertFalse (fake.machines.limited (), "only a layer's instrument is checked for a deeper machine");
    }


    @Test
    void aPresenceOnlyInstanceFindsTheSameMachinesWithoutTheDetectionBanks ()
    {
        final Fake full = new Fake ();
        final Fake light = new Fake (false);
        final Dev inner = layerContainer (layer ("inner-kit", drumMachine ()));
        for (final Fake fake : List.of (full, light))
            fake.chain.add (layerContainer (layer ("kit", drumMachine ()), layer ("nested", inner)));

        assertEquals (full.identities (), light.identities ());
        assertTrue (full.machines.limited ());
        assertFalse (light.machines.limited (), "it has no banks to see the deeper machine with");
        // Per layer the full instance adds one layer bank, its eight layers, and a bank and a device for each.
        assertEquals (DrumMachines.LAYERS * (1 + DrumMachines.LAYERS * 3), full.proxiesCreated - light.proxiesCreated);
    }


    @Test
    void reportsALimitWhenTheContainerHasMoreLayersThanAreRead ()
    {
        final Fake fake = new Fake ();
        final Dev container = layerContainer ();
        for (int i = 0; i < DrumMachines.LAYERS; i++)
            container.layers.add (layer ("layer-" + i, drumMachine ()));
        fake.chain.add (container);
        assertEquals (DrumMachines.LAYERS, fake.identities ().size ());
        assertFalse (fake.machines.limited ());

        container.layers.add (layer ("layer-8", drumMachine ()));

        assertEquals (DrumMachines.LAYERS, fake.identities ().size ());
        assertFalse (fake.identities ().contains ("track-a/drum/layer-8"));
        assertTrue (fake.machines.limited ());
    }


    @Test
    void reportsALimitWhenALayerHidesAMachineOneLevelDeeper ()
    {
        final Fake fake = new Fake ();
        final Dev inner = layerContainer (layer ("inner-synth", synth ()));
        fake.chain.add (layerContainer (layer ("kit", drumMachine ()), layer ("nested", inner)));
        assertEquals (List.of ("track-a/drum/kit"), fake.identities ());
        assertFalse (fake.machines.limited (), "a nested container without a Drum Machine hides nothing");

        inner.layers.add (layer ("inner-kit", drumMachine ()));

        assertEquals (List.of ("track-a/drum/kit"), fake.identities (), "the deeper machine is reported, not controlled");
        assertTrue (fake.machines.limited ());
    }


    @Test
    void theTrackIsPartOfEveryAddressAndAMissingTrackHasNoMachines ()
    {
        final Fake fake = new Fake ();
        fake.chain.add (layerContainer (layer ("kit", drumMachine ())));
        assertEquals (List.of ("track-a/drum/kit"), fake.identities ());

        fake.trackId = "track-b";
        assertEquals (List.of ("track-b/drum/kit"), fake.identities ());

        fake.trackExists = false;
        assertEquals (List.of (), fake.identities ());
        assertFalse (fake.machines.limited ());
    }


    @Test
    void everyPositionIsAPermanentProxyInstalledOnce ()
    {
        final Fake fake = new Fake ();
        final List<Device> before = fake.machines.positions ().stream ().map (DrumMachines.Position::device).toList ();
        assertEquals (1 + DrumMachines.LAYERS, before.size ());
        final int proxies = fake.proxiesCreated;

        fake.chain.add (layerContainer (layer ("kit", drumMachine ())));
        fake.identities ();
        fake.machines.limited ();

        assertEquals (before, fake.machines.positions ().stream ().map (DrumMachines.Position::device).toList ());
        assertEquals (proxies, fake.proxiesCreated, "reading machines must not create host objects");
    }


    private enum Kind
    {
        SYNTH, DRUM_MACHINE, LAYER_CONTAINER, FX_LAYER, NOTE_EFFECT, AUDIO_EFFECT
    }


    private static final class Dev
    {
        private final Kind kind;
        private final List<Layer> layers = new ArrayList<> ();

        private Dev (final Kind kind, final Layer... layers)
        {
            this.kind = kind;
            this.layers.addAll (Arrays.asList (layers));
        }

        private boolean instrument () { return this.kind == Kind.SYNTH || this.kind == Kind.DRUM_MACHINE || this.kind == Kind.LAYER_CONTAINER; }
    }


    private record Layer (String id, List<Dev> chain) { }


    private static Dev synth () { return new Dev (Kind.SYNTH); }
    private static Dev noteEffect () { return new Dev (Kind.NOTE_EFFECT); }
    private static Dev audioEffect () { return new Dev (Kind.AUDIO_EFFECT); }
    /** Bitwig lists a Drum Machine's pads as its layers, so a fake machine takes layers too. */
    private static Dev drumMachine (final Layer... pads) { return new Dev (Kind.DRUM_MACHINE, pads); }
    private static Dev layerContainer (final Layer... layers) { return new Dev (Kind.LAYER_CONTAINER, layers); }
    /** An audio effect with layers; Bitwig does not class it as an instrument. */
    private static Dev fxLayer (final Layer... layers) { return new Dev (Kind.FX_LAYER, layers); }
    private static Layer layer (final String id, final Dev... chain) { return new Layer (id, new ArrayList<> (Arrays.asList (chain))); }


    private static final class Fake
    {
        private final List<Dev> chain = new ArrayList<> ();
        private String trackId = "track-a";
        private boolean trackExists = true;
        /** Banks, devices and layers handed out; value accessors are not host-object creation. */
        private int proxiesCreated;
        private final DeviceMatcher instrumentMatcher = nativeProxy (DeviceMatcher.class, Fake::unexpected);
        private final DeviceMatcher drumMachineMatcher = nativeProxy (DeviceMatcher.class, Fake::unexpected);
        private final DeviceMatcher fxLayerMatcher = nativeProxy (DeviceMatcher.class, Fake::unexpected);
        private final DeviceMatcher rootMatcher = nativeProxy (DeviceMatcher.class, Fake::unexpected);
        private final DrumMachines machines;


        private Fake ()
        {
            this (true);
        }


        private Fake (final boolean reportsDeeperMachines)
        {
            final ControllerHost host = nativeProxy (ControllerHost.class, (name, args) -> switch (name)
            {
                case "createInstrumentMatcher" -> this.instrumentMatcher;
                case "createBitwigDeviceMatcher" -> {
                    if (DrumMachines.FX_LAYER.equals (args[0])) yield this.fxLayerMatcher;
                    assertEquals (ModelImpl.INSTRUMENT_DRUM_MACHINE, args[0]);
                    yield this.drumMachineMatcher;
                }
                case "createOrDeviceMatcher" -> {
                    assertEquals (List.of (this.instrumentMatcher, this.fxLayerMatcher), Arrays.asList ((DeviceMatcher []) args[0]));
                    yield this.rootMatcher;
                }
                default -> unexpected (name, args);
            });
            final Track track = nativeProxy (Track.class, (name, args) -> switch (name)
            {
                case "exists" -> this.bool ( () -> this.trackExists);
                case "channelId" -> this.string ( () -> this.trackId);
                case "createDeviceBank" -> this.deviceBank (args, () -> this.trackExists ? this.chain : List.of ());
                default -> unexpected (name, args);
            });
            this.machines = reportsDeeperMachines ? new DrumMachines (host, track) : new DrumMachines (host, track, false);
        }


        private List<String> identities ()
        {
            return this.machines.machines ().stream ().map (DrumMachines.Position::identity).toList ();
        }


        private List<Integer> positionIndices ()
        {
            final List<DrumMachines.Position> positions = this.machines.positions ();
            return this.machines.machines ().stream ().map (position -> Integer.valueOf (positions.indexOf (position))).toList ();
        }


        /** A one-item bank whose item is the first device in the chain that its matcher accepts. */
        private DeviceBank deviceBank (final Object [] args, final Supplier<List<Dev>> devices)
        {
            assertEquals (Integer.valueOf (1), args[0]);
            this.proxiesCreated++;
            final AtomicReference<DeviceMatcher> matcher = new AtomicReference<> ();
            final Supplier<Dev> first = () -> devices.get ().stream ().filter (device -> {
                if (matcher.get () == this.instrumentMatcher) return device.instrument ();
                if (matcher.get () == this.rootMatcher) return device.instrument () || device.kind == Kind.FX_LAYER;
                if (matcher.get () == this.drumMachineMatcher) return device.kind == Kind.DRUM_MACHINE;
                return true;
            }).findFirst ().orElse (null);
            final Device item = this.device (first);
            return nativeProxy (DeviceBank.class, (name, bankArgs) -> switch (name)
            {
                case "setDeviceMatcher" -> {
                    matcher.set ((DeviceMatcher) bankArgs[0]);
                    yield null;
                }
                case "getItemAt" -> {
                    assertEquals (Integer.valueOf (0), bankArgs[0]);
                    yield item;
                }
                default -> unexpected (name, bankArgs);
            });
        }


        private Device device (final Supplier<Dev> at)
        {
            this.proxiesCreated++;
            return nativeProxy (Device.class, (name, args) -> switch (name)
            {
                case "exists" -> this.bool ( () -> at.get () != null);
                case "hasDrumPads" -> this.bool ( () -> at.get () != null && at.get ().kind == Kind.DRUM_MACHINE);
                case "hasLayers" -> this.bool ( () -> at.get () != null && (at.get ().kind == Kind.DRUM_MACHINE || at.get ().kind == Kind.LAYER_CONTAINER || at.get ().kind == Kind.FX_LAYER));
                case "createLayerBank" -> this.layerBank (args, () -> at.get () == null ? List.of () : at.get ().layers);
                default -> unexpected (name, args);
            });
        }


        private DeviceLayerBank layerBank (final Object [] args, final Supplier<List<Layer>> layers)
        {
            assertEquals (Integer.valueOf (DrumMachines.LAYERS), args[0]);
            this.proxiesCreated++;
            final List<DeviceLayer> items = new ArrayList<> ();
            for (int i = 0; i < DrumMachines.LAYERS; i++)
            {
                final int index = i;
                final Supplier<Layer> at = () -> index < layers.get ().size () ? layers.get ().get (index) : null;
                this.proxiesCreated++;
                items.add (nativeProxy (DeviceLayer.class, (name, layerArgs) -> switch (name)
                {
                    case "exists" -> this.bool ( () -> at.get () != null);
                    case "channelId" -> this.string ( () -> at.get () == null ? "" : at.get ().id ());
                    case "createDeviceBank" -> this.deviceBank (layerArgs, () -> at.get () == null ? List.of () : at.get ().chain ());
                    default -> unexpected (name, layerArgs);
                }));
            }
            return nativeProxy (DeviceLayerBank.class, (name, bankArgs) -> switch (name)
            {
                case "itemCount" -> nativeProxy (IntegerValue.class, (valueName, valueArgs) -> "get".equals (valueName) ? Integer.valueOf (layers.get ().size ()) : unexpected (valueName, valueArgs));
                case "getItemAt" -> items.get (((Integer) bankArgs[0]).intValue ());
                default -> unexpected (name, bankArgs);
            });
        }


        private BooleanValue bool (final BooleanSupplier value)
        {
            return nativeProxy (BooleanValue.class, (name, args) -> "get".equals (name) ? Boolean.valueOf (value.getAsBoolean ()) : unexpected (name, args));
        }


        private StringValue string (final Supplier<String> value)
        {
            return nativeProxy (StringValue.class, (name, args) -> "get".equals (name) ? value.get () : unexpected (name, args));
        }


        private static Object unexpected (final String name, final Object [] args)
        {
            throw new AssertionError ("unexpected host call: " + name);
        }
    }
}
