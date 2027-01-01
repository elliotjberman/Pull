// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.controller.ableton.push.view;

import de.mossgrabers.controller.ableton.push.PushConfiguration;
import de.mossgrabers.controller.ableton.push.controller.PushControlSurface;
import de.mossgrabers.framework.controller.grid.IPadGrid;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.featuregroup.AbstractView;


/** Permanent neutral adapter for a surface whose whole pad grid belongs to the core. */
public class CoreGridView extends AbstractView<PushControlSurface, PushConfiguration>
{
    /**
     * Constructor.
     *
     * @param name The name of the view
     * @param surface The surface
     * @param model The model
     */
    public CoreGridView (final String name, final PushControlSurface surface, final IModel model)
    {
        super (name, surface, model);
    }

    @Override
    public void onGridNote (final int note, final int velocity) { }

    @Override
    public void onGridPressure (final int note, final int value) { }

    @Override
    public void drawGrid ()
    {
        final IPadGrid padGrid = this.surface.getPadGrid ();
        for (int y = 0; y < padGrid.getRows (); y++)
            for (int x = 0; x < padGrid.getCols (); x++)
                padGrid.lightEx (x, y, IPadGrid.GRID_OFF);
    }
}
