// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.project;

import de.mossgrabers.pull.core.api.output.RgbColor;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Finds the track behind each project macro in a saved Bitwig project.
 *
 * <p>Bitwig does not document this format. The type and field numbers below come from comparing saved
 * projects, and any Bitwig update may change them. Whatever does not fit throws a runtime exception.</p>
 */
final class BitwigProjectFile
{
    private static final int GROUP = 477;

    private static final int GROUP_TRACKS = 1246;
    private static final int GROUP_EFFECT_TRACKS = 1247;
    private static final int GROUP_MASTER = 1248;
    private static final int TRACK_COLOR = 1356;
    /** From a track to the list of its remote control pages, one field per nested object. */
    private static final List<Integer> TRACK_REMOTE_PAGES = List.of (13771, 407, 6789, 6782);
    private static final int PAGE_REMOTES = 6778;
    private static final int REMOTE_NAME = 6779;
    private static final int REMOTE_TARGET = 6780;
    private static final int REMOTE_SLOT = 6792;

    private static final Set<Integer> USED_FIELDS = usedFields ();
    private static final int HEADER_LENGTH = 24;
    private static final int MAXIMUM_DEPTH = 200;

    private final ByteBuffer data;
    private final List<Node> nodes = new ArrayList<> ();
    private int depth;

    /** Where a macro sits among the project's remote controls. */
    record Position (int page, int slot) { }

    /** @param name Empty when the macro shows the name of its parameter */
    record Macro (String name, RgbColor color) { }

    private record Reference (int number) { }

    private record Node (int type, Map<Integer, Object> fields) { }


    private BitwigProjectFile (final byte [] file)
    {
        this.data = ByteBuffer.wrap (file);
    }


    /** The macros which control something on a track that has a color. */
    static Map<Position, Macro> macros (final byte [] file)
    {
        final BitwigProjectFile project = new BitwigProjectFile (file);
        if (file.length < HEADER_LENGTH || !"BtWg".equals (new String (file, 0, 4, StandardCharsets.US_ASCII)))
            throw new IllegalArgumentException ("Not a Bitwig project");
        project.data.position (Integer.parseInt (new String (file, 16, 8, StandardCharsets.US_ASCII), 16));
        project.object (project.data.getInt ());

        // Project macros are the remote controls of the project's own master track.
        final Node root = project.rootGroup ();
        Object pages = root.fields ().get (GROUP_MASTER);
        for (final Integer field: TRACK_REMOTE_PAGES)
            pages = project.node (pages).fields ().get (field);
        final Map<Position, Macro> macros = new HashMap<> ();
        int page = 0;
        for (final Object item: (List<?>) pages)
        {
            for (final Object remote: list (project.node (item), PAGE_REMOTES))
            {
                final Map<Integer, Object> fields = project.node (remote).fields ();
                final RgbColor color = project.targetColor (root, (String) fields.get (REMOTE_TARGET));
                if (color != null)
                    macros.put (new Position (page, ((Integer) fields.get (REMOTE_SLOT)).intValue ()), new Macro ((String) fields.get (REMOTE_NAME), color));
            }
            page++;
        }
        return Map.copyOf (macros);
    }


    /** Text as Bitwig writes it here and in its other files: the length, then UTF-8, or UTF-16 if the top bit is set. */
    static String text (final ByteBuffer data)
    {
        final int length = data.getInt ();
        final boolean wide = length < 0;
        final byte [] bytes = new byte [available (data, wide ? 2L * (length & 0x7FFFFFFF) : length)];
        data.get (bytes);
        return new String (bytes, wide ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_8);
    }


    private Node rootGroup ()
    {
        final Set<Node> nested = Collections.newSetFromMap (new IdentityHashMap<> ());
        final List<Node> groups = this.nodes.stream ().filter (node -> node.type () == GROUP).toList ();
        groups.forEach (group -> this.tracks (group).forEach (track -> nested.add (this.node (track))));
        final List<Node> roots = groups.stream ().filter (group -> !nested.contains (group)).toList ();
        if (roots.size () != 1)
            throw new IllegalArgumentException ("Expected one root group, found " + roots.size ());
        return roots.get (0);
    }


    /** The numbers in a target such as PARENT_TRACK/3/1/DEVICE_CHAIN/... lead down through the groups. */
    private RgbColor targetColor (final Node root, final String target)
    {
        final String [] steps = target == null ? new String [] { "" } : target.split ("/");
        if (!"PARENT_TRACK".equals (steps[0]))
            return null;
        Node track = root;
        for (int index = 1; index < steps.length && steps[index].matches ("\\d{1,6}"); index++)
        {
            final List<Object> tracks = this.tracks (track);
            final int position = Integer.parseInt (steps[index]);
            if (position >= tracks.size ())
                return null;
            track = this.node (tracks.get (position));
        }
        return (RgbColor) track.fields ().get (TRACK_COLOR);
    }


    private List<Object> tracks (final Node group)
    {
        final List<Object> tracks = new ArrayList<> (list (group, GROUP_TRACKS));
        tracks.addAll (list (group, GROUP_EFFECT_TRACKS));
        if (group.fields ().get (GROUP_MASTER) != null)
            tracks.add (group.fields ().get (GROUP_MASTER));
        return tracks;
    }


    private static List<?> list (final Node node, final int field)
    {
        return node.fields ().get (field) instanceof final List<?> list ? list : List.of ();
    }


    /** An object is written out where it first appears, and by its number from then on. */
    private Node node (final Object value)
    {
        return value instanceof final Reference reference ? this.nodes.get (reference.number () - 1) : (Node) Objects.requireNonNull (value, "missing object");
    }


    private Node object (final int type)
    {
        if (++this.depth > MAXIMUM_DEPTH)
            throw new IllegalArgumentException ("Objects nested too deeply");
        final Node node = new Node (type, new HashMap<> (0));
        this.nodes.add (node);
        for (int field = this.data.getInt (); field != 0; field = this.data.getInt ())
        {
            final Object value = this.value ();
            if (value != null && USED_FIELDS.contains (field))
                node.fields ().put (field, value);
        }
        this.depth--;
        return node;
    }


    /** Read past one value. Kinds that no macro needs come back as null. */
    private Object value ()
    {
        final int kind = this.data.get ();
        return switch (kind)
        {
            case 1 -> Integer.valueOf (this.data.get ());
            case 2 -> Integer.valueOf (this.data.getShort ());
            case 3 -> Integer.valueOf (this.data.getInt ());
            case 4, 7 -> this.skip (8);
            case 5 -> this.skip (1);
            case 6 -> this.skip (4);
            case 8 -> text (this.data);
            case 9 -> this.object (this.data.getInt ());
            case 10 -> null;
            case 11 -> new Reference (this.data.getInt ());
            case 13 -> this.skip (this.data.getInt ());
            case 15, 23 -> this.skip (4L * this.data.getInt ());
            case 18 -> this.objects ();
            case 20 -> this.namedObjects ();
            case 21 -> this.skip (16);
            case 22 -> this.color ();
            case 24 -> this.skip (8L * this.data.getInt ());
            case 25 -> this.texts ();
            case 26 -> this.link ();
            default -> throw new IllegalArgumentException ("Unknown value kind " + kind);
        };
    }


    private List<Object> objects ()
    {
        final List<Object> objects = new ArrayList<> ();
        for (int type = this.data.getInt (); type != 3; type = this.data.getInt ())
            objects.add (this.objectOrReference (type));
        return objects;
    }


    private Object objectOrReference (final int type)
    {
        return type == 1 ? new Reference (this.data.getInt ()) : this.object (type);
    }


    private Object namedObjects ()
    {
        while (this.data.get () != 0)
        {
            text (this.data);
            this.object (this.data.getInt ());
        }
        return null;
    }


    private Object texts ()
    {
        for (int remaining = this.data.getInt (); remaining > 0; remaining--)
            text (this.data);
        return null;
    }


    private Object link ()
    {
        this.objectOrReference (this.data.getInt ());
        text (this.data);
        return null;
    }


    /** A track without a color of its own is saved with a fully transparent one. */
    private RgbColor color ()
    {
        final RgbColor color = RgbColor.ofNormalized (this.data.getFloat (), this.data.getFloat (), this.data.getFloat ());
        return this.data.getFloat () == 0 ? null : color;
    }


    private Object skip (final long length)
    {
        this.data.position (this.data.position () + available (this.data, length));
        return null;
    }


    private static int available (final ByteBuffer data, final long length)
    {
        if (length < 0 || length > data.remaining ())
            throw new IllegalArgumentException ("Value runs past the end of the file");
        return (int) length;
    }


    private static Set<Integer> usedFields ()
    {
        final Set<Integer> fields = new HashSet<> (TRACK_REMOTE_PAGES);
        fields.addAll (List.of (GROUP_TRACKS, GROUP_EFFECT_TRACKS, GROUP_MASTER, TRACK_COLOR, PAGE_REMOTES, REMOTE_NAME, REMOTE_TARGET, REMOTE_SLOT));
        return Set.copyOf (fields);
    }
}
