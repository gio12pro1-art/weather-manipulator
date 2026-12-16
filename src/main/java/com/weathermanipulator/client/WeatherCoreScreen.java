package com.weathermanipulator.client;

import com.weathermanipulator.machine.WeatherCoreMenu;
import com.weathermanipulator.season.SeasonType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Экран нарисован кодом, без файла текстуры. Все состояния берутся из данных меню, которые считает сервер. */
public class WeatherCoreScreen extends AbstractContainerScreen<WeatherCoreMenu> {
    private static final int TEXT = 0xFFE6EDF7;
    private static final int MUTED = 0xFF9FB2C8;
    private static final int GREEN = 0xFF5BE37A;
    private static final int RED = 0xFFFF6B6B;
    private static final int YELLOW = 0xFFFFD25E;
    private static final int CYAN = 0xFF4FD6E8;

    private Button start;
    private Button cancel;

    public WeatherCoreScreen(WeatherCoreMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 190;
        inventoryLabelY = 100;
    }

    @Override
    protected void init() {
        super.init();
        int y = topPos + 78;
        start = addRenderableWidget(Button.builder(Component.translatable("gui.weathermanipulator.activate"),
                b -> press(0)).bounds(leftPos + 8, y, 54, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.weathermanipulator.check"),
                b -> press(1)).bounds(leftPos + 66, y, 54, 18).build());
        cancel = addRenderableWidget(Button.builder(Component.translatable("gui.weathermanipulator.cancel"),
                b -> press(2)).bounds(leftPos + 124, y, 44, 18).build());
    }

    private void press(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        int phase = menu.phase();
        if (start != null) start.active = phase <= 1;
        if (cancel != null) cancel.active = phase == 1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, 0xFF0B0E14);
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF3A4458);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF1E2430);
        g.fill(x + 46, y + 20, x + 168, y + 74, 0xFF0B0E14);
        g.fill(x + 47, y + 21, x + 167, y + 73, 0xFF121823);
        for (Slot slot : menu.slots) {
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF0B0E14);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF2B3342);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, TEXT, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, MUTED, false);
        g.drawString(font, Component.translatable("gui.weathermanipulator.slot_weather"), 8, 19, MUTED, false);
        g.drawString(font, Component.translatable("gui.weathermanipulator.slot_season"), 8, 47, MUTED, false);

        int phase = menu.phase();
        SeasonType season = SeasonType.byId(menu.seasonId());
        int seasonColor = season == null ? CYAN : 0xFF000000 | season.primary;

        Component head;
        int headColor;
        if (phase >= 2) {
            head = Component.translatable("gui.weathermanipulator.phase." + (phase == 2 ? "charging" : "active"));
            headColor = seasonColor;
        } else if (!menu.dimensionOk()) {
            head = Component.translatable("gui.weathermanipulator.status.dimension");
            headColor = RED;
        } else if (menu.problems() > 0) {
            head = Component.translatable("gui.weathermanipulator.status.structure", menu.problems());
            headColor = RED;
        } else if (!menu.skyOk()) {
            head = Component.translatable("gui.weathermanipulator.status.sky");
            headColor = RED;
        } else if (menu.cooldown() > 0) {
            head = Component.translatable("gui.weathermanipulator.status.cooldown", clock(menu.cooldown()));
            headColor = YELLOW;
        } else {
            head = Component.translatable("gui.weathermanipulator.status.ready");
            headColor = GREEN;
        }
        g.drawString(font, head, 52, 25, headColor, false);

        if (phase >= 2 && season != null) {
            g.drawString(font, Component.translatable(season.key()), 52, 37, seasonColor, false);
        } else {
            g.drawString(font, Component.translatable("gui.weathermanipulator.phase." + (phase == 1 ? "waiting" : "idle")),
                    52, 37, TEXT, false);
        }
        if (phase >= 1) {
            g.drawString(font, Component.translatable("gui.weathermanipulator.time", clock(menu.secondsLeft())), 52, 49, MUTED, false);
        }

        int width = 108 * menu.progress() / 1000;
        g.fill(52, 62, 160, 68, 0xFF0B0E14);
        if (width > 0) g.fill(53, 63, 52 + Math.max(1, width), 67, phase == 1 ? YELLOW : seasonColor);
    }

    private static String clock(int seconds) {
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }
}
