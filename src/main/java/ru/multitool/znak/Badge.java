package ru.multitool.znak;

public final class Badge {

    public String id = "";
    public String name = "";
    public String symbol = "★";
    public String color = "#FFD54A";
    public String icon = "minecraft:paper";
    public String avatar = "";

    public int rgb() {
        String value = color == null ? "" : color.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        try {
            return Integer.parseInt(value, 16) & 0xFFFFFF;
        } catch (RuntimeException error) {
            return 0xFFFFFF;
        }
    }

    public boolean hasAvatar() {
        return avatar != null && !avatar.trim().isEmpty();
    }
}
