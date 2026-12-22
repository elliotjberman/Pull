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
 * <p>It only reads which of the two the host shows now; it decides nothing. On the selected track
 * its generation is the selection's own, so an ordinary track has one identity everywhere. Every
 * engagement of a child, and every change of the track under the child proxy, takes a new
 * generation from a range no selection generation reaches, so an identity captured during one
 * engagement matches neither a later engagement nor the selected track.</p>
 */
final class PadsTarget implements IPadsNoteTarget
{
    private final SelectedTrackTargetState selection;
    private final SelectedTrackTargetState child;
    private final BooleanSupplier childEngaged;

    /** Child generations start here, far beyond any count of selection changes. */
    static final long CHILD_GENERATIONS = 1L << 40;

    private long engagements;
    private boolean observedChild;
    private long observedChildGeneration = -1;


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
    public long getGeneration ()
    {
        if (!this.childEngaged.getAsBoolean ())
        {
            this.observedChild = false;
            return this.selection.getGeneration ();
        }
        final long current = this.child.getGeneration ();
        if (!this.observedChild || current != this.observedChildGeneration)
        {
            this.engagements = Math.incrementExact (this.engagements);
            this.observedChild = true;
            this.observedChildGeneration = current;
        }
        return CHILD_GENERATIONS + this.engagements;
    }


    /** {@inheritDoc} */
    @Override
    public void submitNoteInputRoute (final boolean active)
    {
        // Each side suppresses its own repeats, so releasing a side that was never attached is
        // free. The input is never left attached to the side that is not the target.
        final SelectedTrackTargetState target = this.resolved ();
        (target == this.child ? this.selection : this.child).submitNoteInputRoute (false);
        target.submitNoteInputRoute (active);
    }


    /** {@inheritDoc} */
    @Override
    public TrackSnapshot snapshot ()
    {
        final SelectedTrackTargetState target = this.resolved ();
        return target.snapshot (this.getGeneration (), target == this.selection);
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
