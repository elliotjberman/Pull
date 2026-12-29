// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.SessionBankShape;
import de.mossgrabers.pull.core.api.ParameterBankId;
import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.view.ViewProfile;
import java.util.Set;
import de.mossgrabers.pull.core.view.CompiledWorkspace;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.Page;
import de.mossgrabers.pull.core.view.PageId;
import de.mossgrabers.pull.core.view.SurfaceArea;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Compiles typed pages over retained grids without consulting a stable mode registry. */
public final class ControllerPageCompositions
{
    private static final ControllerView PIANO_ROLL_OBSERVATION = new ControllerView ()
    {
        @Override public String id () { return "deferred-piano-roll"; }
        @Override public ViewProfile profile () { return ViewProfile.fixed ("deferred-piano-roll", Set.of (), Set.of ()); }
        @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CONTROLLER_PAGE_DISPLAY); }
    };

    /** A fixed grid/musical profile. All page variants reuse these exact view instances. */
    public record Background (String name, SessionBankShape sessionBank, List<ControllerView> views, boolean noteController, boolean rawPitchBend, List<ControllerView> legacyPageViews)
    {
        public Background
        {
            name = Objects.requireNonNull (name, "name");
            sessionBank = Objects.requireNonNull (sessionBank, "sessionBank");
            views = List.copyOf (Objects.requireNonNull (views, "views"));
            legacyPageViews = List.copyOf (Objects.requireNonNull (legacyPageViews, "legacyPageViews"));
        }
    }

    private final Map<Background, Map<PageId, Entry>> pages = new LinkedHashMap<> ();
    private final Map<Background, CompiledWorkspace> legacy = new LinkedHashMap<> ();
    private final Map<Background, Map<String, CompiledWorkspace>> deviceParameters = new LinkedHashMap<> ();
    private final Map<Background, CompiledWorkspace> pianoRoll = new LinkedHashMap<> ();

    /** Declare all page variants of a background once, validating every physical composition. */
    public void register (final ControllerLevelViews controllerViews, final Background background, final List<Page> definitions, final TrackDetailsView details)
    {
        Objects.requireNonNull (controllerViews, "controllerViews");
        Objects.requireNonNull (background, "background");
        if (this.pages.containsKey (background))
            throw new IllegalStateException ("Background is already compiled: " + background.name ());
        final Map<PageId, Entry> compiled = new LinkedHashMap<> ();
        final boolean gridOwnsArrows = background.views ().stream ().flatMap (view -> view.claims ().stream ()).anyMatch (claim -> claim.area () == SurfaceArea.NAVIGATION_ARROWS);
        for (final Page page: List.copyOf (definitions))
        {
            final List<ControllerView> selectedViews = new ArrayList<> (page.views ());
            if (!gridOwnsArrows)
                page.navigation ().ifPresent (selectedViews::add);
            final CompiledWorkspace workspace = compile (controllerViews, background, page.id ().value (), selectedViews);
            if (compiled.putIfAbsent (page.id (), new Entry (page, workspace)) != null)
                throw new IllegalArgumentException ("Duplicate page definition: " + page.id ());
        }
        this.pages.put (background, Map.copyOf (compiled));
        this.legacy.put (background, compile (controllerViews, background, "legacy", background.legacyPageViews ()));
        final List<ControllerView> deviceViews = new ArrayList<> (background.legacyPageViews ().stream ()
            .filter (view -> !(view instanceof LegacyPageDisplayView)).toList ());
        deviceViews.add (new DeviceRemoteControlsView (controllerViews.automationOverrides ()));
        final Map<String, CompiledWorkspace> parameterPages = new LinkedHashMap<> ();
        final List<ControllerView> detailViews = new ArrayList<> (deviceViews);
        detailViews.set (detailViews.size () - 1, details);
        parameterPages.put ("TRACK_DETAILS", compile (controllerViews, background, details.id (), detailViews));
        final var remotes = compile (controllerViews, background, "device-parameters", deviceViews);
        parameterPages.put ("DEVICE_PARAMS", remotes);
        parameterPages.put ("DEVICE_CHAINS", remotes);
        for (final ParameterBankId bank: ParameterBankId.values ())
        {
            if (!bank.isLayer () || bank == ParameterBankId.SELECTED_LAYER_SENDS) continue;
            final String mode = bank == ParameterBankId.SELECTED_LAYER ? "DEVICE_LAYER" : "DEVICE_" + bank.name ();
            final List<ControllerView> layerViews = new ArrayList<> (deviceViews);
            layerViews.set (layerViews.size () - 1, new ChannelParameterControlsView (mode, bank, controllerViews.automationOverrides ()));
            parameterPages.put (mode, compile (controllerViews, background, mode, layerViews));
        }
        for (final ControllerView view: List.of (new ChannelParameterControlsView ("CROSSFADER", ParameterBankId.TRACK_CROSSFADE, controllerViews.automationOverrides ()), new GrooveParameterControlsView (), new NoteParameterControlsView ()))
        {
            final List<ControllerView> views = new ArrayList<> (deviceViews);
            views.set (views.size () - 1, view);
            parameterPages.put (view instanceof GrooveParameterControlsView ? "GROOVE" : view instanceof NoteParameterControlsView ? "NOTE" : "CROSSFADER", compile (controllerViews, background, view.id (), views));
        }
        this.deviceParameters.put (background, Map.copyOf (parameterPages));
        // The explicitly deferred piano roll keeps its original unclaimed stable display.
        this.pianoRoll.put (background, compile (controllerViews, background, "piano-roll", background.legacyPageViews ().stream ().map (view -> view instanceof LegacyPageDisplayView ? PIANO_ROLL_OBSERVATION : view).toList ()));
    }

    public CompiledWorkspace select (final PageId page, final Background background)
    {
        return this.entry (page, background).workspace ();
    }

    public Page definition (final PageId page, final Background background)
    {
        return this.entry (page, background).definition ();
    }

    public CompiledWorkspace legacy (final Background background)
    {
        return Objects.requireNonNull (this.legacy.get (background), "Declared background");
    }

    public CompiledWorkspace deviceParameters (final Background background, final String mode)
    {
        return this.deviceParameters.get (background).get (mode);
    }

    public CompiledWorkspace pianoRoll (final Background background)
    {
        return Objects.requireNonNull (this.pianoRoll.get (background), "Declared background");
    }

    private Entry entry (final PageId page, final Background background)
    {
        final Map<PageId, Entry> available = Objects.requireNonNull (this.pages.get (background), "Declared background");
        return Objects.requireNonNull (available.get (page), "Declared page " + page.value () + " for " + background.name ());
    }

    private static CompiledWorkspace compile (final ControllerLevelViews controllerViews, final Background background, final String page, final List<ControllerView> pageViews)
    {
        final List<ControllerView> views = new ArrayList<> (pageViews);
        views.addAll (background.views ());
        final List<ControllerView> composed = background.rawPitchBend () ? controllerViews.composeWithRawPitchBend (views, background.noteController ()) : background.noteController () ? controllerViews.compose (views) : controllerViews.composeWithoutNoteController (views);
        return CompiledWorkspace.compile (background.name () + " / " + page, background.sessionBank (), composed);
    }

    private record Entry (Page definition, CompiledWorkspace workspace) { }
}
