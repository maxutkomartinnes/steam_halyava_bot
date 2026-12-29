package com.wooddiamond.factory;

import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.StringNBT;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;

/** Пародийная игровая документация. Никаких настоящих номеров, печатей и подписей. */
public final class Books {
    private static final String NOTICE = "\n\n§oВымышленный игровой документ. Не имеет юридической силы.";
    // Название книги ограничено 32 символами.
    private static final String[] TITLES = {"Регистрационные сведения", "Устав предприятия", "Покупателям"};
    private static final String[][] PAGES = {
            {"§lРЕГИСТРАЦИОННЫЕ СВЕДЕНИЯ§r\n\nООО «Деревянный алмаз» имени Максима Пилца." + NOTICE,
                    "Статус: зарегистрированное вымышленное предприятие в мире Minecraft.\n\nДеятельность: производство и реализация деревянных кирок.\n\nМестонахождение: деревня Minecraft."},
            {"§lУСТАВ§r\n\n1. Главная продукция — деревянная кирка.\n2. Основной материал — древесина." + NOTICE,
                    "3. Каждая кирка учитывается.\n4. Готовая продукция отправляется на склад.\n5. Директор — Максим Пилц.\n6. Алмазы в названии не являются обещанием."},
            {"§lПОКУПАТЕЛЯМ§r\n\nООО «Деревянный алмаз»\n\nПродукция: деревянная кирка." + NOTICE,
                    "Условия: цена в изумрудах указана в учёте предприятия. Сделка — по договорённости с директором.\n\nСклад: отдельное здание рядом с заводом.",
                    "Контакты: ресепшен на первом этаже завода.\n\nОбратная связь: табличка, сундук или крик через всю деревню."}
    };

    public static ItemStack written(int index) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundNBT tag = new CompoundNBT();
        tag.putString("title", TITLES[index]);
        tag.putString("author", "Деревянный алмаз");
        tag.putBoolean("resolved", true);
        ListNBT pages = new ListNBT();
        for (String page : PAGES[index]) pages.add(StringNBT.valueOf(ITextComponent.Serializer.toJson(new StringTextComponent(page))));
        tag.put("pages", pages);
        book.setTag(tag);
        return book;
    }

    private Books() {}
}
