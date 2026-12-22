// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DesiredPadsTarget;
import de.mossgrabers.pull.core.api.GroupChildrenSnapshot;
import de.mossgrabers.pull.core.api.SelectedTrackSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.ViewProfile;

import java.util.List;
import java.util.Set;

/**
 * Chooses which track the pads address while a group is selected: its first direct child that
 * can take notes and holds a Drum Machine. A group without such a child keeps the pads on the
 * group itself, like any selected track. The selection is never changed.
 */
public final class GroupPadsTargetView implements ControllerView
{
    private DesiredPadsTarget desired = DesiredPadsTarget.inactive ();

    @Override public String id () { return "group-pads-target"; }
    @Override public ViewProfile profile () { return ViewProfile.fixed ("group-pads-target", Set.of (), Set.of ()); }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.SELECTED_TRACK, BridgeSubscription.NOTE_VIEW); }
    @Override public DesiredPadsTarget desiredPadsTarget () { return this.desired; }
    @Override public void start (final ControllerSnapshot snapshot) { this.desired = choose (snapshot); }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        this.desired = choose (snapshot);
        return List.of ();
    }

    static DesiredPadsTarget choose (final ControllerSnapshot snapshot)
    {
        final SelectedTrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        final GroupChildrenSnapshot children = snapshot.bridge ().noteView ().groupChildren ();
        if (!selected.exists () || !selected.group () || selected.generation () != children.selectionGeneration () || !selected.channelId ().equals (children.selectionId ()))
            return DesiredPadsTarget.inactive ();
        return children.children ().stream ().filter (child -> child.canHoldNotes () && child.hasDrumMachine ()).findFirst ()
            .map (child -> new DesiredPadsTarget (children.selectionGeneration (), children.selectionId (), child.channelId ()))
            .orElse (DesiredPadsTarget.inactive ());
    }
}
