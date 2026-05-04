package io.github.flemmli97.simplequests_api.registry;

import io.github.flemmli97.simplequests_api.player.PlayerQuestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

public class PlayerQuestDataRegistry {

    private static final Map<Identifier, Function<ServerPlayer, PlayerQuestData>> MAP = new HashMap<>();

    public static synchronized void registerFetcher(Identifier id, Function<ServerPlayer, PlayerQuestData> fetcher) {
        if (MAP.containsKey(id))
            throw new IllegalStateException("Fetcher for " + id + " already registered");
        MAP.put(id, fetcher);
    }

    public static Optional<PlayerQuestData> get(Identifier id, ServerPlayer player) {
        Function<ServerPlayer, PlayerQuestData> func = MAP.get(id);
        if (func != null)
            return Optional.ofNullable(func.apply(player));
        return Optional.empty();
    }

    public static void applyAll(ServerPlayer player, Consumer<PlayerQuestData> app) {
        for (Function<ServerPlayer, PlayerQuestData> fetch : MAP.values()) {
            app.accept(fetch.apply(player));
        }
    }
}
