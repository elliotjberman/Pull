// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.view.sequencer;

import de.mossgrabers.framework.configuration.Configuration;
import de.mossgrabers.framework.controller.ButtonID;
import de.mossgrabers.framework.controller.IControlSurface;
import de.mossgrabers.framework.controller.grid.IPadGrid;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.featuregroup.AbstractFeatureGroup;
import de.mossgrabers.framework.utils.ButtonEvent;
import de.mossgrabers.framework.view.Views;


/**
 * Inert Clip Length binding. Core owns grid and scene actions and feedback.
 *
 * @param <S> The type of the control surface
 * @param <C> The type of the configuration
 *
 * @author Jürgen Moßgraber
 */
public class ClipLengthView<S extends IControlSurface<C>, C extends Configuration> extends AbstractSequencerView<S, C>
{
    /**
     * Constructor.
     *
     * @param surface The surface
     * @param model The model
     * @param useDawColors True to use the DAW color of the clip to color it (for full RGB devices)
     */
    public ClipLengthView (final S surface, final IModel model, final boolean useDawColors)
    {
        super (Views.NAME_CLIP_LENGTH, surface, model, 0, 0, useDawColors);
    }


    @Override
    public void updateNoteMapping ()
    {
        // The committed Note layout owns the silent translation.
    }


    @Override
    public void onGridNote (final int note, final int velocity) { }


    @Override
    public void onGridPressure (final int note, final int value) { }


    @Override
    public void onButton (final ButtonID buttonID, final ButtonEvent event, final int velocity) { }


    @Override
    public void drawGrid ()
    {
        final IPadGrid grid = this.surface.getPadGrid ();
        for (int row = 0; row < grid.getRows (); row++)
            for (int column = 0; column < grid.getCols (); column++)
                grid.lightEx (column, row, IPadGrid.GRID_OFF);
    }


    @Override
    public String getButtonColorID (final ButtonID buttonID)
    {
        return AbstractFeatureGroup.BUTTON_COLOR_OFF;
    }
}
