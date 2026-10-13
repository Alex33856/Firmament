package moe.nea.firmament.util;

import moe.nea.firmament.events.HandledScreenKeyPressedEvent;
import moe.nea.firmament.keybindings.GenericInputAction;
import moe.nea.firmament.keybindings.InputModifiers;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

public final class HandledScreenKeyPressPublisher {
    private static KeyEvent lastEvent;
    private static boolean lastCancelled;

    private HandledScreenKeyPressPublisher() {
    }

    public static boolean publishOnce(KeyEvent input, Screen screen) {
        if (lastEvent == input) {
            return lastCancelled;
        }

        lastEvent = input;
        lastCancelled = HandledScreenKeyPressedEvent.Companion.publish(
            new HandledScreenKeyPressedEvent(
                screen,
                GenericInputAction.of(input),
                InputModifiers.of(input)
            )
        ).getCancelled();

        return lastCancelled;
    }
}
