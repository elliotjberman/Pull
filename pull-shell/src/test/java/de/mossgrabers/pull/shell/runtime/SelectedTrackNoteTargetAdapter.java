// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.daw.midi.ISelectedTrackNoteTarget;
import de.mossgrabers.pull.core.api.TrackMonitorMode;


/** Test adapter with inert selected-track mutations. */
abstract class SelectedTrackNoteTargetAdapter implements ISelectedTrackNoteTarget
{
    protected long   generation = 1;
    protected String channelID  = "track-a";


    final void switchTo (final long newGeneration, final String newChannelID)
    {
        this.generation = newGeneration;
        this.channelID = newChannelID;
    }


    @Override
    public long getGeneration ()
    {
        return this.generation;
    }


    @Override
    public String getChannelID ()
    {
        return this.channelID;
    }


    @Override
    public boolean doesExist ()
    {
        return true;
    }


    @Override
    public boolean canHoldNotes ()
    {
        return true;
    }


    @Override
    public int getPlayingVelocity (final int note)
    {
        return 0;
    }


    // Changes are inert by default.
    @Override public void setIsActivated (final boolean value) { }
    @Override public void setGroupExpanded (final boolean isExpanded) { }
    @Override public void setRecArm (final boolean value) { }
    @Override public void setMonitorMode (final TrackMonitorMode mode) { }
    @Override public void setMute (final boolean value) { }
    @Override public void setSolo (final boolean value) { }
    @Override public void setColor (final ColorEx color) { }
    @Override public void select () { }
    @Override public void duplicate () { }
    @Override public void remove () { }
    @Override public void enter () { }
    @Override public void stop (final boolean isAlternative) { }
    @Override public void returnToArrangement () { }
}
