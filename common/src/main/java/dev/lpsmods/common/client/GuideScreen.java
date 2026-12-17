package dev.lpsmods.common.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.GuideButton;
import dev.lpsmods.common.data.GuideCondition;
import dev.lpsmods.common.data.GuideEvent;
import dev.lpsmods.common.data.GuidePage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Client-only reader for server-synced guide pages. */
public final class GuideScreen extends Screen {
    private record Location(ResourceLocation id, int sheet) {}
    private record Line(FormattedCharSequence text, int y) {}

    private final Deque<Location> history = new ArrayDeque<>();
    private final List<Line> lines = new ArrayList<>();
    private final List<Integer> dividers = new ArrayList<>();
    private ResourceLocation id;
    private GuidePage page;
    private GuideCondition.Viewer viewer;
    private int sheet, sheets;
    private int left, top, right, bottom;

    private GuideScreen(ResourceLocation id, GuidePage page) {
        super(Component.literal(page.title()));
        this.id = id;
        this.page = page;
    }

    public static void open(ResourceLocation id) {
        Minecraft client = Minecraft.getInstance();
        GuidePage page = GuidePageManager.PAGES.get(id);
        if (page != null) {
            client.setScreen(new GuideScreen(id, page));
        } else if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.lpsm_common.page_not_found", id.toString())
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    @Override
    public Component getTitle() {
        return Component.literal(page.title());
    }

    private GuideCondition.Viewer viewer() {
        return minecraft.player == null ? new GuideCondition.Viewer(false, false, false)
                : GuideCondition.Viewer.of(minecraft.player);
    }

    @Override
    public void tick() {
        GuidePage current = GuidePageManager.PAGES.get(id);
        if (current == null) {
            onClose();
            open(id);
        } else if (current != page || !viewer.equals(viewer())) {
            page = current;
            rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        viewer = viewer();
        left = Math.max(10, (width - 300) / 2);
        right = width - left;
        top = Math.max(10, (height - 256) / 2);
        bottom = height - top;
        lines.clear();
        dividers.clear();
        int x = left + 16;
        int contentWidth = right - left - 32;
        int start = top + 42;
        int end = bottom - 40;
        int y = start;
        int index = 0;
        for (var line : font.split(Component.literal(page.body()), contentWidth)) {
            if (y + font.lineHeight > end) {
                index++;
                y = start;
            }
            if (index == sheet) lines.add(new Line(line, y));
            y += font.lineHeight + 3;
        }
        if (y > start) y += 5;
        for (GuideButton button : page.visibleButtons(viewer)) {
            int limit = Math.max(0, (end - start - 34) / 2);
            int before = Mth.clamp(button.topMargin(), 0, limit) + (button.topDivider() ? 5 : 0);
            int after = Mth.clamp(button.bottomMargin(), 0, limit) + (button.bottomDivider() ? 5 : 0);
            if (y + before + 20 + after > end && y > start) {
                index++;
                y = start;
            }
            y += before;
            if (index == sheet) {
                if (button.topDivider()) dividers.add(y - 4);
                addRenderableWidget(new EntryButton(x, y, contentWidth, button, ignored -> activate(button)));
                if (button.bottomDivider()) dividers.add(y + 23);
            }
            y += 24 + after;
        }
        sheets = index + 1;
        if (sheet >= sheets) {
            sheet = sheets - 1;
            rebuildWidgets();
            return;
        }

        int footer = bottom - 30;
        if (!history.isEmpty()) {
            addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> navigate(history.pop()))
                    .bounds(x, footer, 62, 20).build());
        }
        if (sheets > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(sheet - 1))
                    .bounds(width / 2 - 44, footer, 20, 20).build()).active = sheet > 0;
            addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(sheet + 1))
                    .bounds(width / 2 + 24, footer, 20, 20).build()).active = sheet + 1 < sheets;
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(right - 78, footer, 62, 20).build());
    }

    private void turn(int number) {
        if (number >= 0 && number < sheets && number != sheet) {
            sheet = number;
            rebuildWidgets();
        }
    }

    private void navigate(Location destination) {
        GuidePage target = GuidePageManager.PAGES.get(destination.id());
        if (target == null) {
            onClose();
            open(destination.id());
            return;
        }
        id = destination.id();
        page = target;
        sheet = destination.sheet();
        rebuildWidgets();
    }

    private void activate(GuideButton button) {
        if (!button.condition().test(viewer())) return;
        button.clickEvent().ifPresent(event -> {
            if (event instanceof GuideEvent.OpenPage link) {
                history.push(new Location(id, sheet));
                navigate(new Location(link.pageId(), 0));
            } else if (event instanceof GuideEvent.Click click) {
                ClickEvent action = click.event();
                if (action.getAction() == ClickEvent.Action.CHANGE_PAGE) {
                    turn(Mth.getInt(action.getValue(), 0) - 1);
                } else {
                    handleComponentClicked(Style.EMPTY.withClickEvent(action));
                }
            }
        });
    }

    @Override
    protected void insertText(String text, boolean overwrite) {
        minecraft.setScreen(new ChatScreen(text));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || sheets == 1) return false;
        turn(sheet + (vertical < 0 ? 1 : -1));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_BACKSPACE && !history.isEmpty()) {
            navigate(history.pop());
        } else if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(sheet + (key == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1));
        } else {
            return super.keyPressed(key, scanCode, modifiers);
        }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (minecraft.level == null) {
            renderPanorama(g, delta);
        }
        renderBlurredBackground(delta);

        var title = getTitle().copy().withStyle(ChatFormatting.BOLD);
        var clippedTitle = font.substrByWidth(title, right - left - 32);
        g.drawString(font, Component.literal(clippedTitle.getString()).withStyle(ChatFormatting.BOLD),
                left + 16, top + 13, 0xFFFFFFFF, true);
        for (Line line : lines) g.drawString(font, line.text(), left + 16, line.y(), 0xFFFFFFFF, true);
        for (int y : dividers) g.fill(left + 16, y, right - 16, y + 1, 0x99FFFFFF);
        if (sheets > 1) {
            String count = (sheet + 1) + " / " + sheets;
            g.drawString(font, count, (width - font.width(count)) / 2, bottom - 24, 0xFFFFFFFF, true);
        }
    }

    private static void icon(GuiGraphics g, ResourceLocation texture, int x, int y) {
        RenderSystem.enableBlend();
        g.blit(texture, x, y, 0, 0, 16, 16, 16, 16);
        RenderSystem.disableBlend();
    }

    private static final class EntryButton extends Button {
        private final GuideButton entry;

        EntryButton(int x, int y, int width, GuideButton entry, OnPress press) {
            super(x, y, width, 20, Component.literal(entry.label()), press, DEFAULT_NARRATION);
            this.entry = entry;
            active = entry.clickEvent().isPresent();
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            entry.icon().ifPresent(texture -> icon(g, texture, getX() + 5, getY() + 2));
            int padding = entry.icon().isPresent() ? 25 : 5;
            renderScrollingString(g, font, getMessage(), getX() + padding, getY(),
                    getRight() - padding, getBottom(), color);
        }
    }
}
