// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerNoteView;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.EditingPageState;
import de.mossgrabers.pull.core.api.ControllerPageRef;
import de.mossgrabers.pull.core.api.DesiredControllerWorkspace;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.SessionBankShape;
import de.mossgrabers.pull.core.view.CompiledWorkspace;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.Page;
import de.mossgrabers.pull.core.view.PageId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Declares pages and their fixed compositions over independently selected musical grids. */
public final class ControllerPages
{
    public static final String VS_LIVE_NAME = "VS Live";
    public static final SessionBankShape VS_LIVE_BANK = new SessionBankShape (8, 4);
    public static final SessionBankShape FULL_SESSION_BANK = new SessionBankShape (8, 8);
    private final ControllerPageCompositions compositions = new ControllerPageCompositions ();
    private final TrackDetailsView trackDetails;
    private final CompiledWorkspace trackColor;
    private final ControllerPageCompositions.Background note;
    private final ControllerPageCompositions.Background drum;
    private final ControllerPageCompositions.Background drumLegacy;
    private final ControllerPageCompositions.Background clipLength;
    private final ControllerPageCompositions.Background session;
    private final ControllerPageCompositions.Background sessionPending;
    private final ControllerPageCompositions.Background vsLive;

    public ControllerPages (final WorkspaceSelection selection, final ControllerLevelViews controls, final PageNavigation navigation, final TrackMixerPageState trackState)
    {
        this.trackDetails = new TrackDetailsView (controls.trackToggles ());
        this.trackColor = CompiledWorkspace.compile ("Track color", controls.composeWithoutNoteController (List.of (this.trackDetails, new TrackColorPickerView (this.trackDetails))));
        final ControllerView drumControls = new DrumControlPadView ();
        final SessionView sessionGrid = SessionView.full ();
        final List<ControllerView> drumViews = List.of (new DrumPlayPadView (), new DrumOctaveView (), new DrumFillView (), drumControls, new DrumRateView ());
        final ControllerView legacyDisplay = new LegacyPageDisplayView (navigation);
        final List<ControllerView> legacyPage = List.of (legacyDisplay);
        this.note = background ("Pull", SessionBankShape.empty (), List.of (), true, false, legacyPage);
        this.drum = background ("Pull Drum", SessionBankShape.empty (), drumViews, true, true, legacyPage);
        this.drumLegacy = background ("Pull Drum", SessionBankShape.empty (), drumViews, true, false, legacyPage);
        this.clipLength = background ("Clip Length", SessionBankShape.empty (), List.of (new ClipLengthView ()), true, false, legacyPage);
        final List<ControllerView> sessionLegacyPage = List.of (sessionGrid.legacyPageNavigation (), legacyDisplay);
        this.session = background ("Session", FULL_SESSION_BANK, List.of (sessionGrid), true, true, sessionLegacyPage);
        this.sessionPending = background ("Session destination", FULL_SESSION_BANK, List.of (new SessionTemporarySelectionView (selection), sessionGrid), false, true, sessionLegacyPage);
        this.vsLive = background (VS_LIVE_NAME, VS_LIVE_BANK, List.of (new SessionNavigationView (), SessionView.upper (true), new DrumPlayPadView (), new DrumOctaveView (), new DrumFillView (), new DrumControllerView (), drumControls, new DrumRateView ()), false, true, List.of (legacyDisplay));

        final ControllerView mixerNavigation = new NavigationView (NavigationView.Horizontal.MIXER);
        final ControllerView otherNavigation = new NavigationView (NavigationView.Horizontal.INERT);
        final ControllerView footer = new CurrentTrackFooterView (navigation, controls.trackToggles ());
        final AutomationOverrides overrides = controls.automationOverrides ();
        final MeterPeaks peaks = controls.meterPeaks ();
        final Page normalTrack = new Page (PageId.TRACK, List.of (new TrackMixerControlsView (trackState, true, overrides, peaks), footer), mixerNavigation);
        final Page vsTrack = new Page (PageId.TRACK, List.of (new TrackMixerControlsView (trackState, false, overrides, peaks), footer), mixerNavigation);
        final ControllerView macroControls = new ProjectMacroControlsView (overrides);
        final List<Page> shared = new ArrayList<> ();
        shared.add (new Page (PageId.PROJECT_MACROS, List.of (macroControls, footer), otherNavigation));
        shared.add (new Page (PageId.MASTER, List.of (new MasterControlView (overrides, peaks)), Optional.of (otherNavigation), Set.of (ParameterSlot.MASTER_MIX_VOLUME, ParameterSlot.MASTER_MIX_PAN)));
        shared.add (new Page (PageId.FRAME, List.of (new FramePageView ()), otherNavigation));
        shared.add (new Page (PageId.ACCENT, List.of (new AccentPageView (navigation), footer), otherNavigation));
        shared.add (new Page (PageId.INFO, List.of (new ConfigurationPageView (ConfigurationPageView.Kind.INFO, navigation), footer), otherNavigation));
        shared.add (new Page (PageId.SETUP, List.of (new ConfigurationPageView (ConfigurationPageView.Kind.SETUP, navigation), footer), otherNavigation));
        shared.add (new Page (PageId.RIBBON, List.of (new RibbonPageView (navigation)), otherNavigation));
        shared.add (new Page (PageId.SCALES, List.of (new ScalesPageView (navigation)), otherNavigation));
        shared.add (new Page (PageId.METRONOME, controls.metronomePage (), otherNavigation));
        shared.add (new Page (PageId.AUTOMATION, controls.automationPage (), otherNavigation));
        shared.add (new Page (PageId.VOLUME, List.of (new GlobalMixerControlsView (GlobalMixerControlsView.Role.VOLUME, navigation, overrides, peaks), footer), mixerNavigation));
        shared.add (new Page (PageId.PAN, List.of (new GlobalMixerControlsView (GlobalMixerControlsView.Role.PAN, navigation, overrides, peaks), footer), mixerNavigation));
        for (int index = 0; index < ParameterSlot.BANK_SIZE; index++)
            shared.add (new Page (PageId.send (index), List.of (GlobalMixerControlsView.send (index, navigation, overrides, peaks), footer), mixerNavigation));
        final ControllerView deviceKnobs = new DeviceRemoteControlsView ();
        final ControllerView parameterPages = new DeviceNavigationView (false);
        shared.add (new Page (PageId.DEVICES, List.of (deviceKnobs, new DeviceListView (navigation, overrides), footer), new DeviceNavigationView (true)));
        shared.add (new Page (PageId.DEVICE_BANKS, List.of (deviceKnobs, DeviceMenuView.banks (navigation, overrides)), parameterPages));
        shared.add (new Page (PageId.DEVICE_CHAINS, List.of (deviceKnobs, DeviceMenuView.chains (navigation, overrides)), parameterPages));
        final ControllerView layerRow = new LayerRowView (navigation);
        final ControllerView layerNavigation = new LayerNavigationView ();
        LayerMixView.all (navigation, overrides, peaks).forEach ((bank, mix) -> shared.add (new Page (PageId.layer (bank), List.of (mix, layerRow), layerNavigation)));
        final List<Page> normal = new ArrayList<> (shared);
        normal.add (normalTrack);
        for (final var background: List.of (this.note, this.drum, this.drumLegacy, this.clipLength, this.session, this.sessionPending))
            this.compositions.register (controls, background, normal, this.trackDetails);
        shared.add (vsTrack);
        this.compositions.register (controls, this.vsLive, shared, this.trackDetails);
    }

    public CompiledWorkspace select (final ControllerPageRef page, final WorkspaceSelection selection, final ControllerSnapshot snapshot)
    {
        final var background = this.background (selection, snapshot);
        if (page.kind () == ControllerPageRef.Kind.CORE) return this.compositions.select (new PageId (page.id ()), background);
        if ("TRACK_DETAILS".equals (page.id ()) && this.trackDetails.pickingColor (TrackDetailsView.selectedTrack (snapshot)))
            return this.trackColor;
        final var parameters = this.compositions.deviceParameters (background, page.id ());
        if (parameters != null) return parameters;
        final var observed = snapshot.bridge ().pageDisplay ();
        if ("CLIP".equals (page.id ()) && "CLIP".equals (observed.modeId ()) && observed.state () instanceof final EditingPageState.Clip clip && clip.pianoRoll ())
            return this.compositions.pianoRoll (background);
        return this.compositions.legacy (background);
    }

    public Set<ParameterSlot> indications (final ControllerPageRef page, final WorkspaceSelection selection, final ControllerSnapshot snapshot)
    {
        return page.kind () == ControllerPageRef.Kind.CORE ? this.compositions.definition (new PageId (page.id ()), this.background (selection, snapshot)).parameterIndications () : Set.of ();
    }

    public DesiredControllerWorkspace hostWorkspace (final CompiledWorkspace active, final WorkspaceSelection selection, final ControllerSnapshot snapshot)
    {
        // The picker replaces pad input and output while the underlying Session bank stays allocated.
        return (active == this.trackColor ? this.compositions.deviceParameters (this.background (selection, snapshot), "TRACK_DETAILS") : active).desiredControllerWorkspace ();
    }

    private ControllerPageCompositions.Background background (final WorkspaceSelection selection, final ControllerSnapshot snapshot)
    {
        if (selection.active () == WorkspaceSelection.Id.VS_LIVE) return this.vsLive;
        if (selection.pendingDestination () == WorkspaceSelection.Destination.SESSION) return this.sessionPending;
        if (selection.pendingDestination () == WorkspaceSelection.Destination.NOTE) return this.note;
        if (selection.selectedDestination () == WorkspaceSelection.Destination.SESSION || selection.selectedDestination () != WorkspaceSelection.Destination.NOTE && "SESSION".equals (snapshot.bridge ().layout ().viewId ())) return this.session;
        if (ControllerNoteView.fromStableId (snapshot.bridge ().layout ().viewId ()) == ControllerNoteView.CLIP_LENGTH) return this.clipLength;
        if (snapshot.bridge ().layout ().drumLayoutActive ()) return snapshot.bridge ().layout ().drumControllerEngaged () ? this.drum : this.drumLegacy;
        return this.note;
    }

    private static ControllerPageCompositions.Background background (final String name, final SessionBankShape bank, final List<ControllerView> views, final boolean note, final boolean raw, final List<ControllerView> legacy)
    {
        return new ControllerPageCompositions.Background (name, bank, views, note, raw, legacy);
    }
}
