// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.controller.ableton.push.mode.track;

import de.mossgrabers.controller.ableton.push.PushConfiguration;
import de.mossgrabers.controller.ableton.push.controller.PushColorManager;
import de.mossgrabers.controller.ableton.push.controller.PushControlSurface;
import de.mossgrabers.controller.ableton.push.mode.BaseMode;
import de.mossgrabers.framework.controller.ButtonID;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.utils.ButtonEvent;



/**
 * Frozen MIDI edit channel and cursor-pin controls on Track Details.
 *
 * @author Jürgen Moßgraber
 */
public class TrackDetailsMode extends BaseMode<ITrack>
{
    /**
     * Constructor.
     *
     * @param surface The control surface
     * @param model The model
     */
    public TrackDetailsMode (final PushControlSurface surface, final IModel model)
    {
        super ("Track details", surface, model, model.getCurrentTrackBank ());

        model.addTrackBankObserver (this::switchBanks);
    }


    /** {@inheritDoc} */
    @Override
    public void onKnobValue (final int index, final int value)
    {
        if (index < 6)
            return;

        final PushConfiguration configuration = this.surface.getConfiguration ();
        final int speed = this.model.getValueChanger ().isIncrease (value) ? 1 : -1;
        configuration.setMidiEditChannel (configuration.getMidiEditChannel () + speed);
    }


    /** {@inheritDoc} */
    @Override
    public void onFirstRow (final int index, final ButtonEvent event)
    {
        if (event == ButtonEvent.UP && index == 6 && !this.model.getMasterTrack ().isSelected ()
            && this.model.getCurrentTrackBank ().getSelectedItem ().isPresent ())
            this.model.getCursorTrack ().togglePinned ();
    }


    /** {@inheritDoc} */
    @Override
    public int getButtonColor (final ButtonID buttonID)
    {
        if (buttonID == ButtonID.ROW1_7 && this.model.getCursorTrack ().doesExist ())
            return this.colorManager.getColorIndex (this.model.getCursorTrack ().isPinned () ? PushColorManager.PUSH_GREEN_HI : PushColorManager.PUSH_GREEN_LO);
        return buttonID == ButtonID.ROW2_7 || buttonID == ButtonID.ROW2_8
            ? this.colorManager.getColorIndex (BUTTON_COLOR_ON) : this.colorManager.getColorIndex (BUTTON_COLOR_OFF);
    }


    /** {@inheritDoc} */
    @Override
    public void onSecondRow (final int index, final ButtonEvent event)
    {
        if (event != ButtonEvent.DOWN)
            return;

        final PushConfiguration configuration = this.surface.getConfiguration ();
        switch (index)
        {
            case 6:
                configuration.setMidiEditChannel (configuration.getMidiEditChannel () - 1);
                break;

            case 7:
                configuration.setMidiEditChannel (configuration.getMidiEditChannel () + 1);
                break;

            default:
                // Not used
                break;
        }
    }


}
