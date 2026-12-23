// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.midi;

import java.util.Objects;
import java.util.function.BooleanSupplier;

import de.mossgrabers.framework.daw.midi.IPadsNoteTarget;
import de.mossgrabers.pull.core.api.TrackSnapshot;


/**
 * The track the pads address: the selected track, or the engaged child of the selected group.
 *
 * <p>It only reads which of the two the host shows now; it decides nothing. Its identity is the
 * channel UUID of that track, whichever of the two proxies shows it.</p>
 */
final class PadsTarget implements IPadsNoteTarget
{
    private final SelectedTrackTargetState selection;
    private final SelectedTrackTargetState child;
    private final BooleanSupplier childEngaged;


    /**
     * Constructor.
     *
     * @param selection The selected track
     * @param child The private group-child proxy
     * @param childEngaged True while that proxy is observed on the requested child
     */
    PadsTarget (final SelectedTrackTargetState selection, final SelectedTrackTargetState child, final BooleanSupplier childEngaged)
    {
        this.selection = Objects.requireNonNull (selection, "selection");
        this.child = Objects.requireNonNull (child, "child");
        this.childEngaged = Objects.requireNonNull (childEngaged, "childEngaged");
    }


    private SelectedTrackTargetState resolved ()
    {
        return this.childEngaged.getAsBoolean () ? this.child : this.selection;
    }


    /** {@inheritDoc} */
    @Override
    public void submitNoteInputRoute (final boolean active)
    {
        // Each side suppresses its own repeats, so releasing a side that was never attached is
        // free. The input is never attached to both sides.
        final SelectedTrackTargetState target = this.resolved ();
        (target == this.child ? this.selection : this.child).submitNoteInputRoute (false);
        target.submitNoteInputRoute (active);
    }


    /** {@inheritDoc} */
    @Override
    public TrackSnapshot snapshot ()
    {
        final SelectedTrackTargetState target = this.resolved ();
        return target.snapshot (target == this.selection);
    }


    /** {@inheritDoc} */
    @Override
    public String getChannelID ()
    {
        return this.resolved ().getChannelID ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean doesExist ()
    {
        return this.resolved ().doesExist ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean canHoldNotes ()
    {
        return this.resolved ().canHoldNotes ();
    }


    /** {@inheritDoc} */
    @Override
    public int getPlayingVelocity (final int note)
    {
        return this.resolved ().getPlayingVelocity (note);
    }
}
