package dev.lpsmods.common.client;

import dev.lpsmods.common.data.GuideContent;
import dev.lpsmods.common.data.GuidePage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class GuideLayoutTest {
    private static final class TestFont extends Font {
        final StringSplitter splitter = new StringSplitter((codePoint, style) -> 5);
        FormattedText lastText;
        int lastWidth;

        TestFont() { super(id -> null, false); }
        @Override public StringSplitter getSplitter() { return splitter; }
        @Override public int width(FormattedCharSequence line) { return (int) splitter.stringWidth(line); }
        @Override public List<FormattedCharSequence> split(FormattedText text, int width) {
            lastText = text;
            lastWidth = width;
            return Language.getInstance().getVisualOrder(splitter.splitLines(text, width, Style.EMPTY));
        }
    }

    public static void checkButtonGrid() {
        var defaults = GuidePage.ButtonLayout.DEFAULT;
        if (!GuideLayout.buttonRow(defaults, 400, 6, 20).equals(new GuideLayout.ButtonRow(28, 344, 2))
                || !GuideLayout.buttonRow(defaults, 400, 1, 0).equals(new GuideLayout.ButtonRow(125, 150, 1))
                || !GuideLayout.buttonRow(defaults, 128, 4, 20).equals(new GuideLayout.ButtonRow(0, 128, 1))) {
            throw new AssertionError("Incorrect default or narrow button grid");
        }
        var custom = new GuidePage.ButtonLayout(3, 100, GuideContent.Alignment.RIGHT);
        if (!GuideLayout.buttonRow(custom, 400, 5, 0).equals(new GuideLayout.ButtonRow(92, 308, 3))) {
            throw new AssertionError("Incorrect custom button grid");
        }
    }

    public static void checkWrapping() {
        var font = new TestFont();
        var box = new GuideContent.Infobox(Optional.empty(), Optional.empty(), 80, 160,
                GuideContent.Alignment.RIGHT, List.of());
        var title = Component.literal("Title");
        var wide = new GuideLayout(font, 0, 372, Map.of());
        int y = wide.infobox(box, title, Optional.empty(), 80, 10);
        int bottom = wide.clearInfobox(y);
        if (y != 10 || bottom <= y || wide.available(y) != 200 || wide.available(bottom) != 372) {
            throw new AssertionError("Incorrect infobox bounds");
        }
        var paragraph = Component.literal("word ".repeat(8)).append(Component.literal("tail").withStyle(ChatFormatting.RED));
        wide.add(new GuideContent.Text(GuideContent.Kind.TEXT, paragraph, 1, GuideContent.Alignment.LEFT), bottom - 1);
        if (font.lastWidth != 372 || !font.lastText.getString().equals("tail")
                || font.lastText.visit((style, value) -> Optional.ofNullable(style.getColor()), Style.EMPTY).isEmpty()) {
            throw new AssertionError("Paragraph lost text or styling below the infobox");
        }
        var narrow = new GuideLayout(font, 0, 268, Map.of());
        if (narrow.infobox(box, title, Optional.empty(), 80, 10) != bottom || narrow.available(10) != 268) {
            throw new AssertionError("Narrow layout should stack the infobox");
        }
    }
}
