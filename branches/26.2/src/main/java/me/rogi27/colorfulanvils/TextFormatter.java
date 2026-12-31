package me.rogi27.colorfulanvils;

import eu.pb4.placeholders.api.node.TextNode;
import eu.pb4.placeholders.api.parsers.NodeParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings("removal")
public class TextFormatter {

    private static final String ESCAPE_PLACEHOLDER = "\u0000ESC\u0000";
    private static final Pattern AMPERSAND_CODE = Pattern.compile("&([0-9a-fA-Fk-oK-OrR])");
    private static final Pattern HEX_CODE = Pattern.compile("&#([0-9A-Fa-f]{6})");
    private static final Pattern SHORT_HEX_CODE = Pattern.compile("&#([0-9A-Fa-f]{3})(?![0-9A-Fa-f]{3})");
    private static final Pattern HEX_TAG = Pattern.compile("<#[0-9A-Fa-f]{6}>");
    private static final Pattern ESCAPED_AMPERSAND = Pattern.compile("&&");
    private static final java.util.Map<String, Integer> NAMED_COLORS = java.util.Map.ofEntries(
        java.util.Map.entry("black", 0x000000),       java.util.Map.entry("dark_blue", 0x0000AA),
        java.util.Map.entry("dark_green", 0x00AA00),  java.util.Map.entry("dark_aqua", 0x00AAAA),
        java.util.Map.entry("dark_red", 0xAA0000),    java.util.Map.entry("dark_purple", 0xAA00AA),
        java.util.Map.entry("gold", 0xFFAA00),        java.util.Map.entry("gray", 0xAAAAAA),
        java.util.Map.entry("dark_gray", 0x555555),   java.util.Map.entry("blue", 0x5555FF),
        java.util.Map.entry("green", 0x55FF55),       java.util.Map.entry("aqua", 0x55FFFF),
        java.util.Map.entry("red", 0xFF5555),         java.util.Map.entry("light_purple", 0xFF55FF),
        java.util.Map.entry("yellow", 0xFFFF55),      java.util.Map.entry("white", 0xFFFFFF)
    );

    private static final String COLOR_STOP =
        "(?:#[0-9A-Fa-f]{6}|#[0-9A-Fa-f]{3}|(?i:dark_blue|dark_green|dark_aqua|dark_red|" +
        "dark_purple|dark_gray|light_purple|black|gold|gray|blue|green|aqua|red|yellow|white))";

    private static final Pattern GRADIENT_PATTERN =
        Pattern.compile("<gradient((?::" + COLOR_STOP + ")+)>(.*?)</gradient>");
    private static final Pattern RAINBOW_PATTERN = Pattern.compile("<rainbow>(.*?)</rainbow>");
    private static final String TAG_BODY =
        "(?:gradient(?::" + COLOR_STOP + ")*|rainbow|bold|italic|underline|strikethrough|" +
        "obfuscated|reset|#[0-9A-Fa-f]{3,6}|red|green|blue|yellow|aqua|gold|gray|dark_red|" +
        "dark_blue|dark_green|dark_aqua|dark_purple|dark_gray|light_purple|black|white)";

    private static final Pattern TAG_PATTERN = Pattern.compile("</?" + TAG_BODY + ">");

    private static final Pattern WRAP_OPEN = Pattern.compile("<(?:gradient(?::" + COLOR_STOP + ")*|rainbow)>");
    private static final Pattern WRAP_CLOSE = Pattern.compile("</(?:gradient|rainbow)>");

    private static final Pattern RAW_HEX_TAG = Pattern.compile("</?#[0-9A-Fa-f]{3,6}>");

    private record CachedParser(boolean colors, boolean formats, boolean hex, NodeParser parser,
                                java.util.Map<String, String> kinds) {}
    private static volatile CachedParser cachedParser;

    private static CachedParser cached() {
        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        CachedParser c = cachedParser;
        if (c == null || c.colors() != config.enableColors || c.formats() != config.enableFormatting
                || c.hex() != config.enableHexColors) {
            java.util.Map<String, String> kinds = new java.util.HashMap<>();
            for (eu.pb4.placeholders.api.parsers.tag.TextTag tag
                    : allowedTags(config.enableColors, config.enableFormatting, config.enableHexColors)) {
                String kind = tag.type().equals("formatting") ? tag.name() : "color";
                kinds.put(tag.name(), kind);
                for (String alias : tag.aliases()) kinds.put(alias, kind);
            }
            c = new CachedParser(config.enableColors, config.enableFormatting, config.enableHexColors,
                buildParser(config.enableColors, config.enableFormatting, config.enableHexColors),
                java.util.Map.copyOf(kinds));
            cachedParser = c;
        }
        return c;
    }

    private static NodeParser parser() {
        return cached().parser();
    }

    private static List<eu.pb4.placeholders.api.parsers.tag.TextTag> allowedTags(boolean colors, boolean formats, boolean hex) {
        List<eu.pb4.placeholders.api.parsers.tag.TextTag> out = new ArrayList<>();
        for (eu.pb4.placeholders.api.parsers.tag.TextTag tag
                : eu.pb4.placeholders.api.parsers.tag.TagRegistry.SAFE.getTags()) {
            boolean keep = switch (tag.type()) {
                case "color" -> tag.name().equals("color") ? hex : colors;
                case "formatting" -> formats;
                default -> false;
            };
            if (keep) out.add(tag);
        }
        return out;
    }

    static NodeParser buildParser(boolean colors, boolean formats, boolean hex) {
        eu.pb4.placeholders.api.parsers.tag.TagRegistry registry =
            eu.pb4.placeholders.api.parsers.tag.TagRegistry.create();
        for (eu.pb4.placeholders.api.parsers.tag.TextTag tag : allowedTags(colors, formats, hex)) {
            registry.register(tag);
        }
        return NodeParser.builder().legacyAll().customTagRegistry(registry).quickText().build();
    }

    private static final Pattern ANY_TAG = Pattern.compile("<(/?)(#[0-9A-Fa-f]{3,6}|[A-Za-z_]+)((?:[ :][^<>]*)?)>");

    private static String tagKind(String name) {
        if (name.startsWith("#")) return ColorfulAnvilsConfig.get().enableHexColors ? "color" : null;
        return cached().kinds().get(name);
    }

    private static char styleCode(String kind) {
        return switch (kind) {
            case "bold" -> 'l';
            case "italic" -> 'o';
            case "underline" -> 'n';
            case "strikethrough" -> 'm';
            case "obfuscated" -> 'k';
            default -> 0;
        };
    }

    private record OpenTag(String name, String raw, String kind) {}

    private static final class TagState {
        final List<OpenTag> open = new ArrayList<>();
        boolean legacyColorLast;

        String prefix(String carry) {
            StringBuilder tags = new StringBuilder();
            for (OpenTag t : open) tags.append(t.raw());
            return legacyColorLast ? tags + carry : carry + tags;
        }

        String styleCodes() {
            StringBuilder sb = new StringBuilder();
            for (OpenTag t : open) {
                char code = styleCode(t.kind());
                if (code != 0) sb.append('\u00a7').append(code);
            }
            return sb.toString();
        }

        void track(String text) {
            Matcher m = ANY_TAG.matcher(text);
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\u00a7' && i + 1 < text.length()) {
                    char code = Character.toLowerCase(text.charAt(i + 1));
                    if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || code == 'r') {
                        legacyColorLast = true;
                    }
                    i++;
                    continue;
                }
                if (c != '<') continue;
                m.region(i, text.length());
                if (!m.lookingAt()) continue;
                String name = m.group(2);
                i = m.end() - 1;
                if (name.startsWith("#")) { legacyColorLast = true; continue; }
                String kind = tagKind(name);
                if (kind == null || name.equals("reset")) continue;
                if (m.group(1).isEmpty()) {
                    open.add(new OpenTag(name, m.group(), kind));
                    if (kind.equals("color")) legacyColorLast = false;
                } else {
                    for (int k = open.size() - 1; k >= 0; k--) {
                        if (open.get(k).name().equals(name)) { open.remove(k); break; }
                    }
                }
            }
        }
    }

    public static Component format(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        input = input.replace("\r", "").replace("\n", " ").trim();

        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        String converted = ESCAPED_AMPERSAND.matcher(input).replaceAll(ESCAPE_PLACEHOLDER);

        if (config.enableColors || config.enableFormatting) converted = convertAmpersandToSection(converted, config);
        if (config.enableHexColors) {
            converted = expandShortHex(converted);
            converted = convertHexCodes(converted);
        } else {
            converted = RAW_HEX_TAG.matcher(converted).replaceAll("");
        }
        if (!config.enableGradient) converted = converted.replaceAll("</?gradient[^>]*>", "");
        if (!config.enableRainbow) converted = converted.replaceAll("</?rainbow[^>]*>", "");
        converted = converted.replace(ESCAPE_PLACEHOLDER, "&");

        if ((config.enableGradient && GRADIENT_PATTERN.matcher(converted).find())
            || (config.enableRainbow && RAINBOW_PATTERN.matcher(converted).find())) {
            return buildWithGradientAndRainbow(converted);
        }

        try {
            TextNode node = parser().parseNode(converted);
            Component result = node.toComponent();
            return Component.empty().copy().append(result);
        } catch (Exception e) {
            return Component.literal(input);
        }
    }

    private static String expandShortHex(String input) {
        Matcher matcher = SHORT_HEX_CODE.matcher(input);
        StringBuilder buffer = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            String expanded = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
            matcher.appendReplacement(buffer, Matcher.quoteReplacement("&#" + expanded));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private static Component buildWithGradientAndRainbow(String input) {
        MutableComponent result = Component.empty();
        int pos = 0;
        String carry = "";
        TagState tags = new TagState();

        while (pos < input.length()) {
            Matcher gradMatcher = GRADIENT_PATTERN.matcher(input);
            Matcher rainMatcher = RAINBOW_PATTERN.matcher(input);

            int gradStart = gradMatcher.find(pos) ? gradMatcher.start() : Integer.MAX_VALUE;
            int rainStart = rainMatcher.find(pos) ? rainMatcher.start() : Integer.MAX_VALUE;

            int nextTag = Math.min(gradStart, rainStart);

            if (nextTag == Integer.MAX_VALUE) {
                String remaining = input.substring(pos);
                if (!remaining.isEmpty()) appendPlain(result, tags.prefix(carry) + remaining);
                break;
            }

            if (nextTag > pos) {
                String segment = input.substring(pos, nextTag);
                appendPlain(result, tags.prefix(carry) + segment);
                carry = activeCodes(carry + segment);
                tags.track(segment);
            }

            String inherited = carry + tags.styleCodes();
            if (nextTag == gradStart && gradMatcher.start() == gradStart) {
                String colorsStr = gradMatcher.group(1);
                String text = gradMatcher.group(2);
                int[] colors = parseGradientColors(colorsStr);
                result.append(applyGradient(inherited + text, colors));
                pos = gradMatcher.end();
            } else if (nextTag == rainStart && rainMatcher.start() == rainStart) {
                String text = rainMatcher.group(1);
                result.append(applyRainbow(inherited + text));
                pos = rainMatcher.end();
            } else {
                pos++;
            }
        }
        return result;
    }

    private static void appendPlain(MutableComponent result, String text) {
        try {
            result.append(parser().parseNode(text).toComponent());
        } catch (Exception e) {
            result.append(Component.literal(text));
        }
    }

    static String activeCodes(String text) {
        String color = "";
        StringBuilder formats = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                i++;
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                    color = "\u00a7" + code;
                    formats.setLength(0);
                } else if (code == 'r') {
                    color = "";
                    formats.setLength(0);
                } else if (code >= 'k' && code <= 'o') {
                    String f = "\u00a7" + code;
                    if (formats.indexOf(f) < 0) formats.append(f);
                }
            } else if (c == '<') {
                Matcher hex = HEX_TAG.matcher(text);
                hex.region(i, text.length());
                if (hex.lookingAt()) {
                    color = hex.group();
                    i = hex.end() - 1;
                }
            }
        }
        return color + formats;
    }

    static Integer parseColorStop(String part) {
        if (part == null || part.isEmpty()) return null;
        if (part.charAt(0) == '#') {
            String hex = part.substring(1);
            if (hex.length() == 3) {
                hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1)
                    + hex.charAt(2) + hex.charAt(2);
            }
            if (hex.length() != 6) return null;
            try {
                return Integer.parseInt(hex, 16);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return NAMED_COLORS.get(part.toLowerCase(java.util.Locale.ROOT));
    }

    private static int[] parseGradientColors(String colorsStr) {
        String[] parts = colorsStr.split(":");
        List<Integer> colors = new ArrayList<>();
        for (String part : parts) {
            Integer rgb = parseColorStop(part);
            if (rgb != null) colors.add(rgb);
        }
        if (colors.size() == 1) {
            int only = colors.get(0);
            return new int[]{only, only};
        }
        if (colors.isEmpty()) return new int[]{0xFF0000, 0x0000FF};
        return colors.stream().mapToInt(Integer::intValue).toArray();
    }

    private static Component applyGradient(String text, int[] colors) {
        if (text == null) return Component.empty();
        List<StyledChar> chars = parseStyledChars(text);
        if (chars.isEmpty()) return Component.empty();
        MutableComponent result = Component.empty();
        for (int i = 0; i < chars.size(); i++) {
            float ratio = chars.size() == 1 ? 0 : (float) i / (chars.size() - 1);
            int color = interpolateColors(colors, ratio);
            result.append(Component.literal(chars.get(i).c())
                .setStyle(styleFor(color, chars.get(i))));
        }
        return result;
    }

    private static List<StyledChar> parseStyledChars(String text) {
        List<StyledChar> out = new ArrayList<>();
        boolean bold = false, italic = false, underline = false, strike = false, obf = false;
        Matcher tag = ANY_TAG.matcher(text);
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '<') {
                tag.region(i, text.length());
                if (tag.lookingAt()) {
                    String kind = tagKind(tag.group(2));
                    boolean known = kind != null || TAG_PATTERN.matcher(tag.group()).matches();
                    if (known) {
                        boolean on = tag.group(1).isEmpty();
                        if (kind == null) kind = "";
                        switch (kind) {
                            case "bold" -> bold = on;
                            case "italic" -> italic = on;
                            case "underline" -> underline = on;
                            case "strikethrough" -> strike = on;
                            case "obfuscated" -> obf = on;
                            default -> { }
                        }
                        i = tag.end();
                        continue;
                    }
                }
            }
            if (c == '\u00a7' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                i += 2;
                switch (code) {
                    case 'l': bold = true; break;
                    case 'o': italic = true; break;
                    case 'n': underline = true; break;
                    case 'm': strike = true; break;
                    case 'k': obf = true; break;
                    case 'r': bold = italic = underline = strike = obf = false; break;
                    default: break;
                }
                continue;
            }
            int cp = text.codePointAt(i);
            int len = Character.charCount(cp);
            out.add(new StyledChar(text.substring(i, i + len), bold, italic, underline, strike, obf));
            i += len;
        }
        return out;
    }

    private static Style styleFor(int color, StyledChar sc) {
        Style s = Style.EMPTY.withColor(TextColor.fromRgb(color));
        if (sc.bold()) s = s.withBold(true);
        if (sc.italic()) s = s.withItalic(true);
        if (sc.underline()) s = s.withUnderlined(true);
        if (sc.strike()) s = s.withStrikethrough(true);
        if (sc.obf()) s = s.withObfuscated(true);
        return s;
    }

    private record StyledChar(String c, boolean bold, boolean italic, boolean underline, boolean strike, boolean obf) {}

    private static int interpolateColors(int[] colors, float ratio) {
        if (colors.length == 2) return lerpColor(colors[0], colors[1], ratio);
        float segment = ratio * (colors.length - 1);
        int idx = Math.min((int) segment, colors.length - 2);
        float localRatio = segment - idx;
        return lerpColor(colors[idx], colors[idx + 1], localRatio);
    }

    private static int lerpColor(int c1, int c2, float ratio) {
        int r = (int) (((c1 >> 16) & 0xFF) + ratio * (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)));
        int g = (int) (((c1 >> 8) & 0xFF) + ratio * (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)));
        int b = (int) ((c1 & 0xFF) + ratio * ((c2 & 0xFF) - (c1 & 0xFF)));
        return (r << 16) | (g << 8) | b;
    }

    private static Component applyRainbow(String text) {
        if (text == null) return Component.empty();
        List<StyledChar> chars = parseStyledChars(text);
        if (chars.isEmpty()) return Component.empty();
        MutableComponent result = Component.empty();
        for (int i = 0; i < chars.size(); i++) {
            float hue = (float) i / chars.size();
            int color = java.awt.Color.HSBtoRGB(hue, 1.0f, 1.0f) & 0xFFFFFF;
            result.append(Component.literal(chars.get(i).c())
                .setStyle(styleFor(color, chars.get(i))));
        }
        return result;
    }

    public static boolean isBlank(Component text) {
        return text == null || LEGACY_CODE.matcher(text.getString()).replaceAll("").isBlank();
    }

    private static final Pattern LEGACY_CODE = Pattern.compile("\u00a7.?");

    public static LoreResult parseLore(String input) {
        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        String sep = config.loreSeparator;
        if (input == null || sep == null || sep.isEmpty() || !input.contains(sep)) {
            return new LoreResult(input, List.of());
        }
        List<String> parts = splitOutsideWrapTags(input, sep);
        String name = parts.get(0);
        List<Component> loreLines = new ArrayList<>();
        int limit = Math.max(0, config.maxLoreLines);
        for (int i = 1; i < parts.size() && loreLines.size() < limit; i++) {
            String line = parts.get(i).trim();
            if (line.isEmpty()) continue;
            Component formatted = format(line);
            if (!isBlank(formatted)) loreLines.add(asLoreLine(formatted));
        }
        return new LoreResult(name, loreLines);
    }

    public static String extractName(String input) {
        String sep = ColorfulAnvilsConfig.get().loreSeparator;
        if (input == null || sep == null || sep.isEmpty() || !input.contains(sep)) return input;
        return splitOutsideWrapTags(input, sep).get(0);
    }

    private static List<String> splitOutsideWrapTags(String input, String sep) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        Matcher open = WRAP_OPEN.matcher(input);
        Matcher close = WRAP_CLOSE.matcher(input);
        String escaped = sep + sep;
        int depth = 0, i = 0;

        while (i < input.length()) {
            if (input.charAt(i) == '<') {
                open.region(i, input.length());
                if (open.lookingAt()) {
                    depth++;
                    current.append(input, i, open.end());
                    i = open.end();
                    continue;
                }
                close.region(i, input.length());
                if (close.lookingAt()) {
                    if (depth > 0) depth--;
                    current.append(input, i, close.end());
                    i = close.end();
                    continue;
                }
            }
            if (input.startsWith(escaped, i)) {
                current.append(sep);
                i += escaped.length();
                continue;
            }
            if (depth == 0 && input.startsWith(sep, i)) {
                parts.add(current.toString());
                current.setLength(0);
                i += sep.length();
                continue;
            }
            current.append(input.charAt(i));
            i++;
        }
        parts.add(current.toString());
        return parts;
    }

    public static Component formatName(String input) {
        Component base = format(input);
        if (!ColorfulAnvilsConfig.get().stripNameItalic) return base;
        return Component.empty()
            .setStyle(Style.EMPTY.withItalic(false))
            .append(base);
    }

    public static Component formatLoreLine(String input) {
        return asLoreLine(format(input));
    }

    private static Component asLoreLine(Component line) {
        return Component.empty()
            .setStyle(Style.EMPTY.withItalic(false))
            .append(line);
    }

    private static String convertAmpersandToSection(String input, ColorfulAnvilsConfig config) {
        Matcher matcher = AMPERSAND_CODE.matcher(input);
        StringBuilder buffer = new StringBuilder();
        while (matcher.find()) {
            char code = matcher.group(1).toLowerCase().charAt(0);
            boolean isColor = (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f');
            boolean isFormat = code == 'k' || code == 'l' || code == 'm' || code == 'n' || code == 'o' || code == 'r';
            if ((isColor && config.enableColors) || (isFormat && config.enableFormatting))
                matcher.appendReplacement(buffer, Matcher.quoteReplacement("§" + matcher.group(1).toLowerCase()));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private static String convertHexCodes(String input) {
        Matcher hexMatcher = HEX_CODE.matcher(input);
        StringBuilder hexBuffer = new StringBuilder();
        while (hexMatcher.find())
            hexMatcher.appendReplacement(hexBuffer, Matcher.quoteReplacement("<#" + hexMatcher.group(1) + ">"));
        hexMatcher.appendTail(hexBuffer);
        return hexBuffer.toString();
    }

    public static boolean hasFormatting(String input) {
        if (input == null) return false;
        if (input.contains("&&")) return true;
        String cleaned = ESCAPED_AMPERSAND.matcher(input).replaceAll("");
        if (AMPERSAND_CODE.matcher(cleaned).find()) return true;
        if (HEX_CODE.matcher(cleaned).find()) return true;
        if (SHORT_HEX_CODE.matcher(cleaned).find()) return true;
        if (cleaned.contains("§")) return true;
        if (TAG_PATTERN.matcher(cleaned).find()) return true;
        Matcher m = ANY_TAG.matcher(cleaned);
        while (m.find()) {
            if (tagKind(m.group(2)) != null) return true;
        }
        return false;
    }

    public record LoreResult(String name, List<Component> loreLines) {
        public boolean hasLore() { return !loreLines.isEmpty(); }
    }
}
