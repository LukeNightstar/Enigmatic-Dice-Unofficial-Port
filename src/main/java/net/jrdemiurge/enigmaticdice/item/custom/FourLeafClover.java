package net.jrdemiurge.enigmaticdice.item.custom;

import net.jrdemiurge.enigmaticdice.EnigmaticDice;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.component.TooltipDisplay;
import java.util.function.Consumer;

public class FourLeafClover extends Item {

    private static final Identifier LUCK_MODIFIER_ID = EnigmaticDice.location("four_leaf_clover_luck");

    public FourLeafClover(Properties pProperties) {
        super(pProperties);
    }

    // Called every server tick: stacks inside the ender chest never get inventoryTick.
    public static void updateLuck(Player player) {
        AttributeInstance luck = player.getAttribute(Attributes.LUCK);
        if (luck == null) return;

        int cloverCount = countClovers(player);
        AttributeModifier current = luck.getModifier(LUCK_MODIFIER_ID);

        if (cloverCount == 0) {
            if (current != null) luck.removeModifier(LUCK_MODIFIER_ID);
        } else if (current == null || current.amount() != cloverCount) {
            luck.addOrUpdateTransientModifier(new AttributeModifier(
                    LUCK_MODIFIER_ID,
                    cloverCount,
                    AttributeModifier.Operation.ADD_VALUE
            ));
        }
    }

    private static int countClovers(Player player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.getItem() instanceof FourLeafClover) count += stack.getCount();
        }
        Container enderChest = player.getEnderChestInventory();
        for (int slot = 0; slot < enderChest.getContainerSize(); slot++) {
            ItemStack stack = enderChest.getItem(slot);
            if (stack.getItem() instanceof FourLeafClover) count += stack.getCount();
        }
        return count;
    }

    @Override
    public void appendHoverText(ItemStack pStack, Item.TooltipContext pContext, TooltipDisplay pTooltipDisplay, Consumer<Component> pTooltipComponents, TooltipFlag pIsAdvanced) {
        if (Minecraft.getInstance().hasShiftDown()) {
            pTooltipComponents.accept(Component.translatable("tooltip.enigmaticdice.four_leaf_clever"));
        } else {
            pTooltipComponents.accept(Component.translatable("tooltip.enigmaticdice.holdShift"));
        }
        super.appendHoverText(pStack, pContext, pTooltipDisplay, pTooltipComponents, pIsAdvanced);
    }
}
