// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import com.bitwig.extension.controller.api.Application;
import com.bitwig.extension.controller.api.Arranger;
import com.bitwig.extension.controller.api.BooleanValue;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.CursorDeviceFollowMode;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.LastClickedParameter;
import com.bitwig.extension.controller.api.MasterTrack;
import com.bitwig.extension.controller.api.PinnableCursorDevice;
import com.bitwig.extension.controller.api.Project;
import com.bitwig.extension.controller.api.SceneBank;
import com.bitwig.extension.controller.api.Track;
import com.bitwig.extension.controller.api.TrackBank;


import de.mossgrabers.bitwig.framework.daw.data.CursorDeviceImpl;
import de.mossgrabers.bitwig.framework.daw.data.CursorTrackImpl;
import de.mossgrabers.bitwig.framework.daw.data.DrumDeviceImpl;
import de.mossgrabers.bitwig.framework.daw.data.FocusedParameterImpl;
import de.mossgrabers.bitwig.framework.daw.data.MasterTrackImpl;
import de.mossgrabers.bitwig.framework.daw.data.TrackImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.AbstractTrackBankImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.EffectTrackBankImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.MarkerBankImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.SlotBankImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.TrackBankImpl;
import de.mossgrabers.framework.daw.AbstractModel;
import de.mossgrabers.framework.daw.DataSetup;
import de.mossgrabers.framework.daw.ModelSetup;
import de.mossgrabers.framework.daw.TrackBankPageSize;
import de.mossgrabers.framework.daw.clip.INoteClip;
import de.mossgrabers.framework.daw.data.ICursorTrack;
import de.mossgrabers.framework.daw.data.IDrumDevice;
import de.mossgrabers.framework.daw.data.ISlot;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.daw.data.bank.ISceneBank;
import de.mossgrabers.framework.daw.data.bank.ISlotBank;
import de.mossgrabers.framework.parameter.IFocusedParameter;
import de.mossgrabers.framework.scale.Scales;
import de.mossgrabers.framework.utils.FrameworkException;


/**
 * The model which contains all data and access to the DAW.
 *
 * @author Jürgen Moßgraber
 */
public class ModelImpl extends AbstractModel
{
    /** The UUID of the Drum Device. */
    public static final UUID               INSTRUMENT_DRUM_MACHINE = UUID.fromString ("8ea97e45-0255-40fd-bc7e-94419741e9d1");

    private final DrumMachines drumMachines;
    private final DrumMachines childMachines;
    private final GroupChildTarget groupChild;
    private final List<IDrumDevice> childDrumDevices = new ArrayList<> ();
    private final CursorTrack              selectionTarget;
    private final ControllerHost           controllerHost;
    private final CursorTrack              bwCursorTrack;
    private final Track                    rootTrackGroup;
    private final BooleanValue             masterTrackEqualsValue;
    private final Map<Integer, ISceneBank> sceneBanks              = HashMap.newHashMap (1);
    private final Map<Integer, ISlotBank>  slotBanks               = HashMap.newHashMap (1);
    private final SceneBank                sceneBank;
    private final List<AbstractTrackBankImpl> pendingTrackBanks = new ArrayList<> ();
    private final Map<CursorTrack, GroupNavigationHost> pendingGroupEntries = new IdentityHashMap<> ();
    private FocusedParameterImpl           focusedParameter        = null;


    /**
     * Constructor.
     *
     * @param modelSetup The configuration parameters for the model
     * @param dataSetup Some setup variables
     * @param controllerHost The controller host
     * @param scales The scales object
     */
    public ModelImpl (final ModelSetup modelSetup, final DataSetup dataSetup, final ControllerHost controllerHost, final Scales scales)
    {
        super (modelSetup, dataSetup, scales);

        this.controllerHost = controllerHost;

        final int numParamPages = this.modelSetup.getNumParamPages ();
        final int numParams = this.modelSetup.getNumParams ();

        final Application bwApplication = controllerHost.createApplication ();
        final Arranger bwArranger = controllerHost.createArranger ();

        this.application = new ApplicationImpl (this.host, bwApplication, bwArranger, this.valueChanger);
        final Project proj = controllerHost.getProject ();
        this.rootTrackGroup = proj.getRootTrackGroup ();
        this.project = new ProjectImpl (this.host, this.valueChanger, proj, bwApplication, numParamPages, numParams);

        this.transport = new TransportImpl (controllerHost, this.application, bwArranger, this.valueChanger, this.project::getIdentity);
        this.arranger = new ArrangerImpl (bwArranger);
        final int numMarkers = modelSetup.getNumMarkers ();
        if (numMarkers > 0)
            this.markerBank = new MarkerBankImpl (this.host, this.valueChanger, bwArranger, numMarkers, this.transport);

        this.mixer = new MixerImpl (controllerHost.createMixer ());
        this.groove = new GrooveImpl (controllerHost, this.valueChanger);

        final int numSends = this.modelSetup.getNumSends ();
        final int numScenes = this.modelSetup.getNumScenes ();

        //////////////////////////////////////////////////////////////////////////////
        // Create track banks

        this.bwCursorTrack = controllerHost.createCursorTrack ("MyCursorTrackID", "The Cursor Track", numSends, numScenes, true);
        final int numTracks = this.modelSetup.getNumTracks ();
        final TrackBank tb = this.createTrackBank (numTracks, numSends, numScenes);

        this.sceneBank = numScenes > 0 ? tb.sceneBank () : null;

        this.cursorTrack = new CursorTrackImpl (this, this.host, this.valueChanger, this.bwCursorTrack, this.rootTrackGroup, this.sceneBank, (ApplicationImpl) this.application, numSends, numScenes, numParamPages, numParams);
        this.configureTrack ((TrackImpl) this.cursorTrack, this.bwCursorTrack);

        final MasterTrack master = controllerHost.createMasterTrack (0);
        this.masterTrack = new MasterTrackImpl (this.host, this.valueChanger, master, this.bwCursorTrack, this.rootTrackGroup, (ApplicationImpl) this.application, this.sceneBank);
        this.configureTrack ((TrackImpl) this.masterTrack, this.bwCursorTrack);

        this.trackBank = new TrackBankImpl (this.host, (ApplicationImpl) this.application, this.valueChanger, tb, (CursorTrackImpl) this.cursorTrack, this.rootTrackGroup, numTracks, numScenes, numSends);
        this.configureTrackBank ((AbstractTrackBankImpl) this.trackBank);
        this.trackBanks.put (new TrackBankPageSize (numTracks, numScenes), this.trackBank);
        for (final TrackBankPageSize pageSize: this.modelSetup.getAdditionalTrackBanks ())
        {
            if (this.trackBanks.containsKey (pageSize))
                continue;
            final TrackBank additionalBank = this.createTrackBank (pageSize.tracks (), numSends, pageSize.scenes ());
            final TrackBankImpl additionalTrackBank = new TrackBankImpl (this.host, (ApplicationImpl) this.application, this.valueChanger, additionalBank, (CursorTrackImpl) this.cursorTrack, this.rootTrackGroup, pageSize.tracks (), pageSize.scenes (), numSends);
            this.configureTrackBank (additionalTrackBank);
            this.trackBanks.put (pageSize, additionalTrackBank);
        }

        final int numFxTracks = this.modelSetup.getNumFxTracks ();
        final TrackBank effectTrackBank = controllerHost.createEffectTrackBank (numFxTracks, numSends, numScenes);
        this.effectTrackBank = new EffectTrackBankImpl (this.host, this.valueChanger, effectTrackBank, (CursorTrackImpl) this.cursorTrack, this.rootTrackGroup, (ApplicationImpl) this.application, numFxTracks, numScenes, numSends, this.trackBank);
        this.configureTrackBank ((AbstractTrackBankImpl) this.effectTrackBank);

        //////////////////////////////////////////////////////////////////////////////
        // Create devices

        if (this.modelSetup.wantsFocusedParameter ())
        {
            final LastClickedParameter lcp = this.controllerHost.createLastClickedParameter ("LastHoveredParam", "Last hovered");
            this.focusedParameter = new FocusedParameterImpl (this.valueChanger, lcp.parameter ());
        }

        final int numDeviceLayers = this.modelSetup.getNumDeviceLayers ();
        final int numDrumPadLayers = this.modelSetup.getNumDrumPadLayers ();

        // Cursor device
        final PinnableCursorDevice mainCursorDevice = this.bwCursorTrack.createCursorDevice ("CURSOR_DEVICE", "Cursor device", numSends, CursorDeviceFollowMode.FOLLOW_SELECTION);
        this.cursorDevice = new CursorDeviceImpl (this.host, this.valueChanger, mainCursorDevice, modelSetup);

        // Drum Machines are read from the private selection-following track, the same proxy the
        // Push note route targets. The pinnable cursor track above only gates them, below.
        this.selectionTarget = ((HostImpl) this.host).selectionTargetTrack ();
        this.selectionTarget.exists ().markInterested ();
        this.selectionTarget.channelId ().markInterested ();
        this.groupChild = ((HostImpl) this.host).groupChildTarget ();
        this.drumMachines = new DrumMachines (controllerHost, this.selectionTarget);
        final BooleanSupplier onSelectedTrack = () -> this.drumMachinesFollowCursor () && !this.groupChild.engaged ();
        for (final DrumMachines.Position position : this.drumMachines.positions ())
            this.drumDevices.add (this.positionedDrumDevice (position, onSelectedTrack, numParamPages, numParams, numDeviceLayers, numDrumPadLayers));
        this.drumDevice = this.drumDevices.get (0);

        for (final int pageSize : modelSetup.wantsAdditionalDrumDevices ())
            this.additionalDrumDevices.put (Integer.valueOf (pageSize), this.drumMachines.positions ().stream ()
                .map (position -> this.positionedDrumDevice (position, onSelectedTrack, 0, 0, 0, pageSize)).toList ());

        // While a child of the selected group is engaged as the pads target, its machines take
        // the selected track's place. The additional page sizes above stay on the selected track.
        this.childMachines = new DrumMachines (controllerHost, this.groupChild.target ());
        final BooleanSupplier onGroupChild = () -> this.drumMachinesFollowCursor () && this.groupChild.engaged ();
        for (final DrumMachines.Position position : this.childMachines.positions ())
            this.childDrumDevices.add (this.positionedDrumDevice (position, onGroupChild, numParamPages, numParams, numDeviceLayers, numDrumPadLayers));

        final int numResults = this.modelSetup.getNumResults ();
        if (numResults > 0)
            this.browser = new BrowserImpl (this.host, controllerHost.createPopupBrowser (), this.bwCursorTrack, mainCursorDevice, this.modelSetup.getNumFilterColumnEntries (), numResults);

        this.masterTrackEqualsValue = mainCursorDevice.channel ().createEqualsValue (master);
        this.masterTrackEqualsValue.markInterested ();

        this.currentMainTrackBank = this.trackBank;
        this.currentTrackBank = this.currentMainTrackBank;

        controllerHost.scheduleTask (this::flushWorkaround, 4000);
    }


    private IDrumDevice positionedDrumDevice (final DrumMachines.Position position, final BooleanSupplier current, final int pages, final int params, final int layers, final int pads)
    {
        // A bank-item device has no send bank; never inherit the track's send capacity.
        return new DrumDeviceImpl (this.host, this.valueChanger, position.device (), "position", 0, pages, params, layers, pads)
        {
            @Override public boolean doesExist () { return current.getAsBoolean () && position.present () && super.doesExist (); }
            @Override public String getID () { return current.getAsBoolean () ? position.identity () : ""; }
        };
    }

    /**
     * The model's drum devices belong to the selected track, or to the child of the selected
     * group that is engaged as the pads target. They exist only while the pinnable cursor track
     * is that same selected track, so a pinned cursor is never shown another track's pads.
     */
    private boolean drumMachinesFollowCursor ()
    {
        if (!this.selectionTarget.exists ().get () || !this.cursorTrack.doesExist ()) return false;
        final String selected = this.selectionTarget.channelId ().get ();
        return selected != null && !selected.isBlank () && selected.equals (this.cursorTrack.getChannelID ());
    }

    private DrumMachines padsMachines () { return this.groupChild.engaged () ? this.childMachines : this.drumMachines; }

    private List<IDrumDevice> padsDevices () { return this.groupChild.engaged () ? this.childDrumDevices : this.drumDevices; }

    private List<Integer> drumMachineIndices ()
    {
        if (!this.drumMachinesFollowCursor ()) return List.of ();
        final DrumMachines machines = this.padsMachines ();
        final List<DrumMachines.Position> positions = machines.positions ();
        return machines.machines ().stream ().map (positions::indexOf).toList ();
    }

    @Override
    public List<IDrumDevice> getDrumDevices ()
    {
        return this.drumMachineIndices ().stream ().map (this.padsDevices ()::get).toList ();
    }

    @Override public boolean isDrumDeviceSearchLimited () { return this.drumMachinesFollowCursor () && this.padsMachines ().limited (); }

    @Override public IDrumDevice getDrumDevice ()
    {
        final List<Integer> found = this.drumMachineIndices ();
        return this.padsDevices ().get (found.isEmpty () ? 0 : found.get (0).intValue ());
    }

    @Override public IDrumDevice getDrumDevice (final int pageSize)
    {
        final List<Integer> found = this.drumMachineIndices ();
        return this.additionalDrumDevices.get (Integer.valueOf (pageSize)).get (found.isEmpty () ? 0 : found.get (0).intValue ());
    }


    private void configureTrackBank (final AbstractTrackBankImpl bank)
    {
        bank.configurePendingOperations (this.project::getIdentity, this.modelSetup.hasFlatTrackList () || bank instanceof EffectTrackBankImpl, this.groupEntry (this.bwCursorTrack));
        this.pendingTrackBanks.add (bank);
    }


    private void configureTrack (final TrackImpl track, final CursorTrack cursor)
    {
        track.configurePendingOperations (this.groupEntry (cursor));
    }


    private GroupNavigationHost groupEntry (final CursorTrack cursor)
    {
        return this.pendingGroupEntries.computeIfAbsent (cursor, ignored -> new GroupNavigationHost (this.host, cursor, this.project::getIdentity));
    }


    private TrackBank createTrackBank (final int numTracks, final int numSends, final int numScenes)
    {
        if (!this.modelSetup.hasFlatTrackList ())
            return this.bwCursorTrack.createSiblingsTrackBank (numTracks, numSends, numScenes, false, false);

        final TrackBank bank = this.modelSetup.hasFullFlatTrackList () ? this.controllerHost.createTrackBank (numTracks, numSends, numScenes, true) : this.controllerHost.createMainTrackBank (numTracks, numSends, numScenes);
        bank.followCursorTrack (this.bwCursorTrack);
        return bank;
    }


    /**
     * Workaround for flush only happening if state changes since Bitwig 3.1 (which is intended and
     * not a bug).
     */
    private void flushWorkaround ()
    {
        // There are enough flushes happening if play-back is active
        if (!this.getTransport ().isPlaying ())
            this.controllerHost.requestFlush ();
        this.controllerHost.scheduleTask (this::flushWorkaround, 100);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isCursorDeviceOnMasterTrack ()
    {
        return this.masterTrackEqualsValue.get ();
    }


    /** {@inheritDoc} */
    @Override
    public ISceneBank getSceneBank (final int numScenes)
    {
        return this.sceneBanks.computeIfAbsent (Integer.valueOf (numScenes), key -> {
            final TrackBank tb = this.controllerHost.createMainTrackBank (1, this.modelSetup.getNumSends (), numScenes);
            tb.followCursorTrack (this.bwCursorTrack);
            final TrackBankImpl sceneTracks = new TrackBankImpl (this.host, (ApplicationImpl) this.application, this.valueChanger, tb, (CursorTrackImpl) this.cursorTrack, this.rootTrackGroup, 1, numScenes, 0);
            sceneTracks.configurePendingOperations (this.project::getIdentity, true, this.groupEntry (this.bwCursorTrack));
            this.pendingTrackBanks.add (sceneTracks);
            return sceneTracks.getSceneBank ();
        });
    }


    /** {@inheritDoc} */
    @Override
    public ISlotBank getSlotBank (final int numSlots)
    {
        return this.slotBanks.computeIfAbsent (Integer.valueOf (numSlots), key -> {

            final CursorTrack ct = this.controllerHost.createCursorTrack ("CursorTrackID" + numSlots, "Cursor Track for " + numSlots + "Slots", 0, numSlots, true);
            final ICursorTrack cursorTrack = new CursorTrackImpl (this, this.host, this.valueChanger, ct, this.rootTrackGroup, this.sceneBank, (ApplicationImpl) this.application, 0, numSlots, 0, 0);
            this.configureTrack ((TrackImpl) cursorTrack, ct);
            return new SlotBankImpl (this.host, this.valueChanger, cursorTrack, this.sceneBank, ct.clipLauncherSlotBank (), numSlots);

        });
    }


    /** Native editor windows already created during extension initialization. */
    public java.util.List<CursorClipImpl> getNoteClips ()
    {
        return this.cursorClips.values ().stream ().map (clip -> (CursorClipImpl) clip).toList ();
    }


    /** {@inheritDoc} */
    @Override
    public INoteClip getNoteClip (final int cols, final int rows)
    {
        return this.cursorClips.computeIfAbsent (cols + "-" + rows, k -> new CursorClipImpl (this.host, this.controllerHost, this.bwCursorTrack, this.valueChanger, cols, rows, this.project::getIdentity));
    }


    /** {@inheritDoc} */
    @Override
    public void createNoteClip (final ITrack track, final ISlot slot, final int lengthInBeats, final boolean overdub)
    {
        track.createClip (slot.getIndex (), lengthInBeats);
        slot.select ();
        slot.launch (true, false);
        if (overdub)
            this.transport.setLauncherOverdub (true);
    }


    /** {@inheritDoc} */
    @Override
    public void recordNoteClip (final ITrack track, final ISlot slot)
    {
        if (!slot.isRecording ())
            slot.startRecording ();
        slot.launch (true, false);
    }


    /** {@inheritDoc} */
    @Override
    public INoteClip getCursorClip ()
    {
        if (this.cursorClips.isEmpty ())
            throw new FrameworkException ("No cursor clip created!");
        return this.cursorClips.values ().iterator ().next ();
    }


    /** {@inheritDoc} */
    @Override
    public void ensureClip ()
    {
        if (this.cursorClips.isEmpty ())
            this.getNoteClip (0, 0);
    }


    /** {@inheritDoc} */
    @Override
    public void cleanup ()
    {
        this.pendingTrackBanks.forEach (AbstractTrackBankImpl::closePendingOperations);
        this.pendingGroupEntries.values ().forEach (GroupNavigationHost::close);
        ((TransportImpl) this.transport).close ();
        this.cursorClips.values ().forEach (clip -> ((CursorClipImpl) clip).close ());
    }


    /** {@inheritDoc} */
    @Override
    public Optional<IFocusedParameter> getFocusedParameter ()
    {
        if (this.focusedParameter == null)
            throw new FrameworkException ("No focused parameter created!");
        return Optional.of (this.focusedParameter);
    }
}
