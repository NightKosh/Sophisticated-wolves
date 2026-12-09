package sophisticated_wolves.event;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.client.renderer.SophisticatedWolfRenderer;
import sophisticated_wolves.core.SWEntities;


/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
@EventBusSubscriber(modid = ModInfo.ID, value = Dist.CLIENT)
public class SWEventsClient {

    @SubscribeEvent
    public static void entityRenderers(RegisterEvent event) {
        event.register(ClientRegistries.ENTITY_RENDERER, helper -> {
            helper.register(
                    SWEntities.getSophisticatedWolfType().builtInRegistryHolder().key().identifier(),
                    (EntityRendererProvider<Wolf>) SophisticatedWolfRenderer::new
            );
        });
    }

}
