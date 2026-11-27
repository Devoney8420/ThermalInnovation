package cofh.thermal.innovation.test;

import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.core.component.DataComponents;
import cofh.lib.api.item.IColorableItem;
import cofh.core.common.item.IMultiModeItem;
import cofh.core.common.capability.CoreCapabilities;
import cofh.core.common.fluid.PotionFluid;
import cofh.thermal.innovation.common.item.PotionInfuserItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Objects;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder("thermal_innovation_tests")
@PrefixGameTestTemplate(false)
public final class InnovationGameTests {

    @GameTest(template = "innovation")
    public static void itemsAndCraftingRecipesLoad(GameTestHelper test) {

        var recipes = test.getLevel().getRecipeManager();
        for (String path : new String[]{"flux_drill", "flux_saw", "flux_capacitor", "flux_magnet",
                "fluid_reservoir", "potion_infuser", "potion_quiver"}) {
            var item = stack(path);
            test.assertTrue(item.is(ItemTags.DYEABLE), path + " should support the dye recipe");
            item.set(DataComponents.DYED_COLOR, new DyedItemColor(0x123456, true));
            int tintIndex = path.equals("fluid_reservoir") ? 1 : 0;
            test.assertTrue(((IColorableItem) item.getItem()).getColor(item, tintIndex) == 0xFF123456,
                    path + " lost the dyed color or its alpha channel");
            test.assertTrue(recipes.byKey(id(path)).isPresent(), "Missing crafting recipe for " + path);
        }
        test.succeed();
    }

    @GameTest(template = "innovation")
    public static void chargedToolsHarvestAndAcceptMiningEnchantments(GameTestHelper test) {

        var drill = stack("flux_drill");
        var saw = stack("flux_saw");
        var enchantments = test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        for (var tool : new ItemStack[]{drill, saw}) {
            test.assertTrue(tool.isPrimaryItemFor(enchantments.getHolderOrThrow(Enchantments.EFFICIENCY)), "Efficiency missing");
            test.assertTrue(tool.isPrimaryItemFor(enchantments.getHolderOrThrow(Enchantments.FORTUNE)), "Fortune missing");
            test.assertTrue(tool.getCapability(CoreCapabilities.AreaEffectHandler.ITEM) != null, "Missing area effect capability");
            var energy = Objects.requireNonNull(tool.getCapability(Capabilities.EnergyStorage.ITEM));
            test.assertTrue(energy.receiveEnergy(1000, false) > 0, "Tool could not receive energy");
        }
        test.assertTrue(drill.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()), "Charged drill cannot harvest iron");
        test.assertTrue(saw.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) > 1, "Charged saw does not cut logs faster");
        test.succeed();
    }

    @GameTest(template = "innovation")
    public static void fluidReservoirAndPotionItemsKeepTheirContents(GameTestHelper test) {

        var reservoir = stack("fluid_reservoir");
        var water = Objects.requireNonNull(reservoir.getCapability(Capabilities.FluidHandler.ITEM));
        test.assertTrue(water.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000, "Reservoir did not fill");
        test.assertTrue(water.drain(500, EXECUTE).isEmpty(), "Reservoir drained while in fill mode");
        ((IMultiModeItem) reservoir.getItem()).setMode(reservoir, 1);
        test.assertTrue(water.drain(500, EXECUTE).getAmount() == 500, "Reservoir did not drain in empty mode");
        var potion = PotionFluid.getPotionAsFluid(500, new PotionContents(Potions.SWIFTNESS));
        var quiver = stack("potion_quiver");
        var quiverFluid = Objects.requireNonNull(quiver.getCapability(Capabilities.FluidHandler.ITEM));
        test.assertTrue(quiverFluid.fill(potion.copy(), EXECUTE) == 500, "Quiver did not accept potion");
        var ammo = Objects.requireNonNull(quiver.getCapability(CoreCapabilities.ArcheryHandler.AMMO));
        ((IMultiModeItem) quiver.getItem()).setMode(quiver, 1);
        var shooter = test.makeMockPlayer(GameType.SURVIVAL);
        var projectile = ammo.createArrowEntity(test.getLevel(), shooter);
        test.assertTrue(projectile instanceof Arrow arrow && arrow.getColor() != -1, "Quiver did not create a tipped arrow");
        var infuser = stack("potion_infuser");
        var infuserFluid = Objects.requireNonNull(infuser.getCapability(Capabilities.FluidHandler.ITEM));
        test.assertTrue(infuserFluid.fill(potion.copy(), EXECUTE) == 500, "Infuser did not accept potion");
        var loaded = ItemStack.parse(test.getLevel().registryAccess(), infuser.save(test.getLevel().registryAccess())).orElseThrow();
        var mob = test.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        ((PotionInfuserItem) loaded.getItem()).interactLivingEntity(loaded, player, mob, InteractionHand.MAIN_HAND);
        test.assertTrue(mob.hasEffect(MobEffects.MOVEMENT_SPEED), "Stored potion lost its Speed effect");
        var remaining = Objects.requireNonNull(loaded.getCapability(Capabilities.FluidHandler.ITEM));
        test.assertTrue(remaining.getFluidInTank(0).getAmount() == 250, "Infusion did not consume 250 mB");
        test.succeed();
    }

    private static ResourceLocation id(String path) {

        return ResourceLocation.fromNamespaceAndPath("thermal", path);
    }

    private static ItemStack stack(String path) {

        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id(path)).orElseThrow());
    }

}
