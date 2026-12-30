// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.controller.ableton.push.controller.PushControlSurface;
import de.mossgrabers.controller.ableton.push.mode.device.DeviceLayerDetailsMode;
import de.mossgrabers.controller.ableton.push.mode.track.CrossfadeMode;
import de.mossgrabers.controller.ableton.push.mode.track.TrackDetailsMode;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.daw.data.IChannel;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.daw.data.bank.IBank;
import de.mossgrabers.framework.daw.data.bank.IDrumPadBank;
import de.mossgrabers.framework.daw.data.bank.ISendBank;
import de.mossgrabers.pull.core.api.DevicePageState;
import de.mossgrabers.pull.core.api.DevicePageState.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import java.util.List;
import java.util.stream.IntStream;

/** Copies existing cached model values on the controller thread. No rendering, setters, or new proxies. */
public final class PushDevicePageObserver
{
    private PushDevicePageObserver () { }

    public static DevicePageState capture (final PushControlSurface surface, final IModel model)
    {
        final Object mode = surface.getModeManager ().getActive ();
        final Selection selection = new Selection (mode instanceof final DeviceLayerDetailsMode layers && layers.getBank () instanceof IDrumPadBank,
            surface.getConfiguration ().getMixSendOffset (), model.getCursorTrack ().isPinned (), surface.getConfiguration ().getMidiEditChannel ());
        if (mode instanceof TrackDetailsMode)
            return new DevicePageState (Kind.TRACK_DETAILS, List.of (), Channel.empty (), List.of (), selection);
        if (mode instanceof final DeviceLayerDetailsMode layers)
            return new DevicePageState (Kind.LAYER_DETAILS, List.of (), channel (layers.getBank ().getSelectedItem ().orElse (null), model, surface), List.of (), selection);
        if (!(mode instanceof CrossfadeMode))
            return DevicePageState.empty ();
        final IBank<ITrack> tracks = model.getCurrentTrackBank ();
        return new DevicePageState (Kind.CROSSFADE, IntStream.range (0, Math.min (8, tracks.getPageSize ())).mapToObj (index -> channel (tracks.getItem (index), model, surface)).toList (),
            channel (model.getCursorTrack (), model, surface), sends (model.getCursorTrack ().getSendBank ()), selection);
    }

    private static Channel channel (final IChannel channel, final IModel model, final PushControlSurface surface)
    {
        if (channel == null || !channel.doesExist ()) return Channel.empty ();
        final ITrack track = channel instanceof ITrack value ? value : null;
        final int[] color = channel.getColor ().toIntRGB255 ();
        final boolean meters = surface.getConfiguration ().isEnableVUMeters ();
        return new Channel (true, text (channel.getChannelID ()), text (channel.getName ()), channel.getType ().name (),
            new RgbColor (color[0], color[1], color[2]), channel.isSelected (), channel.isActivated (),
            channel.isMute (), channel.isSolo (), track != null && track.isRecArm (), track != null && track.isMonitor (),
            track != null && track.isAutoMonitor (), track != null && track.isGroupExpanded (),
            meters ? normalized (channel.getVuLeft (), model) : 0, meters ? normalized (channel.getVuRight (), model) : 0);
    }

    private static List<Send> sends (final ISendBank bank)
    {
        return IntStream.range (0, Math.min (8, bank.getPageSize ())).mapToObj (bank::getItem).map (send -> new Send (send.doesExist (), text (send.getName ()), send.getPosition (), send.isEnabled ())).toList ();
    }

    private static double normalized (final int value, final IModel model) { return Math.max (0, Math.min (1, model.getValueChanger ().toNormalizedValue (value))); }
    private static String text (final String value) { return value == null ? "" : value.substring (0, Math.min (1024, value.length ())); }
}
