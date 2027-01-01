// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.controller.ableton.push.controller;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;


/**
 * Immutable pre-calibration pixels with a PNG cache owned by the capture worker. Changed input
 * must be copied because Bitwig can reuse the source bitmap before the worker reads it.
 * Independent of hardware calibration and display layout. Returned PNG bytes must not be mutated.
 */
final class PushDebugFrame
{
    private final byte [] pixels;
    private final ByteBuffer comparison;
    private final int width;
    private final int height;
    private byte [] png;

    private PushDebugFrame (final byte [] pixels, final int width, final int height)
    {
        this.pixels = pixels;
        this.comparison = ByteBuffer.wrap (pixels).asReadOnlyBuffer ();
        this.width = width;
        this.height = height;
    }


    static PushDebugFrame capture (final ByteBuffer source, final int width, final int height, final PushDebugFrame previous)
    {
        if (width <= 0 || height <= 0)
            throw new IllegalArgumentException ("Invalid framebuffer dimensions");
        final int length = Math.multiplyExact (Math.multiplyExact (width, height), Integer.BYTES);
        final ByteBuffer input = source.duplicate ();
        input.rewind ();
        if (input.remaining () < length)
            throw new IllegalArgumentException ("framebuffer is smaller than its dimensions");
        input.limit (length);
        if (previous != null && previous.width == width && previous.height == height && input.mismatch (previous.comparison) < 0)
            return previous;
        final byte [] pixels = new byte [length];
        input.get (pixels);
        return new PushDebugFrame (pixels, width, height);
    }


    int width ()
    {
        return this.width;
    }


    int height ()
    {
        return this.height;
    }


    byte [] png () throws IOException
    {
        if (this.png != null)
            return this.png;

        // Bitwig's Java has no java.desktop module, and so no ImageIO.
        final ByteArrayOutputStream output = new ByteArrayOutputStream ();
        final DataOutputStream data = new DataOutputStream (output);
        data.writeLong (0x89504E470D0A1A0AL);
        // 8 bits per channel, RGBA, not interlaced
        writeChunk (data, "IHDR", ByteBuffer.allocate (13).putInt (this.width).putInt (this.height).put (new byte [] {8, 6, 0, 0, 0}).array ());
        writeChunk (data, "IDAT", this.compressedRows ());
        writeChunk (data, "IEND", new byte [0]);
        this.png = output.toByteArray ();
        return this.png;
    }


    /** Each row is a zero filter byte and its pixels, reordered from BGRA to RGBA. */
    private byte [] compressedRows () throws IOException
    {
        final byte [] row = new byte [1 + this.width * Integer.BYTES];
        final ByteArrayOutputStream output = new ByteArrayOutputStream ();
        try (final DeflaterOutputStream deflater = new DeflaterOutputStream (output))
        {
            for (int source = 0; source < this.pixels.length;)
            {
                for (int target = 1; target < row.length; target += Integer.BYTES, source += Integer.BYTES)
                {
                    row[target] = this.pixels[source + 2];
                    row[target + 1] = this.pixels[source + 1];
                    row[target + 2] = this.pixels[source];
                    row[target + 3] = this.pixels[source + 3];
                }
                deflater.write (row);
            }
        }
        return output.toByteArray ();
    }


    private static void writeChunk (final DataOutputStream output, final String type, final byte [] content) throws IOException
    {
        final byte [] typeBytes = type.getBytes (StandardCharsets.US_ASCII);
        final CRC32 checksum = new CRC32 ();
        checksum.update (typeBytes);
        checksum.update (content);
        output.writeInt (content.length);
        output.write (typeBytes);
        output.write (content);
        output.writeInt ((int) checksum.getValue ());
    }
}
