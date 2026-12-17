package dev.lpsmods.common.client;

import com.mojang.math.Axis;
import dev.lpsmods.common.data.GuideContent;
import dev.lpsmods.common.data.GuidePage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Measured content in unscrolled coordinates. Only draw blocks intersecting the viewport. */
final class GuideLayout {
    private interface Draw { void draw(GuiGraphics g, int y, int mx, int my); }
    private record Block(int top, int height, Draw draw) {}
    private final List<Block> blocks = new ArrayList<>();
    private final Font font;
    private final int left, width;
    private static final int INFOBOX_GAP = 12;
    private static final int MIN_TEXT_WIDTH = 128;
    private int infoboxBottom, besideWidth;
    private Style hover;
    private int lastX, lastY, lastScroll;
    private ItemStack hoveredItem = ItemStack.EMPTY;
    private GuideContent.Item preview;
    private final java.util.Map<GuideContent.Item, Float> angles;

    GuideLayout(Font font, int left, int width, java.util.Map<GuideContent.Item, Float> angles) {
        this.font = font;
        this.left = left;
        this.width = width;
        this.angles = angles;
    }

    static LivingEntity previewEntity(ResourceLocation id) {
        var client = Minecraft.getInstance();
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (client.level == null || type == null) return null;
        var entity = type == EntityType.PLAYER ? client.player : type.create(client.level);
        return entity instanceof LivingEntity living ? living : null;
    }

    static void drawEntity(GuiGraphics g, LivingEntity living, int x, int y, int size, int mx, int my) {
        float extent = Math.max(living.getBbHeight(), living.getBbWidth());
        int scale = Math.max(1, (int) (size * 0.85F / extent));
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, y, x + size, y + size, scale, 0.0F, mx, my, living);
    }

    static ItemStack stack(ResourceLocation id) {
        return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    record ButtonRow(int offset, int width, int count) {}

    static ButtonRow buttonRow(GuidePage.ButtonLayout settings, int available, int remaining, int iconSpace) {
        int gap = 4;
        int minWidth = Math.min(settings.width(), 96) + iconSpace;
        int capacity = Math.max(1, (available + gap) / (minWidth + gap));
        int columns = Math.min(settings.columns(), capacity);
        int cell = Math.min(settings.width() + iconSpace, (available + gap) / columns - gap);
        int count = Math.min(columns, remaining);
        int width = count * (cell + gap) - gap;
        return new ButtonRow(settings.alignment().offset(available - width), width, count);
    }

    int available(int y) {
        return y < infoboxBottom ? besideWidth : width;
    }

    int clearInfobox(int y) {
        return Math.max(y, infoboxBottom);
    }

    void divider(int y) {
        int width = available(y);
        blocks.add(new Block(y, 1, (g, top, mx, my) -> g.fill(left, top, left + width, top + 1, 0x99FFFFFF)));
    }

    int text(FormattedText text, int x, int y, int available, int scale, GuideContent.Alignment align) {
        return lines(font.split(text, Math.max(1, available / scale)), x, y, available, scale, align);
    }

    private int lines(List<FormattedCharSequence> lines, int x, int y, int available,
                      int scale, GuideContent.Alignment align) {
        for (var line : lines) {
            int w = font.width(line) * scale;
            int dx = x + align.offset(available - w);
            blocks.add(new Block(y, (font.lineHeight + 1) * scale, (g, top, mx, my) -> {
                g.pose().pushPose();
                g.pose().translate(dx, top, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, line, 0, 0, 0xFFFFFFFF, true);
                g.pose().popPose();
                if (mx >= dx && mx < dx + w && my >= top && my < top + font.lineHeight * scale) {
                    hover = font.getSplitter().componentStyleAtWidth(line, (mx - dx) / scale);
                }
            }));
            y += font.lineHeight * scale + 3;
        }
        return y;
    }

    private int paragraph(Component text, int y, int scale, GuideContent.Alignment align) {
        if (y >= infoboxBottom) return text(text, left, y, width, scale, align);
        int step = font.lineHeight * scale + 3;
        int count = Math.ceilDiv(infoboxBottom - y, step);
        var wrapped = font.getSplitter().splitLines(text, besideWidth / scale, Style.EMPTY);
        int narrow = Math.min(count, wrapped.size());
        var first = wrapped.subList(0, narrow);
        y = lines(Language.getInstance().getVisualOrder(first), left, y, besideWidth, scale, align);
        if (narrow == wrapped.size()) return y;

        // The splitter omits a breaking space or newline, but keeps hard-wrapped words intact.
        String source = text.getString();
        int offset = 0;
        for (var line : first) {
            offset += line.getString().length();
            if (offset < source.length() && (source.charAt(offset) == ' ' || source.charAt(offset) == '\n')) offset++;
        }
        var remainder = new ArrayList<FormattedText>();
        int skip = offset;
        for (var part : text.toFlatList()) {
            String value = part.getString();
            if (skip < value.length()) remainder.add(FormattedText.of(value.substring(skip), part.getStyle()));
            skip = Math.max(0, skip - value.length());
        }
        return text(FormattedText.composite(remainder), left, y, width, scale, align);
    }

    int infobox(GuideContent.Infobox box, Component title, Optional<GuideScreen.IconRenderer> preview, int size, int y) {
        int w = Math.min(width, box.width());
        int x = left + box.alignment().offset(width - w);
        int split = x + w * 2 / 5;
        int border = 0xFF90979E;
        int first = blocks.size();
        int start = y;
        y = text(title.copy().withStyle(ChatFormatting.BOLD), x + 5, y + 5, w - 10, 1, GuideContent.Alignment.CENTER) + 2;
        if (preview.isPresent()) {
            blocks.add(new Block(y, size + 9, (g, top, mx, my) -> {
                g.fill(x, top, x + w, top + 1, border);
                preview.get().draw(g, x + (w - size) / 2, top + 5);
            }));
            y += size + 9;
        }
        for (var row : box.rows()) {
            int rowStart = y;
            int index = blocks.size();
            int label = text(row.label().copy().withStyle(ChatFormatting.BOLD), x + 5, y + 5,
                    split - x - 9, 1, GuideContent.Alignment.LEFT);
            int value = text(row.value(), split + 5, y + 5, x + w - split - 9, 1, GuideContent.Alignment.LEFT);
            y = Math.max(label, value) + 2;
            int height = y - rowStart;
            blocks.add(index, new Block(rowStart, height, (g, top, mx, my) -> {
                g.fill(x + 1, top, split, top + height, 0x20FFFFFF);
                g.fill(x, top, x + w, top + 1, border);
                g.fill(split, top, split + 1, top + height, border);
            }));
        }
        int height = y - start + 1;
        blocks.add(first, new Block(start, height, (g, top, mx, my) -> {
            g.fill(x, top, x + w, top + height, 0xCC10151A);
            g.renderOutline(x, top, w, height, border);
        }));
        if (box.alignment() == GuideContent.Alignment.RIGHT && width - w - INFOBOX_GAP >= MIN_TEXT_WIDTH) {
            besideWidth = width - w - INFOBOX_GAP;
            infoboxBottom = y + 6;
            return start;
        }
        return y + 6;
    }

    int add(GuideContent block, int y) {
        int width = available(y);
        switch (block) {
            case GuideContent.Text t -> {
                var text = t.kind() == GuideContent.Kind.HEADING ? t.text().copy().withStyle(ChatFormatting.BOLD) : t.text();
                return paragraph(text, y, t.scale(), t.alignment()) + 3;
            }
            case GuideContent.Spacer spacer -> {
                return y + spacer.height();
            }
            case GuideContent.Divider ignored -> {
                divider(y + 2);
                return y + 7;
            }
            case GuideContent.Table table -> {
                int cols = table.rows().stream().mapToInt(List::size).max().orElse(1);
                for (var row : table.rows()) {
                    int cell = Math.max(1, available(y) / cols);
                    int next = y;
                    for (int i = 0; i < row.size(); i++) {
                        next = Math.max(next, text(row.get(i), left + i * cell + 2, y, cell - 4, 1, GuideContent.Alignment.LEFT));
                    }
                    divider(next);
                    y = next + 4;
                }
                return y;
            }
            case GuideContent.Image image -> {
                int w = Math.min(image.width(), width);
                int h = Math.max(1, image.height() * w / image.width());
                int x = left + image.alignment().offset(width - w);
                blocks.add(new Block(y, h, (g, top, mx, my) -> {
                    com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                    g.blit(image.texture(), x, top, 0, 0, w, h, w, h);
                    com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                }));
                return y + h + 5;
            }
            case GuideContent.Entity entry -> {
                var living = previewEntity(entry.entity());
                if (living == null) return missing(entry.entity(), y);
                int size = Math.min(width, entry.size());
                int x = left + entry.alignment().offset(width - size);
                blocks.add(new Block(y, size, (g, top, mx, my) -> drawEntity(g, living, x, top, size, mx, my)));
                return y + size + 5;
            }
            case GuideContent.Item item -> {
                var stack = stack(item.item());
                if (stack.isEmpty()) return missing(item.item(), y);
                int size = Math.min(width, item.size());
                int x = left + item.alignment().offset(width - size);
                boolean rotate = item.kind() == GuideContent.Kind.PREVIEW;
                blocks.add(new Block(y, size, (g, top, mx, my) -> {
                    g.pose().pushPose();
                    g.pose().translate(x + size / 2f, top + size / 2f, 0);
                    float factor = size / (rotate ? 22f : 16f);
                    g.pose().scale(factor, factor, 1);
                    if (rotate) {
                        // GuiGraphics renders item models at z=150. Rotate about the model's center.
                        g.pose().translate(0, 0, 150);
                        g.pose().scale(1, 1, factor);
                        g.pose().mulPose(Axis.YP.rotationDegrees(angles.getOrDefault(item, 0f)));
                        g.pose().translate(0, 0, -150);
                    }
                    g.renderItem(stack, -8, -8);
                    g.pose().popPose();
                    if (inside(x, top, size, mx, my)) {
                        hoveredItem = stack;
                        if (rotate) preview = item;
                    }
                }));
                return y + size + 5;
            }
            case GuideContent.Recipe r -> {
                var client = Minecraft.getInstance();
                var holder = client.level.getRecipeManager().byKey(r.recipe());
                if (holder.isEmpty()) return missing(r.recipe(), y);
                var recipe = holder.get().value();
                var result = recipe.getResultItem(client.level.registryAccess());
                var ingredients = recipe.getIngredients();
                int cols = recipe instanceof ShapedRecipe shaped ? Math.max(1, shaped.getWidth()) : 3;
                int rows = Math.max(1, (ingredients.size() + cols - 1) / cols);
                int x = left + (width - 100) / 2;
                int h = rows * 18;
                blocks.add(new Block(y, h, (g, top, mx, my) -> {
                    for (int i = 0; i < ingredients.size(); i++) {
                        var choices = ingredients.get(i).getItems();
                        var input = choices.length == 0 ? ItemStack.EMPTY : choices[(int) ((net.minecraft.Util.getMillis() / 1000) % choices.length)];
                        slot(g, input, x + i % cols * 18, top + i / cols * 18, mx, my);
                    }
                    g.drawString(font, "→", x + 61, top + h / 2 - 4, 0xFFFFFFFF);
                    slot(g, result, x + 82, top + h / 2 - 9, mx, my);
                }));
                return y + h + 6;
            }
            default -> throw new IllegalArgumentException("Interactive block requires GuideScreen");
        }
    }

    private int missing(ResourceLocation id, int y) {
        return text(Component.literal("? " + id).withStyle(ChatFormatting.RED), left, y, available(y), 1, GuideContent.Alignment.LEFT);
    }

    private static boolean inside(int x, int y, int size, int mx, int my) {
        return mx >= x && mx < x + size && my >= y && my < y + size;
    }

    private void slot(GuiGraphics g, ItemStack stack, int x, int y, int mx, int my) {
        g.fill(x, y, x + 17, y + 17, 0x88000000);
        if (stack.isEmpty()) return;
        g.renderItem(stack, x + 1, y + 1);
        g.renderItemDecorations(font, stack, x + 1, y + 1);
        if (inside(x, y, 18, mx, my)) hoveredItem = stack;
    }

    void draw(GuiGraphics g, int start, int end, int scroll, int mx, int my) {
        lastX = mx;
        lastY = my;
        lastScroll = scroll;
        hover = null;
        hoveredItem = ItemStack.EMPTY;
        preview = null;
        if (my < start || my >= end) mx = Integer.MIN_VALUE;
        for (var block : blocks) {
            int top = block.top - scroll;
            if (top < end && top + block.height > start) block.draw.draw(g, top, mx, my);
        }
    }

    void tooltip(GuiGraphics g, int mx, int my) {
        if (hover != null) g.renderComponentHoverEffect(font, hover, mx, my);
        if (!hoveredItem.isEmpty()) g.renderTooltip(font, hoveredItem, mx, my);
    }

    boolean hit(double x, double y, int scroll) {
        return (int) x == lastX && (int) y == lastY && scroll == lastScroll;
    }

    Style style() { return hover; }
    GuideContent.Item preview() { return preview; }
    boolean recipes() { return !hoveredItem.isEmpty() && RecipeViewers.open(hoveredItem); }
}
