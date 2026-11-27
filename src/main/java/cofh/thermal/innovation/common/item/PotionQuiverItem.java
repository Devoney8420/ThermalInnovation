package cofh.thermal.innovation.common.item;

import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.core.component.DataComponents;
import cofh.core.common.capability.CoreCapabilities;
import cofh.core.common.item.IMultiModeItem;
import cofh.core.util.ProxyUtils;
import cofh.core.util.helpers.FluidHelper;
import cofh.lib.api.capability.IArcheryAmmoItem;
import cofh.lib.api.item.IColorableItem;
import cofh.lib.common.fluid.FluidContainerItemWrapper;
import cofh.lib.util.Utils;
import cofh.thermal.core.common.config.ThermalCoreConfig;
import cofh.thermal.lib.common.item.FluidContainerItemAugmentable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.*;
import cofh.core.common.fluid.PotionFluid;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static cofh.core.util.helpers.ArcheryHelper.findArrows;
import static cofh.core.util.helpers.AugmentableHelper.getPropertyWithDefault;
import static cofh.core.util.helpers.AugmentableHelper.setAttributeFromAugmentAdd;
import static cofh.core.util.helpers.ItemHelper.areItemStacksEqualIgnoreTags;
import static cofh.lib.api.ContainerType.ITEM;
import static cofh.lib.util.Utils.getItemEnchantmentLevel;
import static cofh.lib.util.constants.NBTTags.*;
import static cofh.lib.util.helpers.StringHelper.*;
import static cofh.thermal.lib.util.ThermalAugmentRules.createAllowValidator;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

public class PotionQuiverItem extends FluidContainerItemAugmentable implements IColorableItem, IMultiModeItem {

    protected int fluidPerUse = 50;

    protected int arrowCapacity;

    public PotionQuiverItem(Properties builder, int fluidCapacity, int arrowCapacity) {

        this(builder, fluidCapacity, arrowCapacity, FluidHelper::hasPotionTag);

        ProxyUtils.registerItemModelProperty(this, ResourceLocation.parse("color"), (stack, world, entity, seed) -> (stack.has(DataComponents.DYED_COLOR) ? 1.0F : 0));
        ProxyUtils.registerItemModelProperty(this, ResourceLocation.parse("arrows"), (stack, world, entity, seed) -> getStoredArrows(stack) / (float) getMaxArrows(stack));
        ProxyUtils.registerItemModelProperty(this, ResourceLocation.parse("state"), (stack, world, entity, seed) -> (getFluidAmount(stack) > 0 ? 0.5F : 0) + (getMode(stack) > 0 ? 0.25F : 0));
        ProxyUtils.registerColorable(this);

        numSlots = () -> ThermalCoreConfig.toolAugments;
        augValidator = createAllowValidator(TAG_AUGMENT_TYPE_UPGRADE, TAG_AUGMENT_TYPE_FLUID, TAG_AUGMENT_TYPE_POTION, TAG_AUGMENT_TYPE_FILTER);
    }

    public PotionQuiverItem(Properties builder, int fluidCapacity, int arrowCapacity, Predicate<FluidStack> validator) {

        super(builder, fluidCapacity, validator);
        this.arrowCapacity = arrowCapacity;
    }

    public void setFluidPerUse(int fluidPerUse) {

        this.fluidPerUse = fluidPerUse;
    }

    @Override
    protected void tooltipDelegate(ItemStack stack, @Nullable Level worldIn, List<Component> tooltip, TooltipFlag flagIn) {

        tooltip.add(getTextComponent("info.thermal.quiver.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(getTextComponent("info.thermal.quiver.use.sneak").withStyle(ChatFormatting.DARK_GRAY));

        tooltip.add(getTextComponent("info.thermal.quiver.mode." + getMode(stack)).withStyle(ChatFormatting.ITALIC));
        addModeChangeTooltip(this, stack, worldIn, tooltip, flagIn);

        tooltip.add(isCreative(stack, ITEM)
                ? getTextComponent(localize("info.cofh.arrows") + ": ").append(getTextComponent("info.cofh.infinite").withStyle(ChatFormatting.LIGHT_PURPLE).withStyle(ChatFormatting.ITALIC))
                : getTextComponent(localize("info.cofh.arrows") + ": " + getStoredArrows(stack) + " / " + format(getMaxArrows(stack))));

        FluidStack fluid = getFluid(stack);
        List<MobEffectInstance> effects = new ArrayList<>();
        for (MobEffectInstance effect : PotionFluid.potionContents(fluid).getAllEffects()) {
            effects.add(new MobEffectInstance(effect.getEffect(), getEffectDuration(effect, stack), getEffectAmplifier(effect, stack), effect.isAmbient(), effect.isVisible()));
        }
        potionTooltip(stack, worldIn, tooltip, flagIn, effects, 0.125F);
    }

    @Override
    public int getBarColor(ItemStack stack) {

        if (getFluidAmount(stack) <= 0) {
            return super.getBarColor(stack);
        }
        return FluidHelper.color(getFluid(stack));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {

        return !oldStack.equals(newStack) && (slotChanged || !areItemStacksEqualIgnoreTags(oldStack, newStack, TAG_ARROWS, TAG_FLUID));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level worldIn, Player playerIn, InteractionHand handIn) {

        ItemStack stack = playerIn.getItemInHand(handIn);
        return useDelegate(stack, playerIn, handIn) ? InteractionResultHolder.success(stack) : InteractionResultHolder.pass(stack);
    }

    //    @Override
    //    public ActionResultType onItemUseFirst(ItemStack stack, ItemUseContext context) {
    //
    //        return useDelegate(stack, context.getPlayer(), context.getHand()) ? ActionResultType.SUCCESS : ActionResultType.PASS;
    //    }

    // region HELPERS
    protected void setAttributesFromAugment(ItemStack container, CompoundTag augmentData) {

        CustomData.update(DataComponents.CUSTOM_DATA, container, data -> {
            CompoundTag subTag = data.getCompound(TAG_PROPERTIES);
            setAttributeFromAugmentAdd(subTag, augmentData, TAG_AUGMENT_POTION_AMPLIFIER);
            setAttributeFromAugmentAdd(subTag, augmentData, TAG_AUGMENT_POTION_DURATION);
            data.put(TAG_PROPERTIES, subTag);
        });
        super.setAttributesFromAugment(container, augmentData);
    }

    protected boolean useDelegate(ItemStack stack, Player player, InteractionHand hand) {

        if (Utils.isFakePlayer(player)) {
            return false;
        }
        if (player.isSecondaryUseActive()) {
            ItemStack arrows = findArrows(player);
            if (!arrows.isEmpty() && arrows.getCount() < arrows.getMaxStackSize()) {
                arrows.grow(removeArrows(stack, arrows.getMaxStackSize() - arrows.getCount(), false));
            } else {
                arrows = new ItemStack(Items.ARROW, Math.min(getStoredArrows(stack), 64));
                if (Utils.addToPlayerInventory(player, arrows)) {
                    removeArrows(stack, arrows.getCount(), false);
                }
            }
        } else {
            if (player.getAbilities().instabuild) {
                putArrows(stack, getMaxArrows(stack), false);
            } else {
                ItemStack arrows = findArrows(player);
                arrows.shrink(putArrows(stack, arrows.getCount(), false));
            }
        }
        stack.setPopTime(5);
        return true;
    }

    protected int getStoredArrows(ItemStack stack) {

        return isCreative(stack, ITEM) ? getMaxArrows(stack) : stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(TAG_ARROWS);
    }

    protected int getMaxArrows(ItemStack stack) {

        float base = getPropertyWithDefault(stack, TAG_AUGMENT_BASE_MOD, 1.0F);
        return getMaxStored(stack, Math.round(arrowCapacity * base));
    }

    protected int putArrows(ItemStack stack, int maxArrows, boolean simulate) {

        int stored = getStoredArrows(stack);
        int toAdd = Math.min(maxArrows, Math.max(0, getMaxArrows(stack) - stored));

        if (!simulate && !isCreative(stack, ITEM)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_ARROWS, stored + toAdd));
        }
        return toAdd;
    }

    protected int removeArrows(ItemStack stack, int maxArrows, boolean simulate) {

        if (isCreative(stack, ITEM)) {
            return maxArrows;
        }
        int stored = getStoredArrows(stack);
        int toRemove = Math.min(maxArrows, stored);
        if (!simulate) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_ARROWS, stored - toRemove));
        }
        return toRemove;
    }
    // endregion

    // region IAugmentableItem
    @Override
    public void updateAugmentState(ItemStack container, List<ItemStack> augments) {

        super.updateAugmentState(container, augments);

        int arrowExcess = getStoredArrows(container) - getMaxArrows(container);
        if (arrowExcess > 0) {
            removeArrows(container, arrowExcess, false);
        }
    }
    // endregion

    // region IColorableItem
    @Override
    public int getColor(ItemStack item, int colorIndex) {

        if (colorIndex == 0) {
            return DyedItemColor.getOrDefault(item, 0xFFFFFFFF);
        } else if (colorIndex == 2) {
            return getFluidAmount(item) > 0 ? FluidHelper.color(getFluid(item)) | 0xFF000000 : 0xFFFFFFFF;
        }
        return 0xFFFFFFFF;
    }
    // endregion

    // region IMultiModeItem
    @Override
    public void onModeChange(Player player, ItemStack stack) {

        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4F, 0.6F + 0.2F * getMode(stack));
        ProxyUtils.setOverlayMessage(player, Component.translatable("info.thermal.quiver.mode." + getMode(stack)));
    }
    // endregion

    // region CAPABILITY WRAPPER
    public void registerCapabilities(RegisterCapabilitiesEvent event) {

        event.registerItem(Capabilities.FluidHandler.ITEM, (itemStack, context) -> new PotionQuiverItemWrapper(itemStack, this), this);
        event.registerItem(CoreCapabilities.ArcheryHandler.AMMO, (itemStack, context) -> new PotionQuiverItemWrapper(itemStack, this), this);
    }

    public static class PotionQuiverItemWrapper extends FluidContainerItemWrapper implements IArcheryAmmoItem {

        final PotionQuiverItem quiverItem;

        PotionQuiverItemWrapper(ItemStack containerIn, PotionQuiverItem itemIn) {

            super(containerIn, itemIn);
            this.quiverItem = itemIn;
        }

        @Override
        public void onArrowLoosed(Player shooter) {

            if (shooter != null) {
                if (!shooter.getAbilities().instabuild) {
                    quiverItem.removeArrows(container, 1, false);
                    drain(quiverItem.fluidPerUse, quiverItem.getMode(container) == 1 ? EXECUTE : SIMULATE);
                }
            }
        }

        @Override
        public AbstractArrow createArrowEntity(Level world, Player shooter) {

            FluidStack fluid = quiverItem.getFluid(container);
            ItemStack arrowStack;

            if (quiverItem.getMode(container) == 1 && fluid != null && fluid.getAmount() >= quiverItem.fluidPerUse) {
                List<MobEffectInstance> effects = new ArrayList<>();
                for (MobEffectInstance effect : PotionFluid.potionContents(fluid).getAllEffects()) {
                    effects.add(new MobEffectInstance(effect.getEffect(), quiverItem.getEffectDuration(effect, container), quiverItem.getEffectAmplifier(effect, container), effect.isAmbient(), effect.isVisible()));
                }
                arrowStack = new ItemStack(Items.TIPPED_ARROW);
                arrowStack.set(DataComponents.POTION_CONTENTS, new PotionContents(java.util.Optional.empty(), PotionFluid.potionContents(fluid).customColor(), effects));
                return ((TippedArrowItem) arrowStack.getItem()).createArrow(world, arrowStack, shooter, null);
            }
            arrowStack = new ItemStack(Items.ARROW);
            return ((ArrowItem) arrowStack.getItem()).createArrow(world, arrowStack, shooter, null);
        }

        @Override
        public boolean isEmpty(Player shooter) {

            if (quiverItem.isCreative(container, ITEM) || (shooter != null && shooter.getAbilities().instabuild)) {
                return false;
            }
            return quiverItem.getStoredArrows(container) <= 0;
        }

        @Override
        public boolean isInfinite(ItemStack bow, Player shooter) {

            return shooter != null && shooter.getAbilities().instabuild || getItemEnchantmentLevel(Enchantments.INFINITY, bow) > 0;
        }

    }
    // endregion
}
