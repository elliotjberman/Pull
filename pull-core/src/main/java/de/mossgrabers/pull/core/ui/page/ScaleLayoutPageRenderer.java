// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.output.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static de.mossgrabers.pull.core.ui.PageStyle.COLUMNS;
import static de.mossgrabers.pull.core.ui.page.OptionPageLayout.*;


/** Pad layout families on the lower row, with their shared orientation in the last column. */
public final class ScaleLayoutPageRenderer
{
    private ScaleLayoutPageRenderer () { }

    public static PageVisuals render (final ScaleLayoutPagePresentation state)
    {
        final List<DisplayCommand> commands = background ();
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        for (int index = 0; index < COLUMNS; index++) column (commands, lights, index, blank (), blank ());
        if (!state.layouts ().isEmpty ())
        {
            for (int index = 0; index < state.layouts ().size (); index++) column (commands, lights, index, blank (), choice (state.layouts ().get (index), index == state.selected ()));
            column (commands, lights, 7, blank (), choice (state.vertical () ? "Vertical" : "Horizontal", false));
            heading (commands, "Scale layout", 0, 6, true);
        }
        return new PageVisuals (lights, scene (commands));
    }
}
