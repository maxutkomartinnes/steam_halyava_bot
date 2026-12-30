package com.wooddiamond.factory.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Детерминированный чертёж завода в локальных координатах.
 * Считается, что игрок смотрит на "south" (+z); поворот делает {@link #rotate}.
 * y = 0 — уровень пола первого этажа.
 */
public final class Blueprint {
    public static final int MIN_X = 0, MAX_X = 40, MIN_Z = -1, MAX_Z = 28, MAX_Y = 16;
    public static final int ENTRANCE_X = 8;
    public static final int WAREHOUSE_X = 20;
    public static final int BASE_CHESTS = 32;
    public static final int MAX_CHESTS = 64;

    /** Семантические блоки: конкретный тип зависит от наличия SecurityCraft. */
    public static final String SEC_WALL = "@wall", SEC_GLASS = "@glass", SEC_DOOR = "@door", CAMERA = "@camera";

    public static final class Pos {
        public final int x, y, z;

        public Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Pos)) return false;
            Pos p = (Pos) o;
            return x == p.x && y == p.y && z == p.z;
        }

        @Override
        public int hashCode() {
            return (x * 31 + y) * 31 + z;
        }

        @Override
        public String toString() {
            return "(" + x + "," + y + "," + z + ")";
        }
    }

    public static final class Cell {
        public final String block;
        public final Map<String, String> props = new LinkedHashMap<>();
        public String[] sign;
        public int book = -1;

        Cell(String block, String... keyValues) {
            this.block = block;
            for (String kv : keyValues) {
                String[] p = kv.split("=");
                props.put(p[0], p[1]);
            }
        }
    }

    public static final class Worker {
        public final Pos pos;
        public final String role, profession, facing;

        Worker(Pos pos, String role, String profession, String facing) {
            this.pos = pos;
            this.role = role;
            this.profession = profession;
            this.facing = facing;
        }
    }

    public static final class Hanging {
        public final Pos pos;
        public final String facing, kind, data;

        Hanging(Pos pos, String facing, String kind, String data) {
            this.pos = pos;
            this.facing = facing;
            this.kind = kind;
            this.data = data;
        }
    }

    public final Map<Pos, Cell> cells = new LinkedHashMap<>();
    public final List<Worker> workers = new ArrayList<>();
    public final List<Hanging> hangings = new ArrayList<>();
    public final List<Pos> intakeChests = new ArrayList<>();
    public final List<Pos> defectChests = new ArrayList<>();
    public final List<Pos> warehouseChests = new ArrayList<>();
    public final List<Pos> securityDoors = new ArrayList<>();
    public Pos controller;

    private Cell set(int x, int y, int z, String block, String... props) {
        Cell c = new Cell(block, props);
        cells.put(new Pos(x, y, z), c);
        return c;
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block, String... props) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) set(x, y, z, block, props);
    }

    private void walls(int x1, int x2, int z1, int z2, int y1, int y2, String block) {
        fill(x1, y1, z1, x2, y2, z1, block);
        fill(x1, y1, z2, x2, y2, z2, block);
        fill(x1, y1, z1, x1, y2, z2, block);
        fill(x2, y1, z1, x2, y2, z2, block);
    }

    private void door(int x, int y, int z, String block, String facing) {
        set(x, y, z, block, "half=lower", "facing=" + facing, "hinge=left", "open=false");
        set(x, y + 1, z, block, "half=upper", "facing=" + facing, "hinge=left", "open=false");
        if (block.equals(SEC_DOOR)) securityDoors.add(new Pos(x, y, z));
    }

    private void sign(int x, int y, int z, String facing, String... lines) {
        set(x, y, z, "minecraft:oak_wall_sign", "facing=" + facing).sign = lines;
    }

    private void chest(int x, int y, int z, String facing, List<Pos> role) {
        set(x, y, z, "minecraft:chest", "facing=" + facing);
        role.add(new Pos(x, y, z));
    }

    private void worker(int x, int y, int z, String role, String profession, String facing) {
        workers.add(new Worker(new Pos(x, y, z), role, profession, facing));
    }

    private void lamp(int x, int y, int z) {
        set(x, y, z, "minecraft:sea_lantern");
    }

    private void sofa(int x, int y, int z, int length, String facing) {
        for (int i = 0; i < length; i++) set(x, y, z + i, "minecraft:red_wool");
    }

    private void table(int x, int y, int z) {
        set(x, y, z, "minecraft:oak_fence");
        set(x, y + 1, z, "minecraft:oak_pressure_plate");
    }

    /** Лестница шириной 2 вдоль +z: поднимает с этажа base на base + 5. */
    private void stairs(int x, int base, int z) {
        for (int i = 0; i < 5; i++) {
            for (int dx = 0; dx < 2; dx++) {
                if (i < 4) set(x + dx, base + 5, z + i, "minecraft:air");
                set(x + dx, base + 1 + i, z + i, "minecraft:spruce_stairs", "facing=south", "half=bottom");
            }
        }
    }

    public static Blueprint create(int warehouseChests) {
        Blueprint b = new Blueprint();
        b.mainBuilding();
        b.groundFloor();
        b.productionFloor();
        b.office();
        b.warehouse(warehouseChests);
        b.floorLamps();
        return b;
    }

    /** Лампы в полу: без них внутри темнее 8 и спавнятся монстры. */
    private void floorLamps() {
        for (int y : new int[]{0, 5, 10})
            for (int x : new int[]{3, 8, 13})
                for (int z : new int[]{2, 7, 12}) floorLamp(x, y, z);
        // Частая сетка на складе, чтобы было по-настоящему светло.
        for (int x : new int[]{22, 26, 30, 34, 38})
            for (int z : new int[]{2, 6, 10, 14, 18, 22, 26}) floorLamp(x, 0, z);
        for (int x = WAREHOUSE_X + 2; x < MAX_X; x += 4)
            for (int z = 2; z < MAX_Z; z += 4) floorLamp(x, 6, z);
        // Углы тамбуров за защищёнными стенами.
        floorLamp(1, 5, 1);
        floorLamp(1, 5, 9);
        floorLamp(15, 10, 1);
        floorLamp(15, 10, 9);
        for (int x : new int[]{23, 27, 33, 37})
            for (int z : new int[]{3, 8, 13, 18, 23, 26}) floorLamp(x, 0, z);
    }

    /** Заменяет только сплошной пол: проёмы лестниц и ступени не трогает. */
    private void floorLamp(int x, int y, int z) {
        Cell c = cells.get(new Pos(x, y, z));
        if (c != null && (c.block.equals("minecraft:stone_bricks") || c.block.equals("minecraft:polished_andesite")
                || c.block.equals("minecraft:oak_planks") || c.block.equals("minecraft:smooth_stone")
                || c.block.equals("minecraft:yellow_concrete") || c.block.equals("minecraft:spruce_planks"))) lamp(x, y, z);
    }

    private void mainBuilding() {
        fill(0, 0, 0, 16, 0, 14, "minecraft:stone_bricks");
        fill(1, 0, 1, 15, 0, 13, "minecraft:polished_andesite");
        for (int floor = 0; floor < 3; floor++) {
            int y = floor * 5;
            walls(0, 16, 0, 14, y + 1, y + 4, "minecraft:stone_bricks");
            fill(0, y + 5, 0, 16, y + 5, 14, floor == 2 ? "minecraft:stone_bricks" : "minecraft:oak_planks");
            int[][] corners = {{0, 0}, {16, 0}, {0, 14}, {16, 14}};
            for (int[] c : corners) fill(c[0], y + 1, c[1], c[0], y + 5, c[1], "minecraft:dark_oak_log");
            String glass = floor == 2 ? SEC_GLASS : "minecraft:glass_pane";
            int top = floor == 2 ? y + 4 : y + 3;
            for (int x : new int[]{2, 3, 4, 12, 13, 14}) {
                fill(x, y + 2, 0, x, top, 0, glass);
                fill(x, y + 2, 14, x, top, 14, glass);
            }
            for (int z : new int[]{10, 11, 12}) {
                fill(0, y + 2, z, 0, top, z, glass);
                fill(16, y + 2, z, 16, top, z, glass);
            }
            for (int x : new int[]{5, 11}) for (int z : new int[]{4, 10}) lamp(x, y + 5, z);
            lamp(2, y + 5, 11);
            lamp(14, y + 5, 11);
        }
        // Парапет крыши
        walls(0, 16, 0, 14, 16, 16, "minecraft:stone_brick_slab");

        door(ENTRANCE_X, 1, 0, "minecraft:oak_door", "south");
        set(ENTRANCE_X, 0, -1, "minecraft:stone_bricks");
        sign(6, 4, -1, "north", "", "ООО", "ДЕРЕВЯННЫЙ", "");
        sign(7, 4, -1, "north", "", "ДЕРЕВЯННЫЙ", "АЛМАЗ", "");
        sign(8, 4, -1, "north", "ООО", "ДЕРЕВЯННЫЙ", "АЛМАЗ", "");
        sign(9, 4, -1, "north", "", "ИМЕНИ", "МАКСИМА", "ПИЛЦА");
        sign(10, 4, -1, "north", "", "ЗАВОД", "КИРОК", "");
        sign(8, 3, -1, "north", "ИМЕНИ", "МАКСИМА", "ПИЛЦА", "");
    }

    private void groundFloor() {
        stairs(1, 0, 3);
        sign(3, 2, 1, "south", "", "ЛЕСТНИЦА", "В ЦЕХ", "<-");

        // Ресепшен и администратор
        fill(6, 1, 9, 10, 1, 9, "minecraft:dark_oak_planks");
        fill(6, 2, 9, 10, 2, 9, "minecraft:dark_oak_slab");
        worker(8, 1, 11, "Администратор", "librarian", "north");
        sign(8, 3, 13, "north", "", "РЕСЕПШЕН", "Деревянный", "алмаз");

        // Зона ожидания
        sofa(15, 1, 8, 3, "west");
        table(13, 1, 9);
        sign(15, 3, 9, "west", "", "ЗОНА", "ОЖИДАНИЯ", "");

        // Уголок покупателя
        fill(13, 1, 1, 15, 3, 1, "minecraft:bookshelf");
        fill(15, 1, 2, 15, 3, 4, "minecraft:bookshelf");
        table(13, 1, 3);
        set(12, 1, 2, "minecraft:lectern", "facing=south").book = 0;
        set(12, 1, 4, "minecraft:lectern", "facing=west").book = 1;
        set(14, 1, 5, "minecraft:lectern", "facing=north").book = 2;
        sign(12, 3, 1, "south", "УГОЛОК", "ПОКУПАТЕЛЯ", "Документы", "(вымышленные)");
        hangings.add(new Hanging(new Pos(11, 2, 1), "south", "frame", "book0"));
        hangings.add(new Hanging(new Pos(10, 2, 1), "south", "frame", "book1"));
        hangings.add(new Hanging(new Pos(14, 2, 5), "north", "frame", "quill"));
        // опора для рамки с книгой и пером
        fill(14, 1, 6, 14, 3, 6, "minecraft:bookshelf");

        sign(6, 2, 1, "south", "ИНФОРМАЦИЯ", "Производим", "деревянные", "кирки 24/7");
        set(4, 4, 1, CAMERA, "facing=south");
        set(12, 4, 13, CAMERA, "facing=north");
    }

    private void productionFloor() {
        // Защищённый тамбур у лестницы
        fill(3, 6, 1, 3, 9, 9, SEC_WALL);
        fill(1, 6, 10, 3, 9, 10, SEC_WALL);
        door(3, 6, 8, SEC_DOOR, "west");
        sign(4, 7, 7, "east", "", "ПРОИЗВОДСТВО", "Доступ по", "паролю");
        stairs(14, 5, 3);

        // Участок 1: приёмка сырья
        for (int x = 5; x <= 9; x++) chest(x, 6, 1, "south", intakeChests);
        set(10, 6, 1, "wooddiamond:intake_station", "facing=south");
        set(11, 6, 1, "wooddiamond:delivery_terminal", "facing=south");
        sign(11, 7, 1, "south", "", "КНОПКА", "ЗАКАЗА ФУРЫ", "");
        sign(7, 8, 1, "south", "УЧАСТОК №1", "ПРИЁМКА", "доски и палки", "сюда!");
        worker(8, 6, 3, "Заготовщик сырья", "toolsmith", "north");

        // Участок 2: подготовка
        set(5, 6, 5, "wooddiamond:prep_station", "facing=north");
        set(6, 6, 5, "minecraft:crafting_table");
        sign(4, 7, 5, "east", "УЧАСТОК №2", "ПОДГОТОВКА", "материалов", "");
        worker(5, 6, 6, "Подготовщик", "fletcher", "north");

        // Участок 3: изготовление (по станку на линию)
        for (int i = 0; i < ProductionEngine.MAX_LINES; i++) {
            set(5 + i * 2, 6, 9, "wooddiamond:assembly_station", "facing=north");
            worker(5 + i * 2, 6, 10, "Рабочий, линия " + (i + 1), "toolsmith", "north");
        }
        sign(8, 8, 13, "north", "УЧАСТОК №3", "ИЗГОТОВЛЕНИЕ", "деревянных", "кирок");

        // Участок 4: контроль качества
        set(9, 6, 5, "wooddiamond:qc_station", "facing=north");
        chest(10, 6, 5, "north", defectChests);
        chest(11, 6, 5, "north", defectChests);
        sign(12, 7, 1, "south", "УЧАСТОК №4", "КОНТРОЛЬ", "качества", "брак в сундуки");
        worker(9, 6, 6, "Контролёр качества", "cartographer", "north");

        // Участок 5: отправка на склад
        set(15, 6, 9, "wooddiamond:shipping_station", "facing=west");
        set(15, 6, 10, "minecraft:hopper", "facing=east");
        set(15, 6, 11, "minecraft:barrel", "facing=up");
        sign(15, 8, 11, "west", "УЧАСТОК №5", "ОТПРАВКА", "на склад", "->");
        worker(14, 6, 10, "Кладовщик отправки", "shepherd", "east");

        controller = new Pos(12, 6, 13);
        set(12, 6, 13, "wooddiamond:production_controller", "facing=north");
        sign(11, 7, 13, "north", "ПУЛЬТ", "ПРОИЗВОДСТВА", "не ломать", "");
        set(4, 9, 13, CAMERA, "facing=north");
        set(12, 9, 1, CAMERA, "facing=south");
    }

    private void office() {
        fill(13, 11, 1, 13, 14, 9, SEC_WALL);
        fill(13, 11, 10, 15, 14, 10, SEC_WALL);
        door(13, 11, 8, SEC_DOOR, "east");
        sign(12, 12, 7, "west", "", "ДИРЕКТОР", "Максим Пилц", "");

        fill(4, 11, 4, 8, 11, 8, "minecraft:red_carpet");
        fill(4, 11, 9, 8, 11, 9, "minecraft:dark_oak_planks");
        set(6, 12, 9, "wooddiamond:director_computer", "facing=north");
        set(4, 12, 9, "minecraft:flower_pot");
        set(6, 11, 11, "minecraft:dark_oak_stairs", "facing=south", "half=bottom");
        fill(1, 11, 4, 1, 13, 8, "minecraft:bookshelf");
        fill(1, 11, 1, 2, 12, 1, "minecraft:barrel", "facing=south");
        set(11, 11, 12, "minecraft:lectern", "facing=north").book = 1;
        chest(10, 11, 1, "south", new ArrayList<Pos>());
        sign(8, 13, 1, "south", "", "ООО Деревянный", "алмаз", "");
        hangings.add(new Hanging(new Pos(5, 13, 1), "south", "painting", "minecraft:wanderer"));
        hangings.add(new Hanging(new Pos(7, 12, 1), "south", "painting", "minecraft:kebab"));
        hangings.add(new Hanging(new Pos(9, 12, 1), "south", "frame", "book0"));
        hangings.add(new Hanging(new Pos(11, 12, 1), "south", "frame", "pickaxe"));
        set(3, 14, 13, CAMERA, "facing=north");
    }

    private void warehouse(int chestCount) {
        int x1 = WAREHOUSE_X, x2 = MAX_X;
        fill(x1, 0, 0, x2, 0, MAX_Z, "minecraft:smooth_stone");
        walls(x1, x2, 0, MAX_Z, 1, 5, SEC_WALL);
        fill(x1, 6, 0, x2, 6, MAX_Z, "minecraft:spruce_planks");
        for (int x = x1 + 4; x < x2; x += 6) for (int z = 3; z < MAX_Z; z += 5) lamp(x, 6, z);
        for (int z = 4; z < MAX_Z; z += 4) {
            fill(x1, 3, z, x1, 4, z, SEC_GLASS);
            fill(x2, 3, z, x2, 4, z, SEC_GLASS);
        }
        int mid = 30;
        door(mid, 1, 0, SEC_DOOR, "south");
        sign(mid - 1, 3, -1, "north", "", "СКЛАД ГОТОВОЙ", "ПРОДУКЦИИ", "");
        sign(mid + 1, 3, -1, "north", "", "Вход по", "паролю", "");
        fill(mid - 1, 0, 1, mid + 1, 0, MAX_Z - 1, "minecraft:polished_andesite");

        // Зона разгрузки
        fill(x1 + 1, 0, 1, mid - 2, 0, 4, "minecraft:yellow_concrete");
        set(x1 + 1, 1, 1, "minecraft:barrel", "facing=up");
        set(x1 + 2, 1, 1, "minecraft:barrel", "facing=up");
        set(x1 + 1, 1, 2, "minecraft:barrel", "facing=up");
        set(x1 + 5, 1, 1, "wooddiamond:delivery_terminal", "facing=south");
        sign(x1 + 5, 2, 1, "south", "", "КНОПКА", "ЗАКАЗА ФУРЫ", "");
        sign(x1 + 4, 2, 1, "south", "", "ЗОНА", "РАЗГРУЗКИ", "");
        worker(mid - 3, 1, 3, "Кладовщик склада", "leatherworker", "east");
        sign(x2 - 4, 2, 1, "south", "ХРАНЕНИЕ", "деревянных", "кирок", "");

        // Ряды сундуков: 8 рядов по 8 сундуков, по 4 с каждой стороны прохода
        int n = 0;
        for (int row = 0; row < 8; row++) {
            int z = 7 + row * 2 + (row / 2) * 2;
            // 4 сундука слева и 4 справа от центрального прохода
            for (int i = 0; i < 8 && n < chestCount; i++, n++) {
                chest(i < 4 ? mid - 5 + i : mid + 2 + (i - 4), 1, z, "north", warehouseChests);
            }
            if (row * 8 < chestCount) sign(x1 + 1, 2, z, "east", "", "РЯД " + (row + 1), "кирки", "");
        }
        set(x1 + 1, 4, 14, CAMERA, "facing=east");
        set(x2 - 1, 4, 14, CAMERA, "facing=west");
    }

    /** turns: 0 — игрок смотрит на юг, 1 — запад, 2 — север, 3 — восток. */
    public static Pos rotate(int x, int y, int z, int turns) {
        switch (turns & 3) {
            case 1:
                return new Pos(-z, y, x);
            case 2:
                return new Pos(-x, y, -z);
            case 3:
                return new Pos(z, y, -x);
            default:
                return new Pos(x, y, z);
        }
    }

    public static Pos rotate(Pos p, int turns) {
        return rotate(p.x, p.y, p.z, turns);
    }

    private static final String[] COMPASS = {"south", "west", "north", "east"};

    public static String rotate(String facing, int turns) {
        for (int i = 0; i < 4; i++) if (COMPASS[i].equals(facing)) return COMPASS[(i + turns) & 3];
        return facing;
    }

    public static int turnsFor(String facing) {
        for (int i = 0; i < 4; i++) if (COMPASS[i].equals(facing)) return i;
        return 0;
    }
}
