// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import java.util.List;
import java.util.Objects;

/** The latest page a button asked for. A newer request from any button replaces it, even before either has run. */
final class ControllerPageTransitions
{
    private final PageNavigation navigation;
    private Request current;

    ControllerPageTransitions (final PageNavigation navigation) { this.navigation = Objects.requireNonNull (navigation, "navigation"); }
    PageNavigation.Origin origin () { return this.navigation.origin (); }
    String visibleAlias () { return this.navigation.legacyAlias (); }
    Request temporary (final PageNavigation.Origin origin, final String page) { return this.replace (new Request (origin, Operation.TEMPORARY, page)); }
    Request select (final PageNavigation.Origin origin, final String page) { return this.replace (new Request (origin, Operation.SELECT, page)); }
    Request restore (final PageNavigation.Origin origin) { return this.replace (new Request (origin, Operation.RESTORE, "")); }

    /** Take over a temporary page an earlier press left open, or null when it is gone. */
    Request adopt (final String page)
    {
        final Request previous = this.current;
        if (previous == null || previous.operation != Operation.TEMPORARY || !previous.page.equals (page)) return null;
        if (previous.token != 0 && previous.token != this.navigation.state ().temporaryToken ()) return null;
        final Request next = new Request (previous.origin, previous.operation, page);
        next.token = previous.token;
        return this.replace (next);
    }

    private Request replace (final Request next)
    {
        this.current = next;
        return next;
    }

    private void submit (final Request request)
    {
        if (this.current != request || request.token != 0) return;
        switch (request.operation)
        {
            case SELECT -> this.navigation.select (request.origin, this.navigation.resolve (request.page));
            case RESTORE -> this.navigation.restore (request.origin);
            case TEMPORARY -> request.token = this.navigation.temporary (request.origin, this.navigation.resolve (request.page));
        }
        if (request.token == 0) this.current = null;
    }

    /** Drop a request, closing only the exact temporary page it opened. */
    private void relinquish (final Request request)
    {
        if (request == null || this.current != request) return;
        this.navigation.releaseTemporary (request.token);
        this.current = null;
    }

    private enum Operation { SELECT, TEMPORARY, RESTORE }

    static final class Request
    {
        private final PageNavigation.Origin origin;
        private final Operation operation;
        private final String page;
        private long token;
        private Request (final PageNavigation.Origin origin, final Operation operation, final String page) { this.origin = origin; this.operation = operation; this.page = page; }
    }

    /** A press that can open a page. Losing the button closes the page again. */
    static class PagePress extends ButtonPresses.Press
    {
        private final ControllerPageTransitions pages;
        private Request request;

        /** @param adopted A page this press already owns, or null */
        PagePress (final ControllerPageTransitions pages, final Request adopted)
        {
            this.pages = pages;
            if (adopted != null) this.open (adopted);
        }

        final void open (final Request page)
        {
            this.request = page;
            this.then (latest -> { this.pages.submit (page); return List.of (); });
        }

        final void close ()
        {
            this.then (latest -> { this.pages.relinquish (this.request); return List.of (); });
        }

        @Override
        void onCancel () { this.pages.relinquish (this.request); }
    }
}
