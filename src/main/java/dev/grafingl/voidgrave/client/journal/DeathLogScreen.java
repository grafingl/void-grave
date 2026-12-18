package dev.grafingl.voidgrave.client.journal;

import com.mojang.blaze3d.platform.InputConstants;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.journal.ChestStatus;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.journal.JournalEntry;
import dev.grafingl.voidgrave.journal.JournalPagePayload;
import dev.grafingl.voidgrave.journal.JournalRequestPayload;
import dev.grafingl.voidgrave.journal.JournalRefresh;
import dev.grafingl.voidgrave.journal.Paging;
import dev.grafingl.voidgrave.journal.TeleportCommand;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The death log window: a worn sheet of paper listing the player's deaths, newest first, two to
 * a page. Coordinates are links; clicking one closes the sheet and leaves a teleport command in
 * the chat box, unsent.
 */
public final class DeathLogScreen extends Screen {
    public static final int SHEET_WIDTH = 236;
    public static final int SHEET_HEIGHT = 226;

    private static final ResourceLocation TEXTURE = VoidGrave.id("textures/gui/death_log.png");
    private static final int TEXTURE_SIZE = 256;
    private static final int ARROW_WIDTH = 18;
    private static final int ARROW_HEIGHT = 10;
    private static final int ARROWS_V = 230;
    private static final int FORWARD_U = 0;
    private static final int BACK_U = 40;
    private static final int HOVER_SHIFT = 20;

    private static final int MARGIN = 16;
    private static final int TEXT_WIDTH = SHEET_WIDTH - MARGIN * 2;
    private static final int TITLE_Y = 11;
    private static final int FIRST_ENTRY_Y = 29;
    private static final int ENTRY_HEIGHT = 88;
    private static final int LINE = 10;
    private static final int FOOTER_Y = 208;
    private static final int MARKER = 5;
    private static final int HINT_WIDTH = 130;

    private static final int INK = 0x3B2A1A;
    private static final int HEADING_INK = 0x6B1F14;
    private static final int FADED_INK = 0x7A6A50;
    private static final int LINK_INK = 0x1D4E89;
    private static final int LINK_INK_HOVERED = 0x0F2F66;
    private static final int LINK_HIGHLIGHT = 0x66FFF2B0;
    private static final int RULE = 0x553B2A1A;
    private static final int MARKER_EDGE = 0xFF3B2A1A;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /** A piece of text on the sheet, in sheet coordinates. */
    private record Run(FormattedCharSequence text, int x, int y, int color, float scale) {}

    /** A small coloured square next to a status. */
    private record Marker(int x, int y, int color) {}

    /**
     * Clickable coordinates.
     *
     * @param x left edge on the screen
     * @param y top edge on the screen
     * @param command what a click puts into the chat box
     */
    public record Link(int x, int y, int width, int height, FormattedCharSequence text, float scale, String command) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x - 1 && mouseX < this.x + this.width + 1 && mouseY >= this.y - 1 && mouseY < this.y + this.height;
        }
    }

    private final Map<Integer, List<JournalEntry>> pages = new HashMap<>();
    private final List<Run> runs = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private final List<Integer> rules = new ArrayList<>();
    private final List<Link> links = new ArrayList<>();
    private int page;
    private int deaths;
    private final JournalRefresh refresh = new JournalRefresh();
    private int left;
    private int top;
    @Nullable
    private Button back;
    @Nullable
    private Button forward;

    public DeathLogScreen(JournalPagePayload first) {
        super(Component.translatable("voidgrave.journal.title"));
        this.page = first.page();
        this.deaths = first.deaths();
        this.pages.put(first.page(), first.entries());
    }

    /** Takes in a page the server sent. */
    public void accept(JournalPagePayload sent) {
        this.deaths = sent.deaths();
        this.pages.put(sent.page(), sent.entries());
        this.page = Paging.clampPage(this.page, this.deaths);
        this.layOut();
    }

    /** The page being shown, counted from 0. */
    public int page() {
        return this.page;
    }

    /** The coordinates on the page that can be clicked, top to bottom. */
    public List<Link> links() {
        return List.copyOf(this.links);
    }

    @Override
    protected void init() {
        this.left = (this.width - SHEET_WIDTH) / 2;
        this.top = (this.height - SHEET_HEIGHT) / 2;
        this.back = this.addRenderableWidget(new Arrow(this.left + MARGIN, this.top + FOOTER_Y, BACK_U,
                Component.translatable("voidgrave.journal.previous"), button -> this.turnTo(this.page - 1)));
        this.forward = this.addRenderableWidget(new Arrow(this.left + SHEET_WIDTH - MARGIN - ARROW_WIDTH, this.top + FOOTER_Y, FORWARD_U,
                Component.translatable("voidgrave.journal.next"), button -> this.turnTo(this.page + 1)));
        this.layOut();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.refresh.due()) {
            PacketDistributor.sendToServer(new JournalRequestPayload(this.page));
        }
    }

    private void turnTo(int wanted) {
        int target = Paging.clampPage(wanted, this.deaths);
        if (target == this.page) {
            return;
        }
        this.page = target;
        this.refresh.reset();
        // A page seen before is shown at once; the server's answer then brings it up to date.
        PacketDistributor.sendToServer(new JournalRequestPayload(target));
        this.layOut();
    }

    /** Works out where every line of the current page goes. */
    private void layOut() {
        this.runs.clear();
        this.markers.clear();
        this.rules.clear();
        this.links.clear();
        if (this.back != null && this.forward != null) {
            this.back.visible = this.page > 0;
            this.forward.visible = this.page < Paging.pages(this.deaths) - 1;
        }
        if (this.font == null) {
            return;
        }
        FormattedCharSequence title = this.title.getVisualOrderText();
        this.runs.add(new Run(title, (SHEET_WIDTH - this.font.width(title)) / 2, TITLE_Y, HEADING_INK, 1.0F));
        FormattedCharSequence pageNumber = Component.translatable("voidgrave.journal.page", this.page + 1, Paging.pages(this.deaths)).getVisualOrderText();
        this.runs.add(new Run(pageNumber, (SHEET_WIDTH - this.font.width(pageNumber)) / 2, FOOTER_Y + 1, FADED_INK, 1.0F));

        List<JournalEntry> entries = this.pages.get(this.page);
        if (this.deaths == 0 || entries == null) {
            FormattedCharSequence note = Component.translatable(this.deaths == 0 ? "voidgrave.journal.empty" : "voidgrave.journal.loading").getVisualOrderText();
            this.runs.add(new Run(note, (SHEET_WIDTH - this.font.width(note)) / 2, SHEET_HEIGHT / 2 - 4, FADED_INK, 1.0F));
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            int y = FIRST_ENTRY_Y + i * ENTRY_HEIGHT;
            if (i > 0) {
                this.rules.add(y - 5);
            }
            this.layOutEntry(entries.get(i), y);
        }
    }

    private void layOutEntry(JournalEntry entry, int startY) {
        int y = startY;
        this.runs.add(new Run(Component.translatable("voidgrave.journal.death", entry.number()).getVisualOrderText(), MARGIN, y, HEADING_INK, 1.0F));
        FormattedCharSequence date = FormattedCharSequence.forward(DATE.format(Instant.ofEpochMilli(entry.time()).atZone(ZoneId.systemDefault())), Style.EMPTY);
        this.runs.add(new Run(date, SHEET_WIDTH - MARGIN - this.font.width(date), y, FADED_INK, 1.0F));
        y += LINE + 1;

        List<FormattedCharSequence> cause = this.font.split(Component.translatable("voidgrave.journal.cause", entry.cause()), TEXT_WIDTH);
        for (int line = 0; line < Math.min(2, cause.size()); line++) {
            this.runs.add(new Run(cause.get(line), MARGIN, y, INK, 1.0F));
            y += LINE;
        }
        this.addLine(Component.translatable("voidgrave.journal.dimension", DeathLog.dimensionName(entry.dimension())), y);
        y += LINE;
        this.addLinkLine(Component.translatable("voidgrave.journal.place"), entry.dimension(), entry.place(), y);
        y += LINE;
        if (entry.chest().isPresent()) {
            JournalEntry.ChestView chest = entry.chest().get();
            this.addLinkLine(Component.translatable("voidgrave.journal.chest"), chest.dimension(), chest.restingPlace(), y);
            y += LINE;
        }
        ChestStatus status = entry.status();
        MutableComponent statusLabel = Component.translatable("voidgrave.journal.status");
        int labelWidth = this.font.width(statusLabel);
        this.runs.add(new Run(statusLabel.getVisualOrderText(), MARGIN, y, INK, 1.0F));
        this.markers.add(new Marker(MARGIN + labelWidth, y + 1, status.color()));
        this.runs.add(new Run(Component.translatable(status.translationKey()).getVisualOrderText(), MARGIN + labelWidth + MARKER + 3, y, INK, 1.0F));
        y += LINE;
        if (entry.chest().isPresent() && entry.chest().get().ageTicks() >= 0L) {
            JournalEntry.ChestView chest = entry.chest().get();
            Component age = age(chest.ageTicks());
            this.addLine(chest.darkness() < 0.0F
                    ? Component.translatable("voidgrave.journal.age", age)
                    : Component.translatable("voidgrave.journal.age_look", age, Component.translatable(look(chest.darkness()))), y);
        }
    }

    private void addLine(Component text, int y) {
        int width = this.font.width(text);
        this.runs.add(new Run(text.getVisualOrderText(), MARGIN, y, INK, width > TEXT_WIDTH ? (float) TEXT_WIDTH / width : 1.0F));
    }

    private void addLinkLine(Component label, ResourceLocation dimension, BlockPos place, int y) {
        FormattedCharSequence coordinates = FormattedCharSequence.forward("[" + place.getX() + ", " + place.getY() + ", " + place.getZ() + "]",
                Style.EMPTY.withUnderlined(true));
        int labelWidth = this.font.width(label);
        int linkWidth = this.font.width(coordinates);
        float scale = labelWidth + linkWidth > TEXT_WIDTH ? (float) TEXT_WIDTH / (labelWidth + linkWidth) : 1.0F;
        this.runs.add(new Run(label.getVisualOrderText(), MARGIN, y, INK, scale));
        String here = this.minecraft == null || this.minecraft.player == null ? "" : this.minecraft.player.level().dimension().location().toString();
        String command = TeleportCommand.from(here, dimension.toString(), place.getX(), place.getY(), place.getZ());
        this.links.add(new Link(this.left + MARGIN + Math.round(labelWidth * scale), this.top + y,
                Math.round(linkWidth * scale), Math.round(9 * scale), coordinates, scale, command));
    }

    private static Component age(long ticks) {
        long minutes = ticks / 1200L;
        if (minutes < 1L) {
            return Component.translatable("voidgrave.journal.age.under_minute");
        }
        if (minutes < 60L) {
            return Component.translatable("voidgrave.journal.age.minutes", minutes);
        }
        if (minutes < 1440L) {
            return Component.translatable("voidgrave.journal.age.hours", minutes / 60L, minutes % 60L);
        }
        return Component.translatable("voidgrave.journal.age.days", minutes / 1440L, minutes % 1440L / 60L);
    }

    private static String look(float darkness) {
        if (darkness < 0.1F) {
            return "voidgrave.journal.look.new";
        }
        if (darkness < 0.5F) {
            return "voidgrave.journal.look.slight";
        }
        return darkness < 1.0F ? "voidgrave.journal.look.dark" : "voidgrave.journal.look.black";
    }

    /** The plain dimmed backdrop of old, without the blur newer windows use, and the sheet on it. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        graphics.blit(TEXTURE, this.left, this.top, 0, 0, SHEET_WIDTH, SHEET_HEIGHT, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        for (int y : this.rules) {
            graphics.fill(this.left + MARGIN, this.top + y, this.left + SHEET_WIDTH - MARGIN, this.top + y + 1, RULE);
        }
        for (Run run : this.runs) {
            this.drawText(graphics, run.text(), this.left + run.x(), this.top + run.y(), run.color(), run.scale());
        }
        for (Marker marker : this.markers) {
            int x = this.left + marker.x();
            int y = this.top + marker.y();
            graphics.fill(x, y, x + MARKER, y + MARKER, MARKER_EDGE);
            graphics.fill(x + 1, y + 1, x + MARKER - 1, y + MARKER - 1, 0xFF000000 | marker.color());
        }
        Link hovered = this.linkAt(mouseX, mouseY);
        for (Link link : this.links) {
            if (link == hovered) {
                graphics.fill(link.x() - 1, link.y() - 1, link.x() + link.width() + 1, link.y() + link.height(), LINK_HIGHLIGHT);
            }
            this.drawText(graphics, link.text(), link.x(), link.y(), link == hovered ? LINK_INK_HOVERED : LINK_INK, link.scale());
        }
        if (hovered != null) {
            // Kept narrow so that the hint sits beside the pointer instead of covering the lines around it.
            graphics.renderTooltip(this.font, this.font.split(Component.translatable("voidgrave.journal.click_hint"), HINT_WIDTH), mouseX, mouseY);
        }
    }

    private void drawText(GuiGraphics graphics, FormattedCharSequence text, int x, int y, int color, float scale) {
        if (scale == 1.0F) {
            graphics.drawString(this.font, text, x, y, color, false);
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    @Nullable
    private Link linkAt(double mouseX, double mouseY) {
        for (Link link : this.links) {
            if (link.contains(mouseX, mouseY)) {
                return link;
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Link link = button == InputConstants.MOUSE_BUTTON_LEFT ? this.linkAt(mouseX, mouseY) : null;
        if (link != null && this.minecraft != null) {
            // The command is only written into the chat box. Sending it is the player's choice.
            this.minecraft.setScreen(new ChatScreen(link.command()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0.0) {
            this.turnTo(this.page + (scrollY < 0.0 ? 1 : -1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_RIGHT || keyCode == InputConstants.KEY_PAGEDOWN) {
            this.turnTo(this.page + 1);
            return true;
        }
        if (keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_PAGEUP) {
            this.turnTo(this.page - 1);
            return true;
        }
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** A page-turning arrow drawn from the sheet's own texture. */
    private static final class Arrow extends Button {
        private final int u;

        Arrow(int x, int y, int u, Component name, Button.OnPress onPress) {
            super(x, y, ARROW_WIDTH, ARROW_HEIGHT, name, onPress, DEFAULT_NARRATION);
            this.u = u;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.blit(TEXTURE, this.getX(), this.getY(), this.u + (this.isHoveredOrFocused() ? HOVER_SHIFT : 0), ARROWS_V,
                    ARROW_WIDTH, ARROW_HEIGHT, TEXTURE_SIZE, TEXTURE_SIZE);
        }
    }
}
