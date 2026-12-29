// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.data;

/**
 * Interface to a browser column.
 *
 * @author Jürgen Moßgraber
 */
public interface IBrowserColumn extends IItem
{
    /**
     * Get the name of the wildcard.
     *
     * @return The wildcard
     */
    String getWildcard ();


    /**
     * Does the cursor exist?
     *
     * @return True if it cursor exists
     */
    boolean doesCursorExist ();


    /**
     * Get the cursor name of the column.
     *
     * @return The cursor name of the column
     */
    String getCursorName ();


    /**
     * Get the item data.
     *
     * @return The item data
     */
    IBrowserColumnItem [] getItems ();


    /**
     * Reset the column filter.
     */
    void resetFilter ();


    /**
     * Select the previous item.
     */
    void selectPreviousItem ();


    /**
     * Select the next item.
     */
    void selectNextItem ();
}