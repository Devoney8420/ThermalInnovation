package cofh.thermal.innovation.client.event;

import net.minecraft.resources.ResourceLocation;
import cofh.thermal.innovation.client.model.FluidReservoirItemModel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent.RegisterGeometryLoaders;

import static cofh.lib.util.constants.ModIds.ID_THERMAL_INNOVATION;

@EventBusSubscriber(value = Dist.CLIENT, modid = ID_THERMAL_INNOVATION)
public class TInoClientSetupEvents {

    private TInoClientSetupEvents() {

    }

    @SubscribeEvent
    public static void registerModels(final RegisterGeometryLoaders event) {

        event.register(ResourceLocation.fromNamespaceAndPath(ID_THERMAL_INNOVATION, "reservoir"), new FluidReservoirItemModel.Loader());
    }

}
