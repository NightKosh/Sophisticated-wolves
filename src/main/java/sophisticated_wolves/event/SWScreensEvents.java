package sophisticated_wolves.event;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.core.SWMenu;
import sophisticated_wolves.gui.menu.DogBowlContainerMenu;
import sophisticated_wolves.gui.screen.DogBowlScreen;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
@EventBusSubscriber(modid = ModInfo.ID, value = Dist.CLIENT)
public class SWScreensEvents {

    @SubscribeEvent
    public static void clientSetup(RegisterEvent event) {
        event.register(ClientRegistries.MENU_SCREEN, helper -> helper.register(
                SWMenu.DOG_BOWL.getId(),
                (MenuScreens.ScreenConstructor<DogBowlContainerMenu, DogBowlScreen>) DogBowlScreen::new
        ));
    }

}
