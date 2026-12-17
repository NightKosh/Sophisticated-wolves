package sophisticated_wolves.packets;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.core.SWAdvancements;
import sophisticated_wolves.item.ItemDogTag;

import javax.annotation.Nonnull;

import static net.minecraft.resources.Identifier.fromNamespaceAndPath;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public record PetNameMessageToServer(
        int animalId,
        String text
) implements CustomPacketPayload {

    public static final Type<PetNameMessageToServer> TYPE =
            new Type<>(fromNamespaceAndPath(ModInfo.ID, "pet_name"));

    public static final StreamCodec<ByteBuf, PetNameMessageToServer> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.INT, PetNameMessageToServer::animalId,
                    ByteBufCodecs.STRING_UTF8, PetNameMessageToServer::text,
                    PetNameMessageToServer::new
            );

    @Nonnull
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PetNameMessageToServer msg, IPayloadContext context) {
        context.enqueueWork(() -> msg.applyTo(context.player()));
    }

    public void applyTo(Player player) {
        var level = player.level();
        if (level.getEntity(animalId) instanceof TamableAnimal animal && ItemDogTag.canRename(animal, player)) {
            animal.setCustomName(Component.literal(text));
            SWAdvancements.giveAdvancement(player, level, SWAdvancements.NAME_TO_REMEMBER);
        }
    }

}
