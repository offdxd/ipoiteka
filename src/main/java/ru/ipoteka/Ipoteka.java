package ru.ipoteka;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Nameable;
import net.minecraft.util.math.BlockPos;

public class Ipoteka implements ModInitializer {
    public static final String ID = "ipoteka";
    public static final Identifier SYNC = new Identifier(ID, "sync");
    public static final Identifier OPEN_PHONE = new Identifier(ID, "open_phone");
    public static final Identifier ARREST = new Identifier(ID, "arrest");
    public static final Identifier ACTION = new Identifier(ID, "action");

    public static final Item PHONE = new PhoneItem(new FabricItemSettings().maxCount(1));

    @Override
    public void onInitialize() {
        Registry.register(Registries.ITEM, new Identifier(ID, "phone"), PHONE);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(e -> e.add(PHONE));

        ServerTickEvents.END_SERVER_TICK.register(Logic::tick);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            IpotekaState st = IpotekaState.get(server);
            PlayerData d = st.of(p.getUuid());
            if (!d.gaveStart) {
                d.gaveStart = true;
                p.getInventory().offerOrDrop(new ItemStack(PHONE));
                p.sendMessage(Text.literal("Добро пожаловать в ДолгоБанк! Ипотека 7 050 000 ₽. "
                        + "Администратор: /ipoteka city — построить город рядом с собой.").formatted(Formatting.GOLD), false);
                st.markDirty();
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, sender) -> {
            int a = buf.readInt();
            server.execute(() -> Logic.action(player, a));
        });

        // Кража из сундуков
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (!world.getBlockState(pos).isOf(Blocks.CHEST)) return ActionResult.PASS;
            BlockEntity be = world.getBlockEntity(pos);
            if (be instanceof Nameable n) {
                Text cn = n.getCustomName();
                if (cn != null && cn.getString().equals(Logic.NEIGHBOR_CHEST)) {
                    Logic.stealChest(sp, (ServerWorld) world, pos);
                    return ActionResult.SUCCESS;
                }
            }
            return ActionResult.PASS;
        });

        // NPC: соседи, продавец, скупщик
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            var tags = entity.getCommandTags();
            if (!(tags.contains(Logic.NEIGHBOR) || tags.contains(Logic.SHOP) || tags.contains(Logic.PAWN))) return ActionResult.PASS;
            if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) return ActionResult.SUCCESS;
            Logic.npc(sp, entity);
            return ActionResult.SUCCESS;
        });

        // Милиция не наносит урона (только задерживает)
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getAttacker() != null && source.getAttacker().getCommandTags().contains(Logic.COP)));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) ->
                dispatcher.register(CommandManager.literal("ipoteka")
                        .then(CommandManager.literal("city").executes(ctx -> {
                            ServerCommandSource s = ctx.getSource();
                            ServerPlayerEntity p = s.getPlayerOrThrow();
                            BlockPos o = p.getBlockPos().add(2, 0, 2);
                            IpotekaState st = IpotekaState.get(s.getServer());
                            new CityBuilder(p.getServerWorld(), o).build(st);
                            st.markDirty();
                            s.sendFeedback(() -> Text.literal("Город построен! Ваша квартира: " + st.homeLabel
                                    + ". Лучше всего на плоской местности (суперплоский мир)."), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("reset").executes(ctx -> {
                            ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                            IpotekaState st = IpotekaState.get(ctx.getSource().getServer());
                            st.players.put(p.getUuid(), new PlayerData());
                            st.of(p.getUuid()).lastDay = 0;
                            st.markDirty();
                            ctx.getSource().sendFeedback(() -> Text.literal("Данные ипотеки сброшены."), false);
                            return 1;
                        }))));
    }
}
