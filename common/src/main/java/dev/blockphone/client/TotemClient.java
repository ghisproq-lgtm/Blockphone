package dev.blockphone.client;

import dev.blockphone.PhoneTotem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Totem im Handy auf dem Client: Hinweis im Tooltip des Handys, Testlauf antreiben. */
public final class TotemClient {
    private TotemClient() {}

    public static void onTooltip(net.minecraft.world.item.ItemStack stack, java.util.List<Component> lines) {
        if (!PhoneTotem.hasTotem(stack)) return;
        // direkt unter den Namen, damit es zu sehen ist
        int at = Math.min(1, lines.size());
        lines.add(at, Component.translatable("tooltip.blockphone.totem_inside").withStyle(ChatFormatting.GOLD));
        lines.add(at + 1, Component.translatable("tooltip.blockphone.totem_offhand").withStyle(ChatFormatting.GRAY));
    }

    public static void onClientTick() {
        // @dev
        if (DevHarness.AVAILABLE && TotemTest.ENABLED) TotemTest.tick(Minecraft.getInstance());
        // @end-dev
    }
}
