package ru.multitool.znak;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ZnakStore {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final List<Badge> BADGES = new ArrayList<>();
    private static final Map<UUID, String> ASSIGNED = new LinkedHashMap<>();
    private static final Settings SETTINGS = new Settings();
    private static boolean loaded;
    private static boolean avatarServerStarted;

    public static final class Settings {
        public boolean avatarServer = true;
        public int avatarPort = 8123;
        public String publicUrl = "";
    }

    public static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve("znak");
    }

    public static Path avatarsDir() {
        return dir().resolve("avatars");
    }

    private static Path badgesFile() {
        return dir().resolve("badges.json");
    }

    private static Path playersFile() {
        return dir().resolve("players.json");
    }

    private static Path settingsFile() {
        return dir().resolve("config.json");
    }

    public static synchronized void load() {
        try {
            Files.createDirectories(dir());
            Files.createDirectories(avatarsDir());
        } catch (IOException error) {
            LOGGER.warn("Не удалось создать папку znak", error);
        }
        BADGES.clear();
        ASSIGNED.clear();
        readBadges();
        readPlayers();
        readSettings();
        loaded = true;
        if (BADGES.isEmpty()) {
            create("star", "★");
            create("heart", "❤");
            create("skull", "☠");
            create("crown", "♛");
        }
        saveBadges();
        savePlayers();
        LOGGER.info("Значки загружены: {} шт., назначено игрокам: {}", BADGES.size(), ASSIGNED.size());
    }

    private static void readBadges() {
        Path file = badgesFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (!root.has("badges")) {
                return;
            }
            Set<String> seen = new HashSet<>();
            for (JsonElement element : root.getAsJsonArray("badges")) {
                Badge badge = GSON.fromJson(element, Badge.class);
                if (badge == null) {
                    continue;
                }
                if (!validate(badge)) {
                    LOGGER.warn("Пропущен некорректный значок: {}", element);
                    continue;
                }
                if (!seen.add(badge.id.toLowerCase(Locale.ROOT))) {
                    LOGGER.warn("Пропущен дубликат значка: {}", badge.id);
                    continue;
                }
                BADGES.add(badge);
            }
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Не удалось прочитать badges.json, файл отложен в сторону", error);
            quarantine(file);
        }
    }

    private static boolean validate(Badge badge) {
        if (badge.id == null || !badge.id.matches("[a-zA-Z0-9_-]{1,32}")) {
            return false;
        }
        if (badge.name == null || badge.name.isBlank()) {
            badge.name = badge.id;
        } else {
            badge.name = trim(badge.name, 48);
        }
        badge.symbol = cleanSymbol(badge.symbol);
        if (badge.symbol.isEmpty()) {
            badge.symbol = "★";
        }
        if (badge.color == null || !badge.color.matches("#?[0-9a-fA-F]{6}")) {
            badge.color = "#FFD54A";
        } else if (!badge.color.startsWith("#")) {
            badge.color = "#" + badge.color;
        }
        if (badge.icon == null || badge.icon.isBlank()) {
            badge.icon = "minecraft:paper";
        }
        badge.avatar = cleanFileName(badge.avatar);
        return true;
    }

    private static void readPlayers() {
        Path file = playersFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (!root.has("players")) {
                return;
            }
            JsonObject players = root.getAsJsonObject("players");
            for (String key : players.keySet()) {
                try {
                    UUID uuid = UUID.fromString(key);
                    String badgeId = players.get(key).getAsString();
                    if (byId(badgeId) != null) {
                        ASSIGNED.put(uuid, badgeId);
                    }
                } catch (RuntimeException ignored) {
                }
            }
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Не удалось прочитать players.json, файл отложен в сторону", error);
            quarantine(file);
        }
    }

    private static void readSettings() {
        Path file = settingsFile();
        if (!Files.isRegularFile(file)) {
            saveSettings();
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Settings parsed = GSON.fromJson(reader, Settings.class);
            if (parsed != null) {
                SETTINGS.avatarServer = parsed.avatarServer;
                SETTINGS.avatarPort = parsed.avatarPort >= 1024 && parsed.avatarPort <= 65535 ? parsed.avatarPort : 8123;
                SETTINGS.publicUrl = parsed.publicUrl == null ? "" : parsed.publicUrl.trim();
            }
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Не удалось прочитать config.json, файл отложен в сторону", error);
            quarantine(file);
        }
    }

    private static void quarantine(Path file) {
        try {
            Path broken = file.resolveSibling(file.getFileName() + ".broken-" + System.currentTimeMillis());
            Files.move(file, broken, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Повреждённый файл сохранён как {}", broken.getFileName());
        } catch (IOException error) {
            LOGGER.warn("Не удалось отложить повреждённый файл {}", file, error);
        }
    }

    public static synchronized void saveBadges() {
        JsonObject root = new JsonObject();
        root.add("badges", GSON.toJsonTree(BADGES));
        write(badgesFile(), root);
    }

    public static synchronized void savePlayers() {
        JsonObject players = new JsonObject();
        for (Map.Entry<UUID, String> entry : ASSIGNED.entrySet()) {
            players.addProperty(entry.getKey().toString(), entry.getValue());
        }
        JsonObject root = new JsonObject();
        root.add("players", players);
        write(playersFile(), root);
    }

    public static synchronized void saveSettings() {
        write(settingsFile(), GSON.toJsonTree(SETTINGS));
    }

    private static void write(Path file, JsonElement content) {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(content, writer);
            }
            if (Files.isRegularFile(file)) {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            LOGGER.warn("Не удалось записать {}", file, error);
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
            }
        }
    }

    public static synchronized List<Badge> badges() {
        if (!loaded) {
            load();
        }
        return new ArrayList<>(BADGES);
    }

    public static synchronized Settings settings() {
        if (!loaded) {
            load();
        }
        return SETTINGS;
    }

    public static boolean avatarServerStarted() {
        return avatarServerStarted;
    }

    public static void markAvatarServerStarted(boolean started) {
        avatarServerStarted = started;
    }

    public static synchronized Badge byId(String id) {
        if (id == null) {
            return null;
        }
        if (!loaded) {
            load();
        }
        for (Badge badge : BADGES) {
            if (badge.id.equalsIgnoreCase(id)) {
                return badge;
            }
        }
        return null;
    }

    public static synchronized Badge badgeOf(Player player) {
        if (player == null) {
            return null;
        }
        String id = ASSIGNED.get(player.getUUID());
        if (id == null) {
            return null;
        }
        for (Badge badge : BADGES) {
            if (badge.id.equalsIgnoreCase(id)) {
                return badge;
            }
        }
        return null;
    }

    public static synchronized String assignedId(Player player) {
        return player == null ? null : ASSIGNED.get(player.getUUID());
    }

    public static synchronized void assign(Player player, String badgeId) {
        if (player == null) {
            return;
        }
        if (badgeId == null) {
            if (ASSIGNED.remove(player.getUUID()) != null) {
                savePlayers();
            }
        } else if (!badgeId.equals(ASSIGNED.get(player.getUUID()))) {
            ASSIGNED.put(player.getUUID(), badgeId);
            savePlayers();
        }
    }

    public static synchronized Badge create(String id, String symbol) {
        Badge badge = new Badge();
        badge.id = id;
        badge.name = id;
        badge.symbol = cleanSymbol(symbol);
        if (badge.symbol.isEmpty()) {
            badge.symbol = "★";
        }
        badge.color = "#FFD54A";
        badge.icon = "minecraft:paper";
        BADGES.add(badge);
        saveBadges();
        return badge;
    }

    public static synchronized boolean delete(String id) {
        Badge badge = byId(id);
        if (badge == null) {
            return false;
        }
        BADGES.remove(badge);
        ASSIGNED.values().removeIf(value -> value.equalsIgnoreCase(badge.id));
        saveBadges();
        savePlayers();
        return true;
    }

    public static synchronized String avatarUrl(Badge badge) {
        if (badge == null || !badge.hasAvatar()) {
            return null;
        }
        String base = SETTINGS.publicUrl == null ? "" : SETTINGS.publicUrl.trim();
        if (base.isEmpty()) {
            return null;
        }
        if (!base.endsWith("/")) {
            base = base + "/";
        }
        return base + "avatars/" + badge.avatar.trim();
    }

    public static java.util.List<String> symbolParts(String symbol) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < symbol.length(); index++) {
            char ch = symbol.charAt(index);
            if (Character.isHighSurrogate(ch) && index + 1 < symbol.length()) {
                current.append(ch).append(symbol.charAt(++index));
            } else if (Character.isWhitespace(ch)) {
                if (current.length() > 0) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(ch);
            }
        }
        if (current.length() > 0) {
            parts.add(current.toString());
        }
        return parts;
    }

    public static String cleanSymbol(String symbol) {
        if (symbol == null) {
            return "";
        }
        String clean = symbol.replace("§", "").replaceAll("[\\p{Cntrl}]", "").trim();
        return clean.length() > 8 ? clean.substring(0, 8) : clean;
    }

    public static String cleanFileName(String name) {
        if (name == null) {
            return "";
        }
        String clean = name.trim().replace('\\', '/');
        int slash = clean.lastIndexOf('/');
        if (slash >= 0) {
            clean = clean.substring(slash + 1);
        }
        clean = clean.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        String lower = clean.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) {
            return "";
        }
        return clean;
    }

    public static String trim(String value, int limit) {
        if (value == null) {
            return "";
        }
        String clean = value.replace("§", "").trim();
        return clean.length() > limit ? clean.substring(0, limit) : clean;
    }

    private ZnakStore() {
    }
}
