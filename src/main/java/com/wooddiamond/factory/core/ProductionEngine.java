package com.wooddiamond.factory.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Производственная логика без зависимостей от Minecraft (покрыта тестами).
 * Сырьё списывается при создании задания и "живёт" внутри задания,
 * предмет появляется только в момент успешной укладки в сундук.
 */
public final class ProductionEngine {
    public static final int PLANKS = 3;
    public static final int STICKS = 2;
    public static final int MAX_LINES = 5;
    public static final int MIN_TICKS = 20;
    public static final int MAX_TICKS = 72000;

    public enum Status {
        RUNNING("Работает"), STOPPED("Остановлено"), NO_MATERIALS("Нет сырья"),
        WAREHOUSE_FULL("Склад заполнен"), DEFECT_FULL("Контейнер брака заполнен"), BROKEN("Нет доступа к сундукам");

        public final String title;

        Status(String title) {
            this.title = title;
        }
    }

    public enum Stage {
        PREPARE("Подготовка", 10), ASSEMBLE("Изготовление", 60), CONTROL("Контроль качества", 15), SHIP("Отправка", 15);

        public final String title;
        public final int percent;

        Stage(String title, int percent) {
            this.title = title;
            this.percent = percent;
        }
    }

    /** Доступ к реальным инвентарям. */
    public interface Inventories {
        boolean hasMaterials(int planks, int sticks);

        /** Списывает всё или ничего. */
        boolean takeMaterials(int planks, int sticks);

        int freeSlots(boolean defect);

        /** @return true, только если предмет действительно лёг в инвентарь. */
        boolean deliver(boolean defect);
    }

    public static final class Job {
        public Stage stage = Stage.PREPARE;
        public int ticksLeft;
        public final boolean defective;

        public Job(boolean defective) {
            this.defective = defective;
        }
    }

    public final List<Job> jobs = new ArrayList<>();
    public boolean enabled = true;
    public int ticksPerItem = 100;
    public int lines = 2;
    public int defectPercent = 5;
    public int price = 2;
    public long good;
    public long defective;
    public long planksUsed;
    public long sticksUsed;
    public Status status = Status.RUNNING;

    public long total() {
        return good + defective;
    }

    public double defectRate() {
        return total() == 0 ? 0 : defective * 100.0 / total();
    }

    private int duration(Stage stage) {
        return Math.max(1, ticksPerItem * stage.percent / 100);
    }

    private int inFlight(boolean defect) {
        int n = 0;
        for (Job job : jobs) if (job.defective == defect) n++;
        return n;
    }

    /** Один игровой тик. @return true, если состояние изменилось. */
    public boolean tick(Inventories io, Random random) {
        if (!enabled) {
            status = Status.STOPPED;
            return false;
        }
        boolean changed = false;
        Status blocked = null;
        for (Iterator<Job> it = jobs.iterator(); it.hasNext(); ) {
            Job job = it.next();
            if (job.ticksLeft > 0) {
                job.ticksLeft--;
                changed = true;
            }
            if (job.ticksLeft > 0) continue;
            if (job.stage != Stage.SHIP) {
                job.stage = Stage.values()[job.stage.ordinal() + 1];
                job.ticksLeft = duration(job.stage);
                changed = true;
            } else if (io.deliver(job.defective)) {
                if (job.defective) defective++;
                else good++;
                it.remove();
                changed = true;
            } else {
                blocked = job.defective ? Status.DEFECT_FULL : Status.WAREHOUSE_FULL;
            }
        }

        Status idle = null;
        // Не больше одного нового задания за тик: линии не работают "в унисон".
        if (jobs.size() < lines) {
            // Место резервируется заранее, чтобы задания не застревали перед полным складом.
            if (io.freeSlots(false) <= inFlight(false)) {
                idle = Status.WAREHOUSE_FULL;
            } else if (io.freeSlots(true) <= inFlight(true)) {
                idle = Status.DEFECT_FULL;
            } else if (!io.hasMaterials(PLANKS, STICKS) || !io.takeMaterials(PLANKS, STICKS)) {
                idle = Status.NO_MATERIALS;
            } else {
                Job job = new Job(random.nextInt(100) < defectPercent);
                job.ticksLeft = duration(job.stage);
                jobs.add(job);
                planksUsed += PLANKS;
                sticksUsed += STICKS;
                changed = true;
            }
        }

        if (blocked != null) status = blocked;
        else if (jobs.isEmpty() && idle != null) status = idle;
        else status = Status.RUNNING;
        return changed;
    }

    public String save() {
        StringBuilder sb = new StringBuilder();
        sb.append(enabled ? 1 : 0).append(',').append(ticksPerItem).append(',').append(lines).append(',')
                .append(defectPercent).append(',').append(price).append(',').append(good).append(',')
                .append(defective).append(',').append(planksUsed).append(',').append(sticksUsed);
        for (Job job : jobs) {
            sb.append(';').append(job.stage.name()).append(',').append(job.ticksLeft).append(',').append(job.defective ? 1 : 0);
        }
        return sb.toString();
    }

    public static ProductionEngine load(String text) {
        ProductionEngine e = new ProductionEngine();
        if (text == null || text.isEmpty()) return e;
        String[] parts = text.split(";");
        String[] h = parts[0].split(",");
        e.enabled = h[0].equals("1");
        e.ticksPerItem = Integer.parseInt(h[1]);
        e.lines = Integer.parseInt(h[2]);
        e.defectPercent = Integer.parseInt(h[3]);
        e.price = Integer.parseInt(h[4]);
        e.good = Long.parseLong(h[5]);
        e.defective = Long.parseLong(h[6]);
        e.planksUsed = Long.parseLong(h[7]);
        e.sticksUsed = Long.parseLong(h[8]);
        for (int i = 1; i < parts.length; i++) {
            String[] j = parts[i].split(",");
            Job job = new Job(j[2].equals("1"));
            job.stage = Stage.valueOf(j[0]);
            job.ticksLeft = Integer.parseInt(j[1]);
            e.jobs.add(job);
        }
        return e;
    }
}
