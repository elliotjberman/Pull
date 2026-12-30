// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.component;

import de.mossgrabers.pull.core.api.ParameterAutomation;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import java.util.List;

/** A dot at the top right of a parameter's control. Without automation there is none. */
public final class AutomationDot
{
    private static final double RADIUS = 4;
    private static final double DISTANCE = 2.5 + RADIUS;
    /** Bitwig's own theme colors for automated and overridden parameters. */
    public static final RgbColor ACTIVE = new RgbColor (143, 164, 255);
    public static final RgbColor OVERRIDDEN = new RgbColor (39, 217, 39);
    /** Same as the lit Automation button. */
    public static final RgbColor WRITING = new RgbColor (255, 0, 0);

    private AutomationDot () { }

    /** Tucked against a ring, or against the right end of a toggle. */
    public static void onCurve (final List<DisplayCommand> commands, final double centerX, final double centerY, final double radius, final ParameterAutomation automation)
    {
        final double offset = (radius + DISTANCE) * Math.sqrt (0.5);
        append (commands, centerX + offset, centerY - offset, automation);
    }

    public static void onFader (final List<DisplayCommand> commands, final double railX, final double top, final FaderMarker.Style style, final ParameterAutomation automation)
    {
        append (commands, railX + style.lineWidth () + DISTANCE, top + RADIUS, automation);
    }

    public static void onSlider (final List<DisplayCommand> commands, final double left, final double centerY, final BipolarSlider.Style style, final ParameterAutomation automation)
    {
        append (commands, left + style.width () - RADIUS, centerY - style.markerHeight () / 2 - DISTANCE, automation);
    }

    private static void append (final List<DisplayCommand> commands, final double x, final double y, final ParameterAutomation automation)
    {
        final RgbColor color = switch (automation)
        {
            case NONE -> null;
            case ACTIVE -> ACTIVE;
            case OVERRIDDEN -> OVERRIDDEN;
            case WRITING -> WRITING;
        };
        if (color != null)
            commands.add (new DisplayCommand.Circle (x, y, RADIUS, color));
    }
}
