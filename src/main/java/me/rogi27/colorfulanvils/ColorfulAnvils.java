package me.rogi27.colorfulanvils;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class ColorfulAnvils implements ModInitializer {
    public static final String MOD_ID = "colorfulanvils";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final PermissionCheck EVERYONE = CommandPermissionLevels.LEVEL_ALL;
    private static final PermissionCheck OPS = CommandPermissionLevels.LEVEL_GAMEMASTERS;

    private record Sub(String name, String usage, PermissionCheck level, String help) {
        String node() { return "colorfulanvils.command." + name; }
    }

    private static final List<Sub> SUBS = List.of(
        new Sub("colors", "colors", EVERYONE, "show every color and format code"),
        new Sub("preview", "preview <text>", EVERYONE, "preview formatted text in chat"),
        new Sub("clear", "clear", EVERYONE, "clear name and lore from held item"),
        new Sub("removelore", "removelore [line]", EVERYONE, "remove the last lore line, or one by number"),
        new Sub("apply", "apply <text>", OPS, "format held item (supports name|lore)"),
        new Sub("addlore", "addlore <text>", OPS, "add one lore line to held item"),
        new Sub("setlore", "setlore <line> <text>", OPS, "replace one lore line by number"),
        new Sub("reload", "reload", OPS, "reload the config file")
    );

    private static Sub sub(String name) {
        for (Sub s : SUBS) if (s.name().equals(name)) return s;
        throw new IllegalArgumentException(name);
    }

    private static final PermissionProviderCheck<CommandSourceStack> OPEN = Commands.hasPermission(EVERYONE);

    static boolean hasPermission(CommandSourceStack src, String node, PermissionCheck fallback) {
        return PermissionCheckEvent.EVENT.invoker().onPermissionCheck(src, node)
            .orElseGet(() -> fallback.check(src.permissions()));
    }

    private static Command<CommandSourceStack> guard(String name, Command<CommandSourceStack> body) {
        Sub s = sub(name);
        return ctx -> {
            if (!hasPermission(ctx.getSource(), s.node(), s.level())) {
                ctx.getSource().sendFailure(Component.literal("§cYou don't have permission to use this command."));
                return 0;
            }
            return body.run(ctx);
        };
    }

    @Override
    public void onInitialize() {
        ColorfulAnvilsConfig.load();
        registerCommands();
        LOGGER.info("Colorful Anvils loaded");
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("colorfulanvils")
                .requires(OPEN)
                .executes(ctx -> {
                    sendHelp(ctx.getSource());
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("help")
                    .requires(OPEN)
                    .executes(ctx -> {
                        sendHelp(ctx.getSource());
                        return Command.SINGLE_SUCCESS;
                    }))
                .then(Commands.literal("colors")
                    .requires(OPEN)
                    .executes(guard("colors", ctx -> {
                        sendColors(ctx.getSource());
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("reload")
                    .requires(OPEN)
                    .executes(guard("reload", ctx -> {
                        if (!ColorfulAnvilsConfig.reload()) {
                            ctx.getSource().sendFailure(Component.literal(
                                "§cConfig file has a mistake, so nothing changed. Check the server log for the line."));
                            return 0;
                        }
                        ctx.getSource().sendSuccess(() -> Component.literal("§aColorful Anvils config reloaded"), true);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("clear")
                    .requires(OPEN)
                    .executes(guard("clear", ctx -> {
                        ItemStack held = heldItem(ctx, "clear its formatting");
                        if (held == null) return 0;
                        held.remove(DataComponents.CUSTOM_NAME);
                        held.remove(DataComponents.LORE);
                        ctx.getSource().sendSuccess(() -> Component.literal("§aCleared custom name and lore from held item."), false);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("preview")
                    .requires(OPEN)
                    .then(Commands.argument("text", StringArgument.greedyString())
                        .executes(guard("preview", ctx -> preview(ctx, StringArgument.getString(ctx, "text"))))))
                .then(Commands.literal("apply")
                    .requires(OPEN)
                    .then(Commands.argument("text", StringArgument.greedyString())
                        .executes(guard("apply", ctx -> apply(ctx, StringArgument.getString(ctx, "text"))))))
                .then(Commands.literal("addlore")
                    .requires(OPEN)
                    .then(Commands.argument("text", StringArgument.greedyString())
                        .executes(guard("addlore", ctx -> addLore(ctx, StringArgument.getString(ctx, "text"))))))
                .then(Commands.literal("setlore")
                    .requires(OPEN)
                    .then(Commands.argument("line", IntegerArgument.integer(1))
                        .then(Commands.argument("text", StringArgument.greedyString())
                            .executes(guard("setlore", ctx -> setLore(ctx,
                                IntegerArgument.getInteger(ctx, "line"),
                                StringArgument.getString(ctx, "text")))))))
                .then(Commands.literal("removelore")
                    .requires(OPEN)
                    .executes(guard("removelore", ctx -> removeLore(ctx, -1)))
                    .then(Commands.argument("line", IntegerArgument.integer(1))
                        .executes(guard("removelore", ctx -> removeLore(ctx, IntegerArgument.getInteger(ctx, "line"))))))
            );
        });
    }

    private static int preview(CommandContext<CommandSourceStack> ctx, String text) {
        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        boolean loreAllowed = config.enableLore;

        if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
            if (!PermissionHelper.canUseFormatting(player)) {
                final String raw = text;
                ctx.getSource().sendSuccess(() -> Component.literal("§7Preview: §r").append(Component.literal(raw)), false);
                ctx.getSource().sendSuccess(() -> Component.literal("§8   (you can't use formatting, so codes stay as text)"), false);
                return Command.SINGLE_SUCCESS;
            }
            text = PermissionHelper.stripDisallowedTags(player, text);
            loreAllowed = loreAllowed && PermissionHelper.canUseLore(player);
        }

        TextFormatter.LoreResult result = loreAllowed
            ? TextFormatter.parseLore(text)
            : new TextFormatter.LoreResult(config.enableLore ? TextFormatter.extractName(text) : text, List.of());
        Component name = TextFormatter.formatName(result.name());
        ctx.getSource().sendSuccess(() -> Component.literal("§7Preview: ").append(name), false);
        for (Component line : result.loreLines()) {
            ctx.getSource().sendSuccess(() -> Component.literal("§8   » ").append(line), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int apply(CommandContext<CommandSourceStack> ctx, String text) {
        ServerPlayer player = player(ctx);
        if (player == null) return 0;
        ItemStack held = heldItem(ctx, "apply formatting");
        if (held == null) return 0;
        if (!PermissionHelper.canUseFormatting(player)) {
            ctx.getSource().sendFailure(Component.literal("§cYou don't have permission to use formatting."));
            return 0;
        }

        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        String sep = config.loreSeparator;
        text = PermissionHelper.stripDisallowedTags(player, text);

        boolean wantsLore = config.enableLore && sep != null && !sep.isEmpty() && text.contains(sep);
        if (wantsLore && !PermissionHelper.canUseLore(player)) {
            setName(held, TextFormatter.formatName(TextFormatter.extractName(text)));
        } else if (wantsLore) {
            TextFormatter.LoreResult result = TextFormatter.parseLore(text);
            setName(held, TextFormatter.formatName(result.name()));
            if (result.hasLore()) {
                held.set(DataComponents.LORE, new ItemLore(result.loreLines()));
            }
        } else {
            setName(held, TextFormatter.formatName(text));
        }

        ctx.getSource().sendSuccess(() -> Component.literal("§aApplied formatting to held item."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int addLore(CommandContext<CommandSourceStack> ctx, String text) {
        LoreEdit edit = startLoreEdit(ctx, "add lore", true);
        if (edit == null) return 0;
        int max = ColorfulAnvilsConfig.get().maxLoreLines;
        if (edit.lines().size() >= max) {
            ctx.getSource().sendFailure(Component.literal("§cThis item already has the maximum of " + max + " lore lines."));
            return 0;
        }
        Component line = loreLine(ctx, edit.player(), text);
        if (line == null) return 0;
        edit.lines().add(line);
        edit.save();
        ctx.getSource().sendSuccess(() -> Component.literal("§aAdded lore line to held item."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int setLore(CommandContext<CommandSourceStack> ctx, int lineNumber, String text) {
        LoreEdit edit = startLoreEdit(ctx, "edit its lore", true);
        if (edit == null) return 0;
        if (!edit.checkLine(ctx, lineNumber)) return 0;
        Component line = loreLine(ctx, edit.player(), text);
        if (line == null) return 0;
        edit.lines().set(lineNumber - 1, line);
        edit.save();
        ctx.getSource().sendSuccess(() -> Component.literal("§aReplaced lore line " + lineNumber + "."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int removeLore(CommandContext<CommandSourceStack> ctx, int lineNumber) {
        LoreEdit edit = startLoreEdit(ctx, "remove lore", false);
        if (edit == null) return 0;
        int index = lineNumber == -1 ? edit.lines().size() : lineNumber;
        if (!edit.checkLine(ctx, index)) return 0;
        edit.lines().remove(index - 1);
        edit.save();
        int left = edit.lines().size();
        ctx.getSource().sendSuccess(() -> Component.literal("§aRemoved lore line " + index + ". "
            + (left == 0 ? "No lore left." : left + (left == 1 ? " line" : " lines") + " left.")), false);
        return Command.SINGLE_SUCCESS;
    }

    private static ServerPlayer player(CommandContext<CommandSourceStack> ctx) {
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) return player;
        ctx.getSource().sendFailure(Component.literal("§cThis command can only be used by players."));
        return null;
    }

    private static ItemStack heldItem(CommandContext<CommandSourceStack> ctx, String action) {
        ServerPlayer player = player(ctx);
        if (player == null) return null;
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (held.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("§cYou must hold an item to " + action + "."));
            return null;
        }
        return held;
    }

    private record LoreEdit(ServerPlayer player, ItemStack stack, List<Component> lines) {
        boolean checkLine(CommandContext<CommandSourceStack> ctx, int lineNumber) {
            if (lines.isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("§cThis item has no lore."));
                return false;
            }
            if (lineNumber < 1 || lineNumber > lines.size()) {
                ctx.getSource().sendFailure(Component.literal("§cThis item only has " + lines.size()
                    + (lines.size() == 1 ? " lore line." : " lore lines.")));
                return false;
            }
            return true;
        }

        void save() {
            if (lines.isEmpty()) stack.remove(DataComponents.LORE);
            else stack.set(DataComponents.LORE, new ItemLore(List.copyOf(lines)));
        }
    }

    private static LoreEdit startLoreEdit(CommandContext<CommandSourceStack> ctx, String action, boolean adding) {
        ServerPlayer player = player(ctx);
        if (player == null) return null;
        ItemStack held = heldItem(ctx, action);
        if (held == null) return null;
        if (adding) {
            if (!PermissionHelper.canUseLore(player)) {
                ctx.getSource().sendFailure(Component.literal("§cYou don't have permission to use lore."));
                return null;
            }
            if (!ColorfulAnvilsConfig.get().enableLore) {
                ctx.getSource().sendFailure(Component.literal("§cLore is disabled on this server."));
                return null;
            }
        }
        List<Component> lines = new ArrayList<>(held.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        return new LoreEdit(player, held, lines);
    }

    private static Component loreLine(CommandContext<CommandSourceStack> ctx, ServerPlayer player, String text) {
        if (!PermissionHelper.canUseFormatting(player)) {
            ctx.getSource().sendFailure(Component.literal("§cYou don't have permission to use formatting."));
            return null;
        }
        Component line = TextFormatter.formatLoreLine(PermissionHelper.stripDisallowedTags(player, text));
        if (TextFormatter.isBlank(line)) {
            ctx.getSource().sendFailure(Component.literal("§cThat lore line has no visible text."));
            return null;
        }
        return line;
    }

    private static void setName(ItemStack stack, Component name) {
        if (TextFormatter.isBlank(name)) {
            stack.remove(DataComponents.CUSTOM_NAME);
        } else {
            stack.set(DataComponents.CUSTOM_NAME, name);
        }
    }

    private static final String[][] COLOR_CODES = {
        {"0", "black"},     {"1", "dark_blue"},    {"2", "dark_green"},  {"3", "dark_aqua"},
        {"4", "dark_red"},  {"5", "dark_purple"},  {"6", "gold"},        {"7", "gray"},
        {"8", "dark_gray"}, {"9", "blue"},         {"a", "green"},       {"b", "aqua"},
        {"c", "red"},       {"d", "light_purple"}, {"e", "yellow"},      {"f", "white"}
    };

    private static final String[][] FORMAT_CODES = {
        {"l", "bold"}, {"o", "italic"}, {"n", "underline"},
        {"m", "strike"}, {"r", "reset"}, {"k", "magic"}
    };

    private static final String CHART_RULE = "§8§m" + " ".repeat(50);

    private static final int COLOR_COLUMNS = 2;

    private static void sendColors(CommandSourceStack src) {
        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();

        src.sendSuccess(() -> Component.literal(CHART_RULE), false);
        src.sendSuccess(() -> Component.literal("§6§lColorful Anvils §8» §7formatting reference"), false);

        if (config.enableColors) {
            src.sendSuccess(() -> Component.literal("§e§lCOLORS §r§8» put the code before your text"), false);
            for (String line : buildColorRows()) {
                src.sendSuccess(() -> Component.literal(line), false);
            }
        }

        if (config.enableFormatting) {
            src.sendSuccess(() -> Component.literal("§e§lSTYLES"), false);
            for (String line : buildFormatRows()) {
                src.sendSuccess(() -> Component.literal(line), false);
            }
        }

        boolean anyTag = config.enableHexColors || config.enableRainbow || config.enableGradient;
        if (anyTag) {
            src.sendSuccess(() -> Component.literal("§e§lHEX §r§8& §e§lTAGS §r§8» gradient takes names or hex"), false);
        }

        if (config.enableHexColors) {
            src.sendSuccess(() -> Component.literal("§8 » §f&#RRGGBB §8or §f&#RGB §8» ")
                .append(TextFormatter.format("&#ff8800like this")), false);
        }

        if (config.enableRainbow) {
            src.sendSuccess(() -> Component.literal("§8 » §f<rainbow>text</rainbow> §8» ")
                .append(TextFormatter.format("<rainbow>like this</rainbow>")), false);
        }

        if (config.enableGradient) {
            src.sendSuccess(() -> Component.literal("§8 » §f<gradient:red:#0f0>text</gradient> §8» ")
                .append(TextFormatter.format("<gradient:red:#0f0>like this</gradient>")), false);
        }

        if (config.enableLore) {
            String sep = config.loreSeparator;
            src.sendSuccess(() -> Component.literal("§e§lLORE §r§8» max " + config.maxLoreLines
                + " lines · §7&&§8 or §7" + sep + sep + "§8 types it literally"), false);
            src.sendSuccess(() -> Component.literal("§8 » §fName§e" + sep + "§fFirst line§e" + sep + "§fSecond line"), false);
        }
    }

    private static List<String> buildColorRows() {
        int cols = COLOR_COLUMNS;
        int[] width = new int[cols];
        for (int i = 0; i < COLOR_CODES.length; i++) {
            int c = i % cols;
            width[c] = Math.max(width[c], COLOR_CODES[i][1].length());
        }

        List<String> rows = new ArrayList<>();
        for (int i = 0; i < COLOR_CODES.length; i += cols) {
            StringBuilder row = new StringBuilder("§8 ");
            for (int c = 0; c < cols && i + c < COLOR_CODES.length; c++) {
                String code = COLOR_CODES[i + c][0];
                String name = COLOR_CODES[i + c][1];
                row.append("§").append(code).append('\u2588')
                   .append(" §f&").append(code)
                   .append(" §7").append(name);
                if (c < cols - 1 && i + c + 1 < COLOR_CODES.length) {
                    row.append(" ".repeat(width[c] - name.length() + 2));
                }
            }
            rows.add(row.toString());
        }
        return rows;
    }

    private static List<String> buildFormatRows() {
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < FORMAT_CODES.length; i += 3) {
            StringBuilder row = new StringBuilder("§8 ");
            for (int c = 0; c < 3 && i + c < FORMAT_CODES.length; c++) {
                if (c > 0) row.append("   ");
                String code = FORMAT_CODES[i + c][0];
                row.append("§f&").append(code)
                   .append(" §7§").append(code).append(FORMAT_CODES[i + c][1]).append("§r");
            }
            rows.add(row.toString());
        }
        return rows;
    }

    private static void sendHelp(CommandSourceStack src) {
        src.sendSuccess(() -> Component.literal("§6Colorful Anvils §7commands:"), false);
        for (Sub s : SUBS) {
            if (!hasPermission(src, s.node(), s.level())) continue;
            src.sendSuccess(() -> Component.literal("§e/colorfulanvils " + s.usage() + " §7- " + s.help()), false);
        }
    }
}
