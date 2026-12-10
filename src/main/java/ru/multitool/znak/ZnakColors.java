package ru.multitool.znak;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class ZnakColors {

    private static final Map<String, String> NAMED = new LinkedHashMap<>();

    static {
        add("#FF5555", "красный", "красн", "red", "крсн");
        add("#FFAA00", "оранжевый", "оранж", "orange", "рыжий");
        add("#FFFF55", "жёлтый", "желтый", "жёлт", "желт", "yellow", "yellowish");
        add("#55FF55", "зелёный", "зеленый", "зелён", "зелен", "green");
        add("#55FFFF", "голубой", "циан", "бирюзовый", "cyan", "aqua", "sky");
        add("#5555FF", "синий", "син", "blue");
        add("#AA00AA", "фиолетовый", "фиолет", "пурпурный", "purple", "violet");
        add("#FF55FF", "розовый", "роз", "pink", "magenta");
        add("#FFFFFF", "белый", "бел", "white");
        add("#AAAAAA", "серый", "сер", "gray", "grey");
        add("#555555", "тёмно-серый", "темно-серый", "darkgray", "darkgrey", "dark_gray");
        add("#000000", "чёрный", "черный", "черн", "black");
        add("#FFD54A", "золотой", "золото", "gold", "golden");
        add("#FFD700", "золотистый", "золотист", "yellow-gold");
        add("#9146FF", "твич", "twitch", "фиолет-твич");
        add("#00AA00", "травяной", "зелень", "lime");
        add("#8B4513", "коричневый", "коричн", "brown");
        add("#C0C0C0", "серебряный", "серебро", "silver");
        add("#1E90FF", "лазурный", "dodger", "васильковый");
        add("#FF69B4", "ярко-розовый", "hotpink", "hot_pink");
        add("#800000", "бордовый", "бордо", "maroon");
        add("#808000", "оливковый", "олива", "olive");
        add("#008080", "морской", "teal", "бирюза");
        add("#4B0082", "индиго", "indigo");
    }

    private static void add(String hex, String... names) {
        for (String name : names) {
            NAMED.put(name.toLowerCase(Locale.ROOT), hex);
        }
    }

    public static String resolve(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (clean.isEmpty()) {
            return null;
        }
        if (clean.matches("#?[0-9a-fA-F]{6}")) {
            return clean.startsWith("#") ? clean.toUpperCase(Locale.ROOT) : ("#" + clean.toUpperCase(Locale.ROOT));
        }
        String direct = NAMED.get(clean);
        if (direct != null) {
            return direct;
        }
        String normalized = clean.replaceAll("[\\s_\\-]+", "");
        for (Map.Entry<String, String> entry : NAMED.entrySet()) {
            if (entry.getKey().replaceAll("[\\s_\\-]+", "").equals(normalized)) {
                return entry.getValue();
            }
        }
        for (Map.Entry<String, String> entry : NAMED.entrySet()) {
            String key = entry.getKey().replaceAll("[\\s_\\-]+", "");
            if (key.length() >= 4 && (normalized.startsWith(key) || normalized.contains(key))) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static String namesHint() {
        return "красный, оранжевый, жёлтый, зелёный, голубой, синий, фиолетовый, розовый, белый, серый, чёрный, золотой, твич";
    }

    private ZnakColors() {
    }
}
