package ru.multitool.znak;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ZnakPack {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final char FIRST_GLYPH = '\uE000';

    private static final Map<String, Integer> GLYPHS = new LinkedHashMap<>();
    private static volatile Path file;
    private static volatile String sha1 = "";
    private static volatile int glyphCount;

    public static synchronized void build() {
        Path target = ZnakStore.dir().resolve("znak-pack.zip");
        Path temp = ZnakStore.dir().resolve("znak-pack.zip.tmp");
        List<Badge> badges = new ArrayList<>();
        for (Badge badge : ZnakStore.badges()) {
            if (badge.hasAvatar()) {
                badges.add(badge);
            }
        }
        badges.sort(Comparator.comparing(badge -> badge.id));

        if (badges.isEmpty()) {
            GLYPHS.clear();
            glyphCount = 0;
            sha1 = "";
            file = null;
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
            }
            return;
        }

        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            JsonArray providers = new JsonArray();
            Map<String, Integer> glyphs = new LinkedHashMap<>();

            try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
                writeEntry(zip, "pack.mcmeta", packMeta());
                int code = FIRST_GLYPH;
                for (Badge badge : badges) {
                    byte[] png = icon(badge);
                    if (png == null) {
                        continue;
                    }
                    writeEntry(zip, "assets/znak/textures/badges/" + badge.id + ".png", png);

                    JsonObject provider = new JsonObject();
                    provider.addProperty("type", "bitmap");
                    provider.addProperty("file", "znak:badges/" + badge.id + ".png");
                    provider.addProperty("ascent", 8);
                    provider.addProperty("height", 9);
                    JsonArray chars = new JsonArray();
                    chars.add(String.valueOf((char) code));
                    provider.add("chars", chars);
                    providers.add(provider);

                    glyphs.put(badge.id.toLowerCase(Locale.ROOT), code);
                    code++;
                }

                if (providers.size() == 0) {
                    GLYPHS.clear();
                    glyphCount = 0;
                    sha1 = "";
                    file = null;
                    return;
                }

                JsonObject font = new JsonObject();
                font.add("providers", providers);
                writeEntry(zip, "assets/znak/font/badges.json",
                        GSON.toJson(font).getBytes(StandardCharsets.UTF_8));
            }

            byte[] bytes = buffer.toByteArray();
            Files.write(temp, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException error) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }

            GLYPHS.clear();
            GLYPHS.putAll(glyphs);
            glyphCount = glyphs.size();
            sha1 = hex(MessageDigest.getInstance("SHA-1").digest(bytes));
            file = target;
            LOGGER.info("Ресурспак значков собран: {} картинок, {} байт", glyphCount, bytes.length);
        } catch (Exception error) {
            LOGGER.warn("Не удалось собрать ресурспак значков", error);
        }
    }

    private static byte[] packMeta() {
        JsonObject pack = new JsonObject();
        pack.addProperty("pack_format", 15);
        pack.addProperty("description", "Znak: картинки значков");
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] icon(Badge badge) {
        Path source = ZnakStore.avatarsDir().resolve(badge.avatar);
        if (!Files.isRegularFile(source)) {
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(source.toFile());
            if (image == null) {
                return null;
            }
            BufferedImage scaled = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = scaled.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.drawImage(image, 0, 0, 16, 16, null);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(scaled, "png", out);
            return out.toByteArray();
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Не удалось прочитать аватар {}", source, error);
            return null;
        }
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0L);
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }

    private static String hex(byte[] digest) {
        StringBuilder builder = new StringBuilder();
        for (byte value : digest) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    public static Integer glyphFor(Badge badge) {
        if (badge == null) {
            return null;
        }
        return GLYPHS.get(badge.id.toLowerCase(Locale.ROOT));
    }

    public static String glyphText(Badge badge) {
        Integer code = glyphFor(badge);
        return code == null ? null : String.valueOf((char) code.intValue());
    }

    public static Path file() {
        return file;
    }

    public static String sha1() {
        return sha1;
    }

    public static int glyphCount() {
        return glyphCount;
    }

    public static String packUrl() {
        String base = ZnakStore.settings().publicUrl == null ? "" : ZnakStore.settings().publicUrl.trim();
        if (base.isEmpty() || file == null) {
            return null;
        }
        if (!base.endsWith("/")) {
            base = base + "/";
        }
        return base + "znak-pack.zip";
    }

    private ZnakPack() {
    }
}
