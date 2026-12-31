package dev.customgui;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.nio.file.Files;

/** Forge addon entrypoint. Call on logical server thread. Bukkit has the admin-only command. */
@Mod.EventBusSubscriber(modid = "customgui")
public final class GuiOpenApi {
    private GuiOpenApi() {}

    public static boolean open(ServerPlayer player, String layout) {
        try {
            if (player == null || player.hasDisconnected() || !player.getServer().isSameThread())
                return false;
            Sync.name(layout);
            var f = ServerEconomy.root(player).resolve("layouts").resolve(layout + ".json");
            if (!Files.isRegularFile(f) || Files.size(f) > 4 * 1024 * 1024)
                return false;
            Sync.NET.send(PacketDistributor.PLAYER.with(() -> player), new Sync.Packet(27, layout, 0, 0, new byte[0]));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cguiopen").requires(s -> s.hasPermission(2)).then(Commands.argument("player",
            EntityArgument.player()).then(Commands.argument("layout", StringArgumentType.word()).executes(c -> {
            var p = EntityArgument.getPlayer(c, "player");
            var layout = StringArgumentType.getString(c, "layout");
            if (!open(p, layout)) {
                c.getSource().sendFailure(Component.literal("CustomGUI: GUI 또는 대상 플레이어를 확인하세요."));
                return 0;
            }
            return 1;
        }))));
    }
}
