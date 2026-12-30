package com.wooddiamond.factory.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.wooddiamond.factory.Plant;
import com.wooddiamond.factory.net.Network;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.StringTextComponent;

import java.util.List;

public class DirectorScreen extends Screen {
    private static final int W = 320, H = 220;
    private Network.Snapshot snapshot;
    private int tab;
    private int timer;

    public DirectorScreen(Network.Snapshot snapshot) {
        super(new StringTextComponent("Компьютер директора"));
        this.snapshot = snapshot;
    }

    void update(Network.Snapshot next) {
        snapshot = next;
    }

    @Override
    protected void init() {
        int left = (width - W) / 2, top = (height - H) / 2;
        Plant.Tab[] tabs = Plant.Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            Button button = addButton(new Button(left + 4 + (i % 3) * 105, top + 18 + (i / 3) * 22, 102, 20,
                    new StringTextComponent(tabs[i].title), b -> {
                tab = index;
                buttons.clear();
                children.clear();
                init();
            }));
            button.active = i != tab;
        }
        if (tabs[tab] == Plant.Tab.PRODUCTION || tabs[tab] == Plant.Tab.WAREHOUSE) {
            addButton(new Button(left + 4, top + H - 22, 150, 20, new StringTextComponent("Заказать фуру с сырьём"),
                    b -> Network.sendAction(new Network.Action(snapshot.computer, "delivery", 0))));
        }
        if (tabs[tab] == Plant.Tab.SETTINGS) {
            int y = top + 140;
            action(left + 4, y, "Медленнее", "speed", 20);
            action(left + 82, y, "Быстрее", "speed", -20);
            action(left + 164, y, "Линии -", "lines", -1);
            action(left + 242, y, "Линии +", "lines", 1);
            action(left + 4, y + 22, "Брак -", "defect", -1);
            action(left + 82, y + 22, "Брак +", "defect", 1);
            action(left + 164, y + 22, "Цена -", "price", -1);
            action(left + 242, y + 22, "Цена +", "price", 1);
            action(left + 4, y + 44, "Пуск/стоп", "enabled", 0);
            action(left + 164, y + 44, "+ ряд склада", "expand", 0);
        }
    }

    private void action(int x, int y, String label, String setting, int delta) {
        addButton(new Button(x, y, 74, 20, new StringTextComponent(label),
                b -> Network.sendAction(new Network.Action(snapshot.computer, setting, delta))));
    }

    @Override
    public void tick() {
        if (++timer % 20 == 0) Network.sendAction(new Network.Action(snapshot.computer, "refresh", 0));
    }

    @Override
    public void render(MatrixStack stack, int mouseX, int mouseY, float partial) {
        renderBackground(stack);
        int left = (width - W) / 2, top = (height - H) / 2;
        fill(stack, left, top, left + W, top + H, 0xE0202020);
        font.draw(stack, "ООО «Деревянный алмаз»", left + 6, top + 6, 0xE8C070);
        List<String> lines = snapshot.tabs.get(tab);
        int max = tab == Plant.Tab.SETTINGS.ordinal() ? 8 : 11;
        for (int i = 0; i < lines.size() && i < max; i++) {
            String line = i == max - 1 && lines.size() > max ? "... и ещё " + (lines.size() - i) : lines.get(i);
            font.draw(stack, line, left + 8, top + 66 + i * 11, 0xFFFFFF);
        }
        super.render(stack, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false; // производство не должно замирать, пока открыт компьютер
    }
}
