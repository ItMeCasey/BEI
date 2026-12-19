package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.index.RecipeIndex;
import com.itmecasey.bei.index.VanillaRecipes;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.predicates.PotionsPredicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.PotionIngredient;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Optional S2C payload sending the server's {@link BrewingRecipe}s on Fabric 26.3+.
 */
public final class BrewingChannel {
    private static final int MAX_BLOCK = 1 << 20;
    private static final int MAX_RECIPES = 4096;

    private record Batch(byte[] data) implements CustomPacketPayload {
        static final CustomPacketPayload.Type<Batch> TYPE = new CustomPacketPayload.Type<>(Bei.id("brewing"));
        static final StreamCodec<RegistryFriendlyByteBuf, Batch> CODEC = StreamCodec.of(
                (buf, b) -> buf.writeByteArray(b.data()),
                buf -> new Batch(buf.readByteArray(MAX_BLOCK)));

        @Override
        public CustomPacketPayload.Type<Batch> type() {
            return TYPE;
        }
    }

    private BrewingChannel() {
    }

    public static void registerPayload(PayloadTypeRegistry<RegistryFriendlyByteBuf> registry) {
        registry.register(Batch.TYPE, Batch.CODEC);
    }

    public static void registerClient() {
        ClientPlayNetworking.registerGlobalReceiver(Batch.TYPE, (batch, context) -> context.client().execute(() -> {
            try {
                VanillaRecipes.setServerBrewing(decode(batch.data()));
                RecipeIndex.refreshVanilla();
            } catch (RuntimeException e) {
                Bei.LOGGER.warn("Could not read brewing recipes from the server", e);
            }
        }));
    }

    public static void sendAll(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, Batch.TYPE) || player.level().getServer() == null) {
            return;
        }
        List<VanillaRecipes.BrewingData> entries = new ArrayList<>();
        for (RecipeHolder<?> holder : player.level().getServer().getRecipeManager().getRecipes()) {
            if (!(holder.value() instanceof BrewingRecipe brewing)) {
                continue;
            }
            if (entries.size() >= MAX_RECIPES) {
                break;
            }
            try {
                List<ItemStack> inputs = resolveIngredient(brewing.getInput());
                List<ItemStack> reagents = resolveIngredient(brewing.getReagent());
                ItemStack output = brewing.getOutput().create();
                if (!inputs.isEmpty() && !reagents.isEmpty() && !output.isEmpty()) {
                    entries.add(new VanillaRecipes.BrewingData(holder.id().identifier().toString(), inputs, reagents, output));
                }
            } catch (RuntimeException e) {
                Bei.LOGGER.debug("Skipping brewing recipe {}", holder.id(), e);
            }
        }
        RegistryFriendlyByteBuf out = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.level().registryAccess());
        out.writeVarInt(entries.size());
        for (VanillaRecipes.BrewingData entry : entries) {
            out.writeUtf(entry.id(), 256);
            writeStacks(out, entry.inputs());
            writeStacks(out, entry.reagents());
            ItemStack.STREAM_CODEC.encode(out, entry.output());
        }
        byte[] bytes = new byte[out.readableBytes()];
        out.readBytes(bytes);
        if (bytes.length <= MAX_BLOCK) {
            ServerPlayNetworking.send(player, new Batch(bytes));
        }
    }

    private static List<ItemStack> resolveIngredient(PotionIngredient pi) {
        List<ItemStack> out = new ArrayList<>();
        List<Holder<Item>> items = pi.ingredient().items().toList();
        var potionsOpt = pi.potions().flatMap(PotionsPredicate::potions);
        if (potionsOpt.isPresent()) {
            for (Holder<Item> item : items) {
                for (Holder<Potion> potion : potionsOpt.get()) {
                    ItemStack st = new ItemStack(item);
                    st.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
                    out.add(st);
                    if (out.size() >= 16) {
                        return out;
                    }
                }
            }
        } else {
            for (Holder<Item> item : items) {
                out.add(new ItemStack(item));
                if (out.size() >= 16) {
                    return out;
                }
            }
        }
        return out;
    }

    private static void writeStacks(RegistryFriendlyByteBuf buf, List<ItemStack> stacks) {
        buf.writeVarInt(stacks.size());
        for (ItemStack stack : stacks) {
            ItemStack.STREAM_CODEC.encode(buf, stack);
        }
    }

    private static List<ItemStack> readStacks(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n < 0 || n > 64) {
            throw new IllegalArgumentException("Too many brewing stacks: " + n);
        }
        List<ItemStack> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(ItemStack.STREAM_CODEC.decode(buf));
        }
        return list;
    }

    private static List<VanillaRecipes.BrewingData> decode(byte[] data) {
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game.getConnection() == null) {
            return List.of();
        }
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), game.getConnection().registryAccess());
        int count = in.readVarInt();
        if (count < 0 || count > MAX_RECIPES) {
            throw new IllegalArgumentException("Too many brewing recipes: " + count);
        }
        List<VanillaRecipes.BrewingData> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String id = in.readUtf(256);
            List<ItemStack> inputs = readStacks(in);
            List<ItemStack> reagents = readStacks(in);
            ItemStack output = ItemStack.STREAM_CODEC.decode(in);
            list.add(new VanillaRecipes.BrewingData(id, inputs, reagents, output));
        }
        return list;
    }
}
