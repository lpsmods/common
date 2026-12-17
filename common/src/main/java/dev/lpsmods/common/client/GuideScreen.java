package dev.lpsmods.common.client;

import com.mojang.math.Axis;
import dev.lpsmods.common.data.GuideIcon;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.RenderShape;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.GuideButton;
import dev.lpsmods.common.data.GuideCondition;
import dev.lpsmods.common.data.GuideEvent;
import dev.lpsmods.common.data.GuideNavigation;
import dev.lpsmods.common.data.GuideNavigation.Option;
import dev.lpsmods.common.data.GuidePage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import dev.lpsmods.common.data.GuideContent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/** Client-only reader for server-synced guide pages. */
public final class GuideScreen extends Screen {
    private record Location(ResourceLocation id, int scroll) {}

    private final Deque<Location> history = new ArrayDeque<>();
    private final List<EntryButton> entries = new ArrayList<>();
    private ResourceLocation id;
    private GuidePage page;
    private GuideCondition.Viewer viewer;
    private int scroll, maxScroll, start, end;
    private int dragOffset = -1;
    private int left, top, right, bottom;

    private final ResourceLocation home;
    private final GuideNavigation navigation;
    private final GuideLibrary library;
    private final Deque<Location> forward = new ArrayDeque<>();
    private final Set<GuideContent.Section> toggled = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<GuideContent.Item, Float> angles = new IdentityHashMap<>();
    private GuideContent.Item rotating;
    private GuideLayout layout;
    private int headerX, headerWidth;
    private EditBox search;
    private boolean searching, favorites, refreshResults;
    private int savedScroll;
    private String query = "";

    private GuideScreen(ResourceLocation id, GuidePage page, boolean resume, GuideNavigation navigation) {
        super(page.title());
        this.home = id;
        this.navigation = navigation;
        library = new GuideLibrary(Minecraft.getInstance(), home);
        var last = resume && navigation.enabled(Option.REMEMBER_LAST_PAGE) ? library.last(home) : null;
        var previous = last == null ? null : GuidePageManager.PAGES.get(last);
        if (previous != null && previous.condition().test(GuidePageManager.viewer)) {
            id = last;
            page = previous;
            scroll = library.offset();
            if (!id.equals(home)) history.push(new Location(home, 0));
        }
        this.id = id;
        this.page = page;
    }

    public static void resume(ResourceLocation id) { resume(id, GuideNavigation.DEFAULT); }

    public static void resume(ResourceLocation id, GuideNavigation navigation) { open(id, true, navigation); }

    public static void open(ResourceLocation id) { open(id, false, GuideNavigation.DEFAULT); }

    private static void open(ResourceLocation id, boolean resume, GuideNavigation navigation) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        GuidePage page = GuidePageManager.PAGES.get(id);
        if (page != null && page.condition().test(GuidePageManager.viewer)) {
            client.setScreen(new GuideScreen(id, page, resume, navigation));
        } else {
            client.player.displayClientMessage(Component.translatable("message.lpsm_common.page_not_found", id.toString())
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    @Override
    public void removed() {
        if (navigation.enabled(Option.REMEMBER_LAST_PAGE)) library.remember(id, searching ? savedScroll : scroll);
        super.removed();
    }

    @Override
    public Component getTitle() { return page.title(); }

    @Override
    public void tick() {
        GuidePage current = GuidePageManager.PAGES.get(id);
        var now = GuidePageManager.viewer;
        if (current == null || !current.condition().test(now)) {
            onClose();
        } else if (current != page || !viewer.equals(now) || refreshResults) {
            if (current != page) {
                toggled.clear();
                angles.clear();
            }
            page = current;
            rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        viewer = GuidePageManager.viewer;
        left = Math.max(10, (width - 560) / 2);
        right = width - left;
        top = Math.max(10, (height - 256) / 2);
        bottom = height - top;
        entries.clear();
        dragOffset = -1;
        rotating = null;
        int x = left + 16;
        int w = right - left - 32;
        int inset = 8;
        int nav = addControls(inset, inset, false, List.of(Option.BACK, Option.FORWARD, Option.HOME));
        int actions = addControls(width - inset, inset, true, List.of(Option.SEARCH, Option.BOOKMARK, Option.FAVORITES));
        // Reserve space for the corner buttons only when the header shares their row.
        headerX = top + 12 < inset + 20 ? Math.max(x, inset + Math.max(nav, actions)) : x;
        headerWidth = width - 2 * headerX;
        start = top + (searching ? 42 : 32);
        end = Math.max(start + 1, bottom - 40);
        layout = new GuideLayout(font, x, w, angles);
        int y = start;
        if (searching) {
            y = results(x, w, y);
        } else {
            search = null;
            if (!page.body().getString().isEmpty()) {
                y = layout.text(page.body(), x, y, w, 1, GuideContent.Alignment.LEFT) + 5;
            }
            y = contents(page.contents(), x, y);
            y = grid(page.visibleButtons(viewer), x, y);
            y = layout.clearInfobox(y);
        }
        refreshResults = false;
        maxScroll = Math.max(0, y - end - 3);
        scrollTo(scroll);

        if (navigation.enabled(Option.DONE)) {
            var footer = new HeaderAndFooterLayout(this);
            var done = footer.addToFooter(Button.builder(page.doneText(), b -> onClose()).width(200).build());
            footer.arrangeElements();
            addRenderableWidget(done);
        }
    }

    private int addControls(int edge, int y, boolean alignRight, List<Option> options) {
        var controls = options.stream().filter(navigation::enabled).toList();
        if (controls.isEmpty()) return 0;
        int step = 24;
        int span = controls.size() * step - 2;
        int bx = alignRight ? edge - span : edge;
        for (Option option : controls) {
            String hint = option.getSerializedName();
            switch (option) {
                case BACK -> control("←", hint, bx, y, step, this::back).active = searching || !history.isEmpty();
                case FORWARD -> control("→", hint, bx, y, step, this::next).active = !searching && !forward.isEmpty();
                case HOME -> control("⌂", hint, bx, y, step, () -> visit(home));
                case SEARCH -> addRenderableWidget(new SearchButton(bx, y, step - 2, b -> index(false)));
                case BOOKMARK -> control(library.bookmarked(id) ? "★" : "☆", hint, bx, y, step, () -> {
                    library.toggle(id);
                    rebuildWidgets();
                });
                case FAVORITES -> control("≡", hint, bx, y, step, () -> index(true));
            }
            bx += step;
        }
        return span + 6;
    }

    @Override
    protected void setInitialFocus() {
        if (search != null) setFocused(search);
        else if (scroll == 0) super.setInitialFocus();
    }

    private static final class SearchButton extends Button {
        private static final String[] ICON = {
                "..###.....",
                ".#...#....",
                "#.....#...",
                "#.....#...",
                "#.....#...",
                ".#...##...",
                "..###.##..",
                "......###.",
                ".......###",
                "........##"
        };

        SearchButton(int x, int y, int width, OnPress press) {
            super(x, y, width, 20, Component.translatable("guide.lpsm_common.search"), press, DEFAULT_NARRATION);
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            int x = getX() + (getWidth() - ICON[0].length()) / 2;
            int y = getY() + (getHeight() - ICON.length) / 2;
            for (String row : ICON) {
                for (int i = 0; i < row.length(); i++) {
                    if (row.charAt(i) == '#') g.fill(x + i, y, x + i + 1, y + 1, color);
                }
                y++;
            }
        }
    }

    private Button control(String label, String hint, int x, int y, int step, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, step - 2, 20).tooltip(Tooltip.create(Component.translatable("guide.lpsm_common." + hint))).build());
    }

    private int results(int x, int w, int y) {
        if (navigation.enabled(Option.SEARCH)) addSearchField(x, w);
        else search = null;
        String needle = query.toLowerCase(Locale.ROOT);
        var results = GuidePageManager.PAGES.entrySet().stream()
                .filter(e -> !e.getValue().hidden() && e.getValue().condition().test(viewer))
                .filter(e -> !favorites || library.bookmarked(e.getKey()))
                .filter(e -> needle.isEmpty() || GuideLibrary.searchable(e.getKey(), e.getValue()).contains(needle))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> e.getValue().linkButton(e.getKey())).toList();
        y = grid(results, x, y);
        if (results.isEmpty()) layout.text(Component.translatable("guide.lpsm_common.empty"), x, y, w, 1, GuideContent.Alignment.CENTER);
        return y;
    }

    private void addSearchField(int x, int w) {
        Component hint = Component.translatable(favorites ? "guide.lpsm_common.favorites" : "guide.lpsm_common.search");
        int cursor = refreshResults && search != null ? search.getCursorPosition() : query.length();
        search = addRenderableWidget(new EditBox(font, headerX, top + 12, headerWidth, 20, hint));
        search.setHint(hint);
        search.setMaxLength(128);
        search.setValue(query);
        search.moveCursorTo(cursor, false);
        search.setResponder(value -> {
            query = value;
            scroll = 0;
            refreshResults = true;
        });
    }

    private int contents(List<GuideContent> contents, int x, int y) {
        for (var block : contents) {
            int w = layout.available(y);
            switch (block) {
                case GuideContent.Button button -> y = row(List.of(button.button()), x, w, y);
                case GuideContent.Row row -> y = row(row.entries(), x, w, y);
                case GuideContent.Infobox box -> {
                    y = layout.clearInfobox(y);
                    int size = Math.min(box.size(), Math.min(layout.available(y), box.width()) - 10);
                    var preview = box.preview().or(page::icon).map(icon -> renderer(icon, size));
                    y = layout.infobox(box, box.title().orElse(page.title()), preview, size, y);
                }
                case GuideContent.Section section -> {
                    boolean closed = section.collapsed() != toggled.contains(section);
                    var label = Component.literal(closed ? "+ " : "− ").append(section.title());
                    var button = new GuideButton(label, Optional.empty(), 0, 0, false, false, Optional.empty(), GuideCondition.ALWAYS);
                    var header = new EntryButton(x, y, w, button, ignored -> {
                        if (!toggled.add(section)) toggled.remove(section);
                        rebuildWidgets();
                    });
                    header.active = true;
                    entries.add(addWidget(header));
                    y += 24;
                    if (!closed) y = contents(section.contents(), x, y);
                }
                default -> y = layout.add(block, y);
            }
        }
        return y;
    }

    private static boolean hasIcon(GuideButton button) {
        return button.icon().isPresent() || button.options().item().isPresent();
    }

    private int grid(List<GuideButton> buttons, int x, int y) {
        boolean reserveIcons = buttons.stream().anyMatch(GuideScreen::hasIcon);
        for (int i = 0; i < buttons.size();) {
            var line = GuideLayout.buttonRow(page.buttonLayout(), layout.available(y), buttons.size() - i,
                    reserveIcons ? EntryButton.ICON_SPACE : 0);
            y = placeRow(buttons.subList(i, i + line.count()), x + line.offset(), line.width(), y, reserveIcons);
            i += line.count();
        }
        return y;
    }

    private int row(List<GuideButton> definitions, int x, int width, int y) {
        var buttons = definitions.stream().filter(b -> b.condition().test(viewer)).toList();
        if (buttons.isEmpty()) return y;
        if (buttons.size() > 1 && width / buttons.size() < 52) {
            for (var b : buttons) y = row(List.of(b), x, width, y);
            return y;
        }
        return placeRow(buttons, x, width, y, false);
    }

    private int placeRow(List<GuideButton> buttons, int x, int width, int y, boolean reserveIcons) {
        int limit = Math.max(0, (end - start - 34) / 2);
        int before = buttons.stream().mapToInt(b -> Mth.clamp(b.topMargin(), 0, limit)).max().orElse(0);
        int after = buttons.stream().mapToInt(b -> Mth.clamp(b.bottomMargin(), 0, limit)).max().orElse(0);
        y += before;
        if (buttons.stream().anyMatch(GuideButton::topDivider)) {
            layout.divider(y + 1);
            y += 5;
        }
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            int inset = reserveIcons || hasIcon(button) ? EntryButton.ICON_SPACE : 0;
            int bx = x + i * (width + 4) / buttons.size() + inset;
            int bw = x + (i + 1) * (width + 4) / buttons.size() - 4 - bx;
            entries.add(addWidget(new EntryButton(bx, y, bw, button, ignored -> activate(button))));
        }
        if (buttons.stream().anyMatch(GuideButton::bottomDivider)) {
            layout.divider(y + 23);
            y += 5;
        }
        return y + 24 + after;
    }

    private void index(boolean onlyBookmarks) {
        if (!searching) savedScroll = scroll;
        searching = true;
        favorites = onlyBookmarks;
        query = "";
        scroll = 0;
        rebuildWidgets();
    }

    private void back() {
        if (searching) {
            searching = false;
            scroll = savedScroll;
            rebuildWidgets();
        } else if (!history.isEmpty()) {
            if (navigation.enabled(Option.FORWARD)) forward.push(new Location(id, scroll));
            navigate(history.pop());
        }
    }

    private void next() {
        if (searching || forward.isEmpty()) return;
        history.push(new Location(id, scroll));
        navigate(forward.pop());
    }

    private void visit(ResourceLocation destination) {
        GuidePage target = GuidePageManager.PAGES.get(destination);
        if (target == null || !target.condition().test(GuidePageManager.viewer)) {
            open(destination);
            return;
        }
        if (!id.equals(destination)) history.push(new Location(id, searching ? savedScroll : scroll));
        forward.clear();
        navigate(new Location(destination, 0));
    }

    private void scrollTo(int offset) {
        scroll = Mth.clamp(offset, 0, maxScroll);
        for (EntryButton entry : entries) entry.setY(entry.originalY - scroll);
    }

    private int thumbHeight() {
        int height = end - start;
        return Math.min(height, Math.max(12, height * height / (height + maxScroll)));
    }

    private int thumbTop() {
        return start + Math.round((float) scroll / maxScroll * (end - start - thumbHeight()));
    }

    private void dragThumb(double y) {
        int travel = Math.max(1, end - start - thumbHeight());
        scrollTo((int) Math.round((y - start - dragOffset) * maxScroll / travel));
    }

    private void navigate(Location destination) {
        GuidePage target = GuidePageManager.PAGES.get(destination.id());
        if (target == null || !target.condition().test(GuidePageManager.viewer)) {
            open(destination.id());
            return;
        }
        searching = false;
        id = destination.id();
        page = target;
        scroll = destination.scroll();
        rebuildWidgets();
    }

    private void activate(GuideButton button) {
        if (button.options().confirm().isPresent()) {
            minecraft.setScreen(new ConfirmScreen(confirmed -> {
                minecraft.setScreen(this);
                if (confirmed) perform(button);
            }, button.label(), button.options().confirm().get()));
        } else perform(button);
    }

    private void perform(GuideButton button) {
        if (!button.condition().test(GuidePageManager.viewer) || !button.options().enabled().test(GuidePageManager.viewer)) return;
        button.action().ifPresent(event -> {
            if (event instanceof GuideEvent.OpenPage link) {
                visit(link.pageId());
            } else if (event instanceof GuideEvent.Click click) {
                ClickEvent action = click.event();
                if (action.getAction() == ClickEvent.Action.CHANGE_PAGE) {
                    int number = Mth.getInt(action.getValue(), 0);
                    if (number > 0) scrollTo((int) Math.min(maxScroll, (long) (number - 1) * (end - start)));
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
        if (vertical == 0 || maxScroll == 0) return false;
        scrollTo(scroll - (int) Math.round(vertical * 24));
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (navigation.enabled(Option.MOUSE_BUTTONS)) {
            if (button == 3 && navigation.enabled(Option.BACK)) { back(); return true; }
            if (button == 4 && navigation.enabled(Option.FORWARD)) { next(); return true; }
        }
        if (layout.hit(x, y, scroll) && y >= start && y < end && x >= left + 16 && x < right - 16) {
            if (button == 0 && layout.preview() != null) {
                rotating = layout.preview();
                return true;
            }
            if (button == 0 && layout.style() != null && handleComponentClicked(layout.style())) return true;
            if ((button == 0 || button == 1) && layout.recipes()) return true;
        }
        if (button == 0 && maxScroll > 0 && x >= right - 12 && x < right - 4 && y >= start && y < end) {
            int offset = (int) y - thumbTop();
            dragOffset = offset >= 0 && offset < thumbHeight() ? offset : thumbHeight() / 2;
            if (offset != dragOffset) dragThumb(y);
            return true;
        }
        boolean handled = super.mouseClicked(x, y, button);
        // A navigation button can rebuild the screen before Minecraft focuses the clicked widget.
        if (handled && !children().contains(getFocused())) {
            setFocused(null);
            if (searching) setFocused(search);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && rotating != null) {
            angles.merge(rotating, (float) dx * 2, Float::sum);
            return true;
        }
        if (button != 0 || dragOffset < 0) return super.mouseDragged(x, y, button, dx, dy);
        dragThumb(y);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && rotating != null) {
            rotating = null;
            return true;
        }
        if (button != 0 || dragOffset < 0) return super.mouseReleased(x, y, button);
        dragOffset = -1;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_F && hasControlDown() && navigation.enabled(Option.SEARCH)) {
            index(false);
        } else if (searching && key == GLFW.GLFW_KEY_ESCAPE) {
            back();
        } else if (search != null && search.isFocused() && key != GLFW.GLFW_KEY_PAGE_UP && key != GLFW.GLFW_KEY_PAGE_DOWN) {
            return super.keyPressed(key, scanCode, modifiers);
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && navigation.enabled(Option.BACK) && !history.isEmpty()) {
            back();
        } else if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            scrollTo(scroll + (key == GLFW.GLFW_KEY_PAGE_UP ? start - end : end - start));
        } else if (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END) {
            scrollTo(key == GLFW.GLFW_KEY_HOME ? 0 : maxScroll);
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

        if (searching && search == null) {
            g.drawCenteredString(font, Component.translatable("guide.lpsm_common.favorites"), headerX + headerWidth / 2, top + 13, 0xFFFFFFFF);
        } else if (!searching) {
            var title = getTitle().copy().withStyle(ChatFormatting.BOLD);
            var clippedTitle = font.substrByWidth(title, headerWidth);
            g.drawCenteredString(font, Component.literal(clippedTitle.getString()).withStyle(ChatFormatting.BOLD),
                    headerX + headerWidth / 2, top + 13, 0xFFFFFFFF);
        }
        g.enableScissor(left, start, right, end);
        layout.draw(g, start, end, scroll, mouseX, mouseY);
        for (EntryButton entry : entries) {
            if (entry.getBottom() > start && entry.getY() < end) entry.render(g, mouseX, mouseY, delta);
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int y = thumbTop();
            g.fill(right - 11, start, right - 5, end, 0x99000000);
            g.fill(right - 11, y, right - 5, y + thumbHeight(), 0xFFAAAAAA);
            g.fill(right - 11, y, right - 6, y + thumbHeight() - 1, 0xFFDDDDDD);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        layout.tooltip(g, mouseX, mouseY);
        for (var button : entries) {
            if (mouseY < start || mouseY >= end || mouseY < button.getY() || mouseY >= button.getBottom()
                    || mouseX < button.getX() || mouseX >= button.getRight()) continue;
            var options = button.entry.options();
            var tip = button.active ? options.tooltip() : options.disabledTooltip().or(options::tooltip);
            tip.ifPresent(text -> g.renderTooltip(font, font.split(text, Math.min(220, width - 20)), mouseX, mouseY));
        }
    }

    interface IconRenderer {
        void draw(GuiGraphics graphics, int x, int y);
    }

    private static IconRenderer itemRenderer(net.minecraft.world.item.ItemStack stack, int size) {
        return (g, x, y) -> {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(size / 16F, size / 16F, 1);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        };
    }

    private IconRenderer renderer(GuideIcon icon, int size) {
        var id = icon.id();
        IconRenderer missing = (g, x, y) -> g.drawCenteredString(font, "?", x + size / 2, y + (size - font.lineHeight) / 2, 0xFFFF5555);
        return switch (icon.kind()) {
            case TEXTURE -> (g, x, y) -> icon(g, id, x, y, size);
            case ITEM -> {
                var stack = GuideLayout.stack(id);
                if (stack.isEmpty()) yield missing;
                yield itemRenderer(stack, size);
            }
            case ENTITY -> {
                var living = GuideLayout.previewEntity(id);
                if (living == null) yield missing;
                yield (g, x, y) -> GuideLayout.drawEntity(g, living, x, y, size, x + size / 2, y + size / 2);
            }
            case BLOCK -> {
                var block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
                if (block == null) yield missing;
                var state = block.defaultBlockState();
                if (state.getRenderShape() != RenderShape.MODEL) {
                    var stack = block.asItem().getDefaultInstance();
                    if (stack.isEmpty()) yield missing;
                    yield itemRenderer(stack, size);
                }
                yield (g, x, y) -> {
                    g.flush();
                    var pose = g.pose();
                    pose.pushPose();
                    pose.translate(x + size / 2F, y + size / 2F, 150);
                    float scale = size * 9F / 16;
                    pose.scale(scale, -scale, scale);
                    pose.mulPose(Axis.XP.rotationDegrees(30));
                    pose.mulPose(Axis.YP.rotationDegrees(225));
                    pose.translate(-0.5F, -0.5F, -0.5F);
                    minecraft.getBlockRenderer().renderSingleBlock(state, pose, g.bufferSource(),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    g.flush();
                    pose.popPose();
                };
            }
        };
    }

    private static void icon(GuiGraphics g, ResourceLocation texture, int x, int y, int size) {
        RenderSystem.enableBlend();
        g.blit(texture, x, y, 0, 0, size, size, size, size);
        RenderSystem.disableBlend();
    }

    private final class EntryButton extends Button {
        private static final int ICON_SPACE = 16 + 4;
        private final GuideButton entry;
        private final Optional<IconRenderer> iconRenderer;
        private final int originalY;

        EntryButton(int x, int y, int width, GuideButton entry, OnPress press) {
            super(x, y, width, 20, entry.label(), press, DEFAULT_NARRATION);
            this.entry = entry;
            originalY = y;
            var options = entry.options();
            iconRenderer = options.item().map(id -> new GuideIcon(GuideIcon.Kind.ITEM, id))
                    .or(entry::icon).map(icon -> renderer(icon, 16));
            active = entry.action().isPresent() && options.enabled().test(viewer);
            if (options.badge().isPresent()) setMessage(entry.label().copy().append("  ")
                    .append(options.badge().get().copy().withStyle(ChatFormatting.GOLD)));
        }

        @Override
        protected boolean clicked(double x, double y) {
            return y >= start && y < end && super.clicked(x, y);
        }

        @Override
        public boolean isMouseOver(double x, double y) {
            return y >= start && y < end && super.isMouseOver(x, y);
        }

        @Override
        public void setFocused(boolean focused) {
            super.setFocused(focused);
            if (focused && minecraft.getLastInputType().isKeyboard()) {
                if (getY() < start) scrollTo(originalY - start);
                else if (getBottom() > end) scrollTo(originalY + getHeight() - end);
            }
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            var options = entry.options();
            options.background().ifPresent(rgb -> g.fill(getX() + 1, getY() + 1,
                    getRight() - 1, getBottom() - 1, (isHoveredOrFocused() ? 0x88000000 : 0xBB000000) | rgb));
            iconRenderer.ifPresent(renderer -> renderer.draw(g, getX() - ICON_SPACE, getY() + 2));
            super.renderString(g, font, active ? 0xFF000000 | options.color().orElse(color) : color);
        }
    }
}
