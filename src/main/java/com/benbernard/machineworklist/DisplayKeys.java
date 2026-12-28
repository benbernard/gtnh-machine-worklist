package com.benbernard.machineworklist;

import org.lwjgl.input.Keyboard;

/** Explicit Left Alt chords only. Never forward ordinary typing or raw key events. */
final class DisplayKeys {

    private DisplayKeys() {}

    static String command(int key, boolean shift) {
        if (key >= Keyboard.KEY_1 && key <= Keyboard.KEY_9) {
            if (shift && key == Keyboard.KEY_8) return "*";
            if (shift && key == Keyboard.KEY_9) return "(";
            return Integer.toString(key - Keyboard.KEY_1 + 1);
        }
        return switch (key) {
            case Keyboard.KEY_LEFT -> "newer";
            case Keyboard.KEY_RIGHT -> "older";
            case Keyboard.KEY_HOME -> "newest";
            case Keyboard.KEY_PRIOR -> "worklist";
            case Keyboard.KEY_NEXT -> "calculator";
            case Keyboard.KEY_0 -> shift ? ")" : "0";
            case Keyboard.KEY_NUMPAD0 -> "0";
            case Keyboard.KEY_NUMPAD1 -> "1";
            case Keyboard.KEY_NUMPAD2 -> "2";
            case Keyboard.KEY_NUMPAD3 -> "3";
            case Keyboard.KEY_NUMPAD4 -> "4";
            case Keyboard.KEY_NUMPAD5 -> "5";
            case Keyboard.KEY_NUMPAD6 -> "6";
            case Keyboard.KEY_NUMPAD7 -> "7";
            case Keyboard.KEY_NUMPAD8 -> "8";
            case Keyboard.KEY_NUMPAD9 -> "9";
            case Keyboard.KEY_ADD -> "+";
            case Keyboard.KEY_EQUALS -> shift ? "+" : "=";
            case Keyboard.KEY_MINUS, Keyboard.KEY_SUBTRACT -> "-";
            case Keyboard.KEY_MULTIPLY -> "*";
            case Keyboard.KEY_SLASH, Keyboard.KEY_DIVIDE -> "/";
            case Keyboard.KEY_PERIOD, Keyboard.KEY_DECIMAL -> ".";
            case Keyboard.KEY_RETURN, Keyboard.KEY_NUMPADENTER -> "=";
            case Keyboard.KEY_BACK -> "erase";
            case Keyboard.KEY_DELETE -> "clear";
            default -> null;
        };
    }
}
