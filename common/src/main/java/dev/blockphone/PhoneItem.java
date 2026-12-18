package dev.blockphone;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Das Handy. Ein normales Item: liegt in der Hotbar oder in der Offhand.
 * Rechtsklick in der Haupthand oeffnet den Startbildschirm. In der Nebenhand tut Rechtsklick nichts,
 * damit man normal bauen und essen kann (oeffnen dann mit der Taste P).
 */
public class PhoneItem extends Item {
    public PhoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Nebenhand: nichts tun und die Haupthand nicht blockieren
        if (hand == InteractionHand.OFF_HAND) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) {
            dev.blockphone.client.ClientHooks.openPhone();
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Zusatzzeile mit der Gehaeusefarbe (nur bei gefaerbten Handys). */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        DyeColor color = PhoneColor.get(stack);
        if (color != null) {
            lines.add(Component.translatable("item.blockphone.phone.color",
                    Component.translatable("color.minecraft." + color.getName())).withStyle(ChatFormatting.GRAY));
        }
    }
}
