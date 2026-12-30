// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.DevicePageState;
import de.mossgrabers.pull.core.api.MixerControlSnapshot;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.TrackMonitorMode;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.output.*;
import de.mossgrabers.pull.core.ui.component.ChoiceCell;
import de.mossgrabers.pull.core.ui.component.TextContent;
import de.mossgrabers.pull.core.ui.component.Toggle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import static de.mossgrabers.pull.core.ui.PageStyle.*;

/** Complete core-owned image for frozen Device/channel pages, shared with the offline catalog. */
public final class DevicePageRenderer
{
    private static final ChoiceCell.Style MENU = new ChoiceCell.Style (COLUMN_WIDTH - 2, 17, 5, 0, 13, 9, DisplayTextFit.SHRINK);
    private DevicePageRenderer () { }

    public static ControllerDisplayScene renderTrackDetails (final TrackSnapshot track, final Optional<DevicePageState.Selection> settings)
    {
        final var channel = new DevicePageState.Channel (track.exists (), track.channelId (), track.name (), track.type ().name (), track.color (),
            true, track.activated (), track.muted (), track.soloed (), track.recordArmed (), track.monitoring (),
            track.monitorMode () == TrackMonitorMode.AUTO, track.groupExpanded (), 0, 0);
        final var state = new DevicePageState (DevicePageState.Kind.TRACK_DETAILS, List.of (), channel, List.of (), settings.orElseGet (DevicePageState.Selection::empty));
        return render (DevicePageProjector.project (state, List.of (), settings.isPresent ()));
    }

    public static ControllerDisplayScene render (final DevicePageState state, final List<MixerControlSnapshot> controls) { return render (DevicePageProjector.project (state, controls, true)); }

    /**
     * The knobs of the selected device between two rows of choices, with the lights of those rows. Without
     * a lower row the page ends above the track footer.
     */
    public static PageVisuals selectedDevice (final List<ChoiceCell> upper, final List<ChoiceCell> lower, final List<MixerControlSnapshot> controls, final String message)
    {
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        for (int index = 0; index < upper.size (); index++) lights.put (PushControlIds.button ("ROW2_" + (index + 1)), upper.get (index).lightColor ());
        for (int index = 0; index < lower.size (); index++) lights.put (PushControlIds.button ("ROW1_" + (index + 1)), lower.get (index).lightColor ());
        return new PageVisuals (lights, render (new DevicePagePresentation (upper, lower, new TrackFooterPresentation (List.of ()), controls, "", message, List.of ()),
            lower.isEmpty () ? MixerPageStyle.PARAMETER_HEIGHT : HEIGHT));
    }

    /** Eight choices; one with an empty label stays blank. */
    public static List<ChoiceCell> row (final IntFunction<ChoiceCell> choice)
    {
        return IntStream.range (0, 8).mapToObj (choice).map (cell -> new ChoiceCell (TextContent.candidate (cell.label (), 24), cell.available (), cell.selected ())).toList ();
    }

    public static ControllerDisplayScene render (final DevicePagePresentation page) { return render (page, HEIGHT); }

    private static ControllerDisplayScene render (final DevicePagePresentation page, final int height)
    {
        final List<DisplayCommand> commands = new ArrayList<> (List.of (new DisplayCommand.Rectangle (0, 0, WIDTH, height, BLACK)));
        for (int index = 0; index < page.upper ().size (); index++) page.upper ().get (index).append (commands, index * COLUMN_WIDTH, 0, MENU);
        for (final var control: page.controls ()) MixerDisplayScene.append (commands, control);
        for (int index = 0; index < page.lower ().size (); index++) page.lower ().get (index).append (commands, index * COLUMN_WIDTH, HEIGHT - 17, MENU);
        for (final var cell: page.footer ().cells ()) TrackFooterRenderer.append (commands, cell.column (), HEIGHT - TrackFooterStyle.HEIGHT,
            cell.name (), cell.icon (), cell.color (), cell.selected (), cell.active ());
        for (final var toggle: page.toggles ()) Toggle.append (commands, toggle.column () * COLUMN_WIDTH + 12, 90, toggle.on (), WHITE);
        if (!page.heading ().isEmpty ()) text (commands, page.heading (), 12, 30, WIDTH - 24, 29, 22);
        if (!page.message ().isEmpty ()) text (commands, page.message (), 24, 58, WIDTH - 48, 45, 25);
        return new ControllerDisplayScene (WIDTH, height, commands);
    }

    private static void text (final List<DisplayCommand> commands, final String text, final double left, final double top, final double width, final double height, final double size)
    {
        commands.add (new DisplayCommand.TextBox (TextContent.candidate (text, 96), left, top, width, height, DisplayTextAlignment.LEFT, WHITE, size, 12, DisplayTextFit.SHRINK_ELLIPSIS));
    }
}
