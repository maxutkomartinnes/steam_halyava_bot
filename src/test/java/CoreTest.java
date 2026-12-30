import com.wooddiamond.factory.core.Blueprint;
import com.wooddiamond.factory.core.Blueprint.Cell;
import com.wooddiamond.factory.core.Blueprint.Pos;
import com.wooddiamond.factory.core.ProductionEngine;
import com.wooddiamond.factory.core.Truck;

import java.util.*;

/** Тесты без сторонних библиотек: javac + java CoreTest. */
public class CoreTest {
    static int checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    static final class Fake implements ProductionEngine.Inventories {
        int planks, sticks, goodCap = 1000, defectCap = 1000, good, bad;

        public boolean hasMaterials(int p, int s) { return planks >= p && sticks >= s; }

        public boolean takeMaterials(int p, int s) {
            if (!hasMaterials(p, s)) return false;
            planks -= p;
            sticks -= s;
            return true;
        }

        public int freeSlots(boolean d) { return d ? defectCap - bad : goodCap - good; }

        public boolean deliver(boolean d) {
            if (freeSlots(d) <= 0) return false;
            if (d) bad++; else good++;
            return true;
        }
    }

    static void run(ProductionEngine e, Fake f, int ticks) {
        Random r = new Random(1);
        for (int i = 0; i < ticks; i++) e.tick(f, r);
    }

    static void engine() {
        ProductionEngine e = new ProductionEngine();
        Fake f = new Fake();
        run(e, f, 500);
        check(f.good + f.bad == 0 && e.status == ProductionEngine.Status.NO_MATERIALS, "из воздуха ничего");

        f.planks = 31;
        f.sticks = 100;
        run(e, f, 5000);
        check(e.total() == 10 && f.good + f.bad == 10, "10 кирок из 31 доски");
        check(f.planks == 1 && f.sticks == 80, "списано ровно");

        e = new ProductionEngine();
        e.defectPercent = 0;
        f = new Fake();
        f.planks = f.sticks = 10000;
        f.goodCap = 7;
        run(e, f, 5000);
        check(f.good == 7 && e.jobs.isEmpty(), "стоп у полного склада без застрявших заданий");
        check(e.status == ProductionEngine.Status.WAREHOUSE_FULL, "статус склада");
        check(f.planks == 10000 - 21, "при полном складе сырьё не тратится");
        f.goodCap = 9;
        run(e, f, 1000);
        check(f.good == 9, "возобновление");

        e = new ProductionEngine();
        e.defectPercent = 100;
        f = new Fake();
        f.planks = f.sticks = 100;
        f.defectCap = 3;
        run(e, f, 3000);
        check(f.bad == 3 && f.good == 0 && e.status == ProductionEngine.Status.DEFECT_FULL, "брак отдельно");

        // Сохранение в середине цикла не теряет и не удваивает предметы.
        e = new ProductionEngine();
        e.lines = 5;
        f = new Fake();
        f.planks = 300;
        f.sticks = 200;
        Random r = new Random(7);
        for (int i = 0; i < 20000; i++) {
            e.tick(f, r);
            if (i % 37 == 0) e = ProductionEngine.load(e.save());
        }
        check(f.good + f.bad == 100 && e.total() == 100, "инвариант после перезагрузок: " + e.total());

        // Больше линий — выше производительность.
        long one = throughput(1), four = throughput(4);
        check(four >= one * 3, "линии: " + one + " -> " + four);

        e = new ProductionEngine();
        e.enabled = false;
        f = new Fake();
        f.planks = f.sticks = 100;
        run(e, f, 1000);
        check(f.planks == 100 && e.status == ProductionEngine.Status.STOPPED, "stop");
    }

    static long throughput(int lines) {
        ProductionEngine e = new ProductionEngine();
        e.lines = lines;
        Fake f = new Fake();
        f.planks = f.sticks = 100000;
        run(e, f, 2000);
        return e.total();
    }

    static boolean passable(Blueprint b, int x, int y, int z) {
        Cell c = b.cells.get(new Pos(x, y, z));
        if (c == null) return true;
        String n = c.block;
        return n.equals("minecraft:air") || n.endsWith("_sign") || n.endsWith("door") || n.equals(Blueprint.SEC_DOOR)
                || n.endsWith("carpet") || n.equals(Blueprint.CAMERA);
    }

    static boolean solid(Blueprint b, int x, int y, int z) {
        Cell c = b.cells.get(new Pos(x, y, z));
        return c != null && !passable(b, x, y, z);
    }

    /** Обход по клеткам: шаг по горизонтали, подъём/спуск на 1 блок. */
    static Set<Pos> reachable(Blueprint b, Pos start) {
        Set<Pos> seen = new HashSet<>();
        Deque<Pos> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start);
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            Pos p = q.poll();
            for (int[] s : d) {
                for (int dy = -1; dy <= 1; dy++) {
                    int x = p.x + s[0], y = p.y + dy, z = p.z + s[1];
                    if (x < -2 || x > Blueprint.MAX_X + 2 || z < -3 || z > Blueprint.MAX_Z + 2 || y < 1) continue;
                    if (!passable(b, x, y, z) || !passable(b, x, y + 1, z)) continue;
                    if (!(solid(b, x, y - 1, z) || y == 1)) continue;
                    if (dy == 1 && !passable(b, p.x, p.y + 2, p.z)) continue;
                    Pos n = new Pos(x, y, z);
                    if (seen.add(n)) q.add(n);
                }
            }
        }
        return seen;
    }

    static boolean nextTo(Set<Pos> seen, Pos t) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int dy = -1; dy <= 0; dy++)
                    if (Math.abs(dx) + Math.abs(dz) <= 2 && seen.contains(new Pos(t.x + dx, t.y + dy, t.z + dz))) return true;
        return false;
    }

    static void blueprint() {
        Blueprint b = Blueprint.create(Blueprint.BASE_CHESTS);
        check(b.warehouseChests.size() == 32, "32 сундука: " + b.warehouseChests.size());
        check(Blueprint.create(Blueprint.MAX_CHESTS).warehouseChests.size() == 64, "расширение до 64");
        check(new HashSet<>(Blueprint.create(64).warehouseChests).containsAll(b.warehouseChests), "старые на местах");
        check(Blueprint.create(32).cells.keySet().equals(b.cells.keySet()), "детерминированность");
        check(b.securityDoors.size() == 3, "3 защищённые двери");
        check(b.intakeChests.size() > 0 && b.defectChests.size() > 0 && b.controller != null, "роли");

        for (Map.Entry<Pos, Cell> e : Blueprint.create(64).cells.entrySet()) {
            Pos p = e.getKey();
            check(p.x >= Blueprint.MIN_X && p.x <= Blueprint.MAX_X && p.z >= Blueprint.MIN_Z && p.z <= Blueprint.MAX_Z
                    && p.y >= 0 && p.y <= Blueprint.MAX_Y, "границы " + p);
        }
        for (Map.Entry<Pos, Cell> e : b.cells.entrySet()) {
            Pos p = e.getKey();
            Cell c = e.getValue();
            String facing = c.props.get("facing");
            if (c.block.endsWith("wall_sign") || c.block.equals(Blueprint.CAMERA)) {
                int t = Blueprint.turnsFor(facing);
                Pos f = Blueprint.rotate(0, 0, 1, t);
                check(solid(b, p.x - f.x, p.y, p.z - f.z), "нет опоры: " + c.block + " " + p);
            }
            if ("lower".equals(c.props.get("half"))) {
                check(solid(b, p.x, p.y - 1, p.z), "дверь без пола " + p);
                check(b.cells.get(new Pos(p.x, p.y + 1, p.z)).block.equals(c.block), "половинки двери " + p);
            }
        }
        for (Blueprint.Worker w : b.workers) {
            check(!solid(b, w.pos.x, w.pos.y, w.pos.z) && !solid(b, w.pos.x, w.pos.y + 1, w.pos.z), "житель в блоке " + w.role);
            check(solid(b, w.pos.x, w.pos.y - 1, w.pos.z), "житель в воздухе " + w.role);
        }
        for (Blueprint.Hanging h : b.hangings) {
            Pos f = Blueprint.rotate(0, 0, 1, Blueprint.turnsFor(h.facing));
            check(!solid(b, h.pos.x, h.pos.y, h.pos.z), "рамка в блоке " + h.pos);
            check(solid(b, h.pos.x - f.x, h.pos.y, h.pos.z - f.z), "рамка без стены " + h.pos);
        }

        Set<Pos> seen = reachable(b, new Pos(Blueprint.ENTRANCE_X, 1, -2));
        check(seen.contains(new Pos(Blueprint.ENTRANCE_X, 1, 2)), "вход в холл");
        for (Pos p : b.securityDoors) check(seen.contains(p), "дойти до двери " + p);
        check(nextTo(seen, b.controller), "дойти до пульта");
        for (Pos p : b.intakeChests) check(nextTo(seen, p), "сундук приёмки " + p);
        for (Pos p : b.defectChests) check(nextTo(seen, p), "сундук брака " + p);
        for (Pos p : Blueprint.create(64).warehouseChests) check(nextTo(reachable(Blueprint.create(64), new Pos(30, 1, -2)), p), "сундук склада " + p);
        check(nextTo(seen, new Pos(6, 12, 9)), "дойти до компьютера директора");

        // Без открытия защищённых дверей внутрь не попасть.
        Blueprint locked = Blueprint.create(Blueprint.BASE_CHESTS);
        for (Pos d : locked.securityDoors) {
            locked.cells.put(d, b.cells.get(new Pos(0, 1, 0)));
            locked.cells.put(new Pos(d.x, d.y + 1, d.z), b.cells.get(new Pos(0, 1, 0)));
        }
        Set<Pos> outside = reachable(locked, new Pos(Blueprint.ENTRANCE_X, 1, -2));
        check(!nextTo(outside, locked.controller), "цех закрыт");
        check(!outside.contains(new Pos(8, 11, 6)), "кабинет закрыт");
        check(!outside.contains(new Pos(30, 1, 5)), "склад закрыт");
        check(seen.contains(new Pos(8, 11, 6)), "кабинет доступен через двери");

        for (int t = 0; t < 4; t++) {
            Pos fwd = Blueprint.rotate(0, 0, 1, t);
            Pos back = Blueprint.rotate(Blueprint.rotate(new Pos(3, 2, 7), t), 4 - t);
            check(back.equals(new Pos(3, 2, 7)), "обратный поворот");
            String f = Blueprint.rotate("south", t);
            check(Blueprint.rotate(0, 0, 1, Blueprint.turnsFor(f)).equals(fwd), "поворот facing");
        }
    }

    static boolean transparent(Cell c) {
        if (c == null) return true;
        String n = c.block;
        return n.equals("minecraft:air") || n.contains("glass") || n.equals(Blueprint.SEC_GLASS) || n.endsWith("door")
                || n.equals(Blueprint.SEC_DOOR) || n.endsWith("_sign") || n.endsWith("chest") || n.endsWith("carpet")
                || n.endsWith("fence") || n.endsWith("pressure_plate") || n.endsWith("lectern") || n.endsWith("hopper")
                || n.endsWith("flower_pot") || n.equals(Blueprint.CAMERA);
    }

    static boolean fullFloor(Cell c) {
        return c != null && !transparent(c) && !c.block.endsWith("_slab") && !c.block.endsWith("_stairs")
                && !c.block.endsWith("sea_lantern");
    }

    /** Свет от блоков: -1 за шаг; монстры появляются при 7 и ниже. */
    static void lighting() {
        Blueprint b = Blueprint.create(Blueprint.MAX_CHESTS);
        Map<Pos, Integer> light = new HashMap<>();
        Deque<Pos> q = new ArrayDeque<>();
        b.cells.forEach((p, c) -> {
            if (c.block.endsWith("sea_lantern")) {
                light.put(p, 15);
                q.add(p);
            }
        });
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            Pos p = q.poll();
            int next = light.get(p) - 1;
            for (int[] s : d) {
                Pos n = new Pos(p.x + s[0], p.y + s[1], p.z + s[2]);
                if (next > 0 && transparent(b.cells.get(n)) && light.getOrDefault(n, 0) < next) {
                    light.put(n, next);
                    q.add(n);
                }
            }
        }
        List<String> dark = new ArrayList<>();
        int[][] rooms = {{1, 15, 1, 13}, {21, 39, 1, 27}};
        for (int[] r : rooms)
            for (int x = r[0]; x <= r[1]; x++)
                for (int z = r[2]; z <= r[3]; z++)
                    for (int y = 1; y <= (r[0] == 1 ? 14 : 4); y++) {
                        Cell here = b.cells.get(new Pos(x, y, z));
                        boolean free = here == null || here.block.equals("minecraft:air") || here.block.endsWith("carpet");
                        if (free && transparent(b.cells.get(new Pos(x, y + 1, z))) && fullFloor(b.cells.get(new Pos(x, y - 1, z)))
                                && light.getOrDefault(new Pos(x, y, z), 0) <= 7) dark.add(new Pos(x, y, z).toString());
                    }
        check(dark.isEmpty(), "dark " + dark.size() + ": " + dark);
    }

    static void truck() {
        check(Truck.headX(0) == Truck.START_X && Truck.headX(Truck.UNLOAD_TICK) == Truck.STOP_X, "маршрут фуры");
        Blueprint b = Blueprint.create(Blueprint.MAX_CHESTS);
        for (int t = 0; t < Truck.TOTAL; t++)
            for (Pos p : Truck.cells(Truck.headX(t)).keySet()) check(!b.cells.containsKey(p), "фура врезалась " + p);
    }

    public static void main(String[] args) {
        engine();
        blueprint();
        lighting();
        truck();
        System.out.println("OK: " + checks + " проверок");
    }
}
