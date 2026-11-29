package com.example.simscraft;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

public final class Store {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, SimData> players = new HashMap<>();
    // Если файл повреждён, не перезаписываем его пустыми данными
    private static boolean canSave = true;

    private Store() {}

    public static SimData get(ServerPlayerEntity player) {
        return players.computeIfAbsent(player.getUuidAsString(), id -> new SimData());
    }

    /** Общая тюрьма хранится в отдельной служебной записи. */
    public static SimData jail() {
        return players.computeIfAbsent("common_jail", id -> new SimData());
    }

    private static Path file(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("simscraft.json");
    }

    public static void load(MinecraftServer server) {
        players = new HashMap<>();
        canSave = true;
        Path path = file(server);
        if (!Files.exists(path)) return;
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            Map<String, SimData> loaded = GSON.fromJson(json, new TypeToken<Map<String, SimData>>() {}.getType());
            if (loaded != null) players = loaded;
        } catch (Exception e) {
            canSave = false;
            SimsCraft.LOGGER.error("Не удалось прочитать {}", path, e);
        }
    }

    public static void save(MinecraftServer server) {
        if (!canSave) return;
        Path path = file(server);
        Path temp = path.resolveSibling("simscraft.json.tmp");
        try {
            Files.writeString(temp, GSON.toJson(players), StandardCharsets.UTF_8);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            SimsCraft.LOGGER.error("Не удалось сохранить {}", path, e);
        }
    }
}
