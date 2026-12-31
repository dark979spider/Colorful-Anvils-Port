package me.rogi27.colorfulanvils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ColorfulAnvilsConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir().resolve("colorfulanvils.json");

    private static ColorfulAnvilsConfig INSTANCE;

    public boolean enableColors = true;
    public boolean enableFormatting = true;
    public boolean enableHexColors = true;
    public boolean enableGradient = true;
    public boolean enableRainbow = true;
    public boolean enableLore = true;

    public String loreSeparator = "|";
    public int maxLoreLines = 10;

    public boolean stripNameItalic = false;

    public boolean usePermissions = false;
    public String usePermission = "colorfulanvils.use";
    public String lorePermission = "colorfulanvils.lore";
    public String gradientPermission = "colorfulanvils.gradient";
    public String rainbowPermission = "colorfulanvils.rainbow";

    public static ColorfulAnvilsConfig get() {
        if (INSTANCE == null) load();
        return INSTANCE;
    }

    public static final int VANILLA_MAX_LORE_LINES = 256;

    public static boolean load() {
        if (Files.exists(CONFIG_PATH)) {
            ColorfulAnvilsConfig loaded;
            try {
                com.google.gson.JsonElement root =
                    com.google.gson.JsonParser.parseString(Files.readString(CONFIG_PATH));
                checkSwitches(root);
                loaded = GSON.fromJson(root, ColorfulAnvilsConfig.class);
            } catch (Exception e) {
                ColorfulAnvils.LOGGER.error("config/colorfulanvils.json has a mistake and couldn't be read. "
                    + "The file was NOT changed. Fix it and run /colorfulanvils reload. Using "
                    + (INSTANCE != null ? "the previous" : "default") + " settings until then.", e);
                if (INSTANCE == null) INSTANCE = new ColorfulAnvilsConfig();
                return false;
            }
            if (loaded == null) loaded = new ColorfulAnvilsConfig();
            loaded.validate();
            INSTANCE = loaded;
            INSTANCE.save();
            return true;
        }
        INSTANCE = new ColorfulAnvilsConfig();
        INSTANCE.save();
        return true;
    }

    public static boolean reload() {
        return load();
    }

    private static void checkSwitches(com.google.gson.JsonElement root) {
        if (root == null || root.isJsonNull()) return;
        if (!root.isJsonObject()) throw new IllegalArgumentException("the file must start with { and end with }");
        com.google.gson.JsonObject obj = root.getAsJsonObject();
        for (java.lang.reflect.Field f : ColorfulAnvilsConfig.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != boolean.class) continue;
            com.google.gson.JsonElement v = obj.get(f.getName());
            if (v == null) continue;
            boolean ok = v.isJsonPrimitive() && (v.getAsJsonPrimitive().isBoolean()
                || v.getAsString().equalsIgnoreCase("true") || v.getAsString().equalsIgnoreCase("false"));
            if (!ok) {
                throw new IllegalArgumentException("\"" + f.getName() + "\" must be true or false, but it is " + v);
            }
        }
    }

    private void validate() {
        if (loreSeparator == null || loreSeparator.isEmpty()) {
            loreSeparator = "|";
        }
        if (maxLoreLines <= 0) {
            ColorfulAnvils.LOGGER.warn("maxLoreLines must be at least 1, resetting to 10");
            maxLoreLines = 10;
        }
        if (maxLoreLines > VANILLA_MAX_LORE_LINES) {
            ColorfulAnvils.LOGGER.warn("maxLoreLines can't be more than " + VANILLA_MAX_LORE_LINES
                + " (Minecraft's own limit), lowering it to " + VANILLA_MAX_LORE_LINES);
            maxLoreLines = VANILLA_MAX_LORE_LINES;
        }
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this));
        } catch (IOException e) {
            ColorfulAnvils.LOGGER.warn("Failed to save config", e);
        }
    }
}
