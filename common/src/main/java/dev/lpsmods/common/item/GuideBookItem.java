package dev.lpsmods.common.item;

import dev.lpsmods.common.core.CommonDataComponents;
import dev.lpsmods.common.client.GuideScreen;
import dev.lpsmods.common.data.GuideNavigation;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Author: legopitstop
 */
public class GuideBookItem extends Item {
    public GuideBookItem(Properties pProperties) {
        super(pProperties);
    }

    public GuideBookItem(ResourceLocation pageId) {
        this(new Item.Properties().stacksTo(1).component(CommonDataComponents.PAGE_ID, pageId));
    }

    public GuideBookItem(ResourceLocation pageId, GuideNavigation navigation) {
        this(new Item.Properties().stacksTo(1).component(CommonDataComponents.PAGE_ID, pageId)
                .component(CommonDataComponents.NAVIGATION, navigation));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level pLevel, Player pPlayer, InteractionHand pUsedHand) {
        ItemStack stack = pPlayer.getItemInHand(pUsedHand);
        ResourceLocation pageId = stack.get(CommonDataComponents.PAGE_ID);
        if (pageId == null) {
            if (pLevel.isClientSide) {
                pPlayer.displayClientMessage(Component.translatable("message.lpsm_common.missing_page_id")
                        .withStyle(ChatFormatting.RED), true);
            }
            return super.use(pLevel, pPlayer, pUsedHand);
        }
        if (pLevel.isClientSide) {
            GuideScreen.resume(pageId, stack.getOrDefault(CommonDataComponents.NAVIGATION, GuideNavigation.DEFAULT));
        }
        return InteractionResultHolder.sidedSuccess(stack, pLevel.isClientSide);
    }
}
