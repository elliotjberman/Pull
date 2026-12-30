// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot.Layer;
import de.mossgrabers.pull.core.api.DeviceLocation;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.ScrollLayers;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.SelectLayer;
import de.mossgrabers.pull.core.api.event.CoreEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Left and right go to the previous and next eight layers or sixteen drum pads, and select the first once Bitwig shows them. */
final class LayerNavigationView extends NavigationView
{
    private Shown leaving;

    LayerNavigationView () { super (Horizontal.INERT); }

    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CURRENT_TRACK_BANK, BridgeSubscription.SELECTED_DEVICE, BridgeSubscription.DEVICE_LAYERS); }
    @Override public void deactivate () { this.leaving = null; }

    @Override
    List<CoreEffect> horizontal (final boolean right, final boolean shift, final ControllerSnapshot snapshot)
    {
        if (!this.canGo (right, shift, snapshot))
            return List.of ();
        this.leaving = Shown.in (snapshot);
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        return List.of (new DeviceEffect (this.leaving.device (), new ScrollLayers (Math.max (0, layers.first () + (right ? 1 : -1) * layers.layers ().size ()))));
    }

    @Override
    boolean canGo (final boolean right, final boolean shift, final ControllerSnapshot snapshot)
    {
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        return snapshot.bridge ().selectedDevice ().exists () && (right ? layers.first () + layers.layers ().size () < layers.count () : layers.first () > 0);
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (super.handle (event, snapshot));
        final Shown now = Shown.in (snapshot);
        if (this.leaving != null && !now.device ().equals (this.leaving.device ()))
            this.leaving = null;
        if (this.leaving != null && now.first () != this.leaving.first () && !now.layers ().equals (this.leaving.layers ()))
        {
            this.leaving = null;
            now.layers ().stream ().filter (id -> !id.isEmpty ()).findFirst ().ifPresent (id -> effects.add (new DeviceEffect (now.device (), new SelectLayer (id))));
        }
        return effects;
    }

    /** Which layers Bitwig shows. */
    private record Shown (DeviceLocation device, int first, List<String> layers)
    {
        private static Shown in (final ControllerSnapshot snapshot)
        {
            final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
            return new Shown (snapshot.bridge ().selectedDevice ().location (), layers.first (), layers.layers ().stream ().map (Layer::id).toList ());
        }
    }
}
