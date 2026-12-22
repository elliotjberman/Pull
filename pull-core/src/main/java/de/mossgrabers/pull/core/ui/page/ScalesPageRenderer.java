// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.output.*;
import de.mossgrabers.pull.core.ui.component.TextList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static de.mossgrabers.pull.core.ui.PageStyle.*;
import static de.mossgrabers.pull.core.ui.page.OptionPageLayout.*;


/** The scale list with its two step buttons, twelve roots and the chromatic switch. */
public final class ScalesPageRenderer
{
    private ScalesPageRenderer () { }

    public static PageVisuals render (final ScalesPagePresentation state)
    {
        final List<DisplayCommand> commands = background ();
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        for (int index = 0; index < COLUMNS; index++) column (commands, lights, index, blank (), blank ());
        if (state.available ())
        {
            TextList.append (commands, TextList.window (state.scales (), state.selectedScale (), 6, WHITE), 0, 0, COLUMN_WIDTH, HEIGHT, 6);
            lights.put (PushControlIds.button ("ROW2_1"), state.selectedScale () > 0 ? GREY : BLACK);
            lights.put (PushControlIds.button ("ROW1_1"), state.selectedScale () < state.scales ().size () - 1 ? GREY : BLACK);
            for (int index = 0; index < 6; index++) column (commands, lights, index + 1, choice (state.roots ().get (index + 6), state.selectedRoot () == index + 6), choice (state.roots ().get (index), state.selectedRoot () == index));
            column (commands, lights, 7, choice (state.chromatic () ? "Chromatic" : "In Key", state.chromatic ()), blank ());
            heading (commands, "Note range: " + state.range (), 4, 4, false);
        }
        return new PageVisuals (lights, scene (commands));
    }
}
