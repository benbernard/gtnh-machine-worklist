package com.benbernard.machineworklist;

/** Track a stable recipe view without triggering tooltip providers while crossing rows. */
final class RecipeVisit {

    private Object screen, handler;
    private int first, shown = -1, pending = -1;
    private long since;

    void clear() {
        screen = handler = null;
        shown = pending = -1;
    }

    boolean observe(Object gui, Object source, int firstVisible, int index, boolean pointed, long now) {
        if (screen != gui || handler != source || first != firstVisible) {
            clear();
            screen = gui;
            handler = source;
            first = firstVisible;
        }
        // The first recipe is a default only until a recipe on this page has been recorded.
        if ((!pointed && shown >= 0) || index == shown) {
            pending = -1;
            return false;
        }
        if (pending != index) {
            pending = index;
            since = now;
        }
        if (now - since < 300_000_000L) return false;
        shown = index;
        pending = -1;
        return true;
    }
}
