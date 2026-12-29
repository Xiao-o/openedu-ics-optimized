package com.ruoyi.teach.paike;

import com.ruoyi.teach.paike.entity.*;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 遗传算法排课引擎（实验性实现，保留与主排课服务解耦）
 *
 * 优化说明：
 * 1. 修复交叉算子返回原染色体导致交叉失效的问题
 * 2. 迭代未找到 0 冲突解时返回历史最优解，而非空列表
 * 3. 精英数量按 elite 与种群规模动态取值，避免索引越界
 * 4. 初始化任务时约束天数/课时下界，消除整数除法导致的死循环与溢出
 * 5. 配置查询改为 Map 索引，移除控制台调试输出
 */
public class GeneticAlgorithm {
    /**
     * 种群的规模（0-100）
     * 由使用者按经验设定，默认为班级数
     */
    private Integer popsize = 32;
    /**
     * 种群的变异概率
     */
    private Double mutprob = 0.3;
    /**
     * 精英种群的个数
     */
    private Integer elite = 8;
    /**
     * 进化代数（100-500）
     */
    private Integer maxiter = 100;
    /**
     * 所有的种群 每一个种群中存放需要编排的课程列表
     */
    private List<List<Schedule>> population;

    private final Random random = new Random();

    TimeConfig timeConfig;
    List<CourseConfig> courseConfigs;
    List<AdminclassConfig> adminclassConfigs;
    List<TeacherConfig> teacherConfigs;
    List<LessonInfo> lessonInfos;
    List<Schedule> schedules;
    List<String> roomRange;

    private Map<String, AdminclassConfig> adminclassConfigMap = new HashMap<>();
    private Map<String, CourseConfig> courseConfigMap = new HashMap<>();
    private Map<String, TeacherConfig> teacherConfigMap = new HashMap<>();

    public List<Schedule> evolution() {
        initSchedules();
        initPopulation();
        // 记录全局最优（冲突最小）的染色体，保证未收敛到 0 冲突时也有结果返回
        List<Schedule> bestSchedule = new ArrayList<>();
        int bestConflict = Integer.MAX_VALUE;
        for (int i = 0; i < this.maxiter; i++) {
            List<ScheduleScore> scheduleScores = scheduleCost();
            ScheduleScore best = scheduleScores.get(0);
            if (best.getConflict() < bestConflict) {
                bestConflict = best.getConflict();
                bestSchedule = best.getSchedules();
            }
            if (bestConflict == 0) {
                return bestSchedule;
            }
            // 精英种群集合
            List<List<Schedule>> newPopulation = new ArrayList<>();
            for (ScheduleScore score : scheduleScores) {
                newPopulation.add(score.getSchedules());
            }
            while (newPopulation.size() < this.popsize) {
                newPopulation.add(random.nextDouble() < this.mutprob
                        ? mutate(newPopulation)
                        : crossover(newPopulation));
            }
            this.population = newPopulation;
        }
        return bestSchedule.isEmpty() && !population.isEmpty() ? population.get(0) : bestSchedule;
    }

    public void initSchedules() {
        initConfigMaps();
        schedules = new ArrayList<>();
        int weekdaysTotal = timeConfig.getWeekdays();
        for (LessonInfo info : lessonInfos) {
            double hours = info.getLessonHour();
            int remainingWeekdays = weekdaysTotal;
            int guard = 0;
            while (hours > 0 && guard++ < 10000) {
                int weekday = getRandomInt(1.0 * Math.max(1, remainingWeekdays) / hours);
                weekday = Math.max(1, Math.min(weekday, Math.max(1, remainingWeekdays)));
                int hour = 1;
                if (info.getLessonHour() > weekdaysTotal) {
                    hour = getRandomInt(hours * weekday / Math.max(1, remainingWeekdays));
                    hour = Math.max(1, Math.min(hour, (int) Math.ceil(hours)));
                }

                long timeAvailable = (~0L) << (weekday * timeConfig.getTimeOfDay());
                timeAvailable = ~timeAvailable;
                timeAvailable = timeAvailable << Math.max(0, weekdaysTotal - remainingWeekdays) * timeConfig.getTimeOfDay();

                timeAvailable = timeAvailableAndConfig(info, timeAvailable);

                Schedule schedule = new Schedule();
                schedule.setInfo(info);
                schedule.setTimeAvailable(timeAvailable);
                schedule.setHours(hour);
                schedules.add(schedule);
                remainingWeekdays -= weekday;
                hours -= hour;
            }
        }
    }

    private void initConfigMaps() {
        adminclassConfigMap = new HashMap<>();
        courseConfigMap = new HashMap<>();
        teacherConfigMap = new HashMap<>();
        if (adminclassConfigs != null) {
            for (AdminclassConfig c : adminclassConfigs) {
                adminclassConfigMap.put(c.getName(), c);
            }
        }
        if (courseConfigs != null) {
            for (CourseConfig c : courseConfigs) {
                courseConfigMap.put(c.getName(), c);
            }
        }
        if (teacherConfigs != null) {
            for (TeacherConfig c : teacherConfigs) {
                teacherConfigMap.put(c.getName(), c);
            }
        }
    }

    /**
     * 随机初始化不同的种群
     */
    void initPopulation() {
        this.population = new ArrayList<>();
        for (int i = 0; i < this.popsize; i++) {
            List<Schedule> entity = new ArrayList<>();
            List<Schedule> tmps = new ArrayList<>(schedules);
            Map<String, Long> adminclassTimeMap = new HashMap<>();
            Map<String, Long> teacherTimeMap = new HashMap<>();
            while (!tmps.isEmpty()) {
                sortSchedules(tmps, adminclassTimeMap, teacherTimeMap);
                Schedule s = tmps.remove(0);
                Long atime = adminclassTimeMap.getOrDefault(s.getAdminclass(), ~0L);
                Long ttime = teacherTimeMap.getOrDefault(s.getTeacher(), ~0L);
                Schedule tmp = new Schedule(s);
                tmp.setSlot(getRandomSlot(tmp, atime, ttime));
                entity.add(tmp);
                atime = atime & (~tmp.getSlot());
                ttime = ttime & (~tmp.getSlot());
                adminclassTimeMap.put(s.getAdminclass(), atime);
                teacherTimeMap.put(s.getTeacher(), ttime);
            }
            Collections.shuffle(entity);
            Collections.sort(entity, Comparator.comparing(Schedule::getHours).reversed());
            this.population.add(entity);
        }
    }

    private long getRandomSlot(Schedule s, Long atime, Long ttime) {
        long timeAvailable = s.getTimeAvailable() & atime & ttime;
        long slot = getRandomSlot(s, timeAvailable);
        if (slot == 0) {
            timeAvailable = s.getTimeAvailable() & atime;
            slot = getRandomSlot(s, timeAvailable);
        }
        if (slot == 0) {
            slot = getRandomSlot(s);
        }
        return slot;
    }

    private long getRandomSlot(Schedule schedule) {
        return getRandomSlot(schedule, schedule.getTimeAvailable());
    }

    private long getRandomSlot(Schedule schedule, Long timeAvailable) {
        long slot = ~((~0L) << schedule.getHours());
        List<Long> slots = new ArrayList<>();
        for (int i = 0; i < timeConfig.getTimeLength(); i++) {
            if (schedule.getHours() > 1
                    && ((i % timeConfig.getTimeOfDay()) == 3 || (i % timeConfig.getTimeOfDay()) == 6)) {
                continue;
            }
            if ((timeAvailable & slot) == slot) {
                slots.add(slot);
            }
            slot = slot << 1;
        }
        if (slots.isEmpty()) {
            return 0;
        }
        return slots.get(random.nextInt(slots.size()));
    }

    private long timeAvailableAndConfig(LessonInfo info, long timeAvailable) {
        AdminclassConfig adminclassConfig = getAdminclassConfig(info.getAdminclassName());
        timeAvailable = timeAvailable & adminclassConfig.getTime();
        CourseConfig courseConfig = getCourseConfig(info.getCourseName());
        timeAvailable = timeAvailable & courseConfig.getTime();
        TeacherConfig teacherConfig = getTeacherConfig(info.getTeacherName());
        timeAvailable = timeAvailable & teacherConfig.getTime();
        return timeAvailable;
    }

    private AdminclassConfig getAdminclassConfig(String name) {
        AdminclassConfig config = adminclassConfigMap.get(name);
        return config != null ? config : new AdminclassConfig(name, ~0L);
    }

    private CourseConfig getCourseConfig(String courseName) {
        CourseConfig config = courseConfigMap.get(courseName);
        if (config != null) {
            return config;
        }
        config = new CourseConfig(courseName, ~0L);
        courseConfigMap.put(courseName, config);
        if (courseConfigs == null) {
            courseConfigs = new ArrayList<>();
        }
        courseConfigs.add(config);
        return config;
    }

    private TeacherConfig getTeacherConfig(String name) {
        TeacherConfig config = teacherConfigMap.get(name);
        return config != null ? config : new TeacherConfig(name, ~0L);
    }

    private int getRandomInt(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return 0;
        }
        double d = getRandomBool() ? Math.floor(v) : Math.ceil(v);
        return (int) d;
    }

    private boolean getRandomBool() {
        return random.nextInt(2) == 0;
    }

    private void sortSchedules(List<Schedule> schedules, Map<String, Long> adminclassTimeMap, Map<String, Long> teacherTimeMap) {
        schedules.forEach(s -> {
            int weight = s.getHours() * 100;
            Long atime = adminclassTimeMap.getOrDefault(s.getAdminclass(), timeConfig.getTimeAvailable());
            Long ttime = teacherTimeMap.getOrDefault(s.getTeacher(), timeConfig.getTimeAvailable());
            long time = s.getTimeAvailable() & atime & ttime;
            weight += timeConfig.getTimeLength() - PaikeUtil.getOneCount(time);
            s.setWeight(weight);
        });
        schedules.sort(Comparator.comparingInt(Schedule::getWeight).reversed());
    }

    private String getRandomRoom(List<String> roomRange) {
        return roomRange.get(random.nextInt(roomRange.size()));
    }

    private long getRandomSlot() {
        return 1L << random.nextInt(Math.min(63, timeConfig.getTimeLength()));
    }

    /**
     * 计算课表种群的冲突。
     * 冲突检测遵循下面几条规则：
     * 同一个教室在同一个时间只能有一门课。
     * 同一个班级在同一个时间只能有一门课。
     * 同一个教师在同一个时间只能有一门课。
     * 但是对于目前系统中已经将班级、教师、课程拼成了一条教学任务
     * 故只需要满足 同一个教室在同一个时间 只能有一各教学任务
     *
     * @return 按冲突数升序排列的精英种群
     */
    List<ScheduleScore> scheduleCost() {
        List<ScheduleScore> scheduleScores = new ArrayList<>();
        for (List<Schedule> p : population) {
            int conflict = 0;
            conflict += conflictByKey(p, Schedule::getAdminclass);
            conflict += conflictByKey(p, Schedule::getTeacher);
            scheduleScores.add(new ScheduleScore(p, conflict));
        }
        Collections.sort(scheduleScores, Comparator.comparing(ScheduleScore::getConflict));
        int limit = Math.min(Math.max(1, elite == null ? 8 : elite), scheduleScores.size());
        return new ArrayList<>(scheduleScores.subList(0, limit));
    }

    private static int conflictByKey(List<Schedule> schedules, Function<Schedule, String> fn) {
        Map<String, Long> slotMap = new HashMap<>();
        int conflict = 0;
        for (Schedule s : schedules) {
            String key = fn.apply(s);
            Long slot = slotMap.getOrDefault(key, 0L);
            if ((slot & s.getSlot()) == s.getSlot()) {
                conflict++;
            } else {
                slot = slot | s.getSlot();
            }
            slotMap.put(key, slot);
        }
        return conflict;
    }

    /**
     * 变异 根据精英种群集合 在将其中随机一个染色体变异后 返回变异后的染色体
     */
    List<Schedule> mutate(List<List<Schedule>> eiltePopulation) {
        if (eiltePopulation == null || eiltePopulation.isEmpty()) {
            return new ArrayList<>();
        }
        List<Schedule> ep = eiltePopulation.get(random.nextInt(eiltePopulation.size()));
        List<Schedule> tmp = ep.stream().map(Schedule::new).collect(Collectors.toList());
        Map<String, Long> adminclassTimeMap = new HashMap<>();
        Map<String, Long> teacherTimeMap = new HashMap<>();
        for (Schedule s : tmp) {
            Long atime = adminclassTimeMap.getOrDefault(s.getAdminclass(), ~0L);
            Long ttime = teacherTimeMap.getOrDefault(s.getTeacher(), ~0L);
            if (random.nextFloat() < 0.3) {
                s.setSlot(getRandomSlot(s, atime, ttime));
            }
            atime = atime & (~s.getSlot());
            ttime = ttime & (~s.getSlot());
            adminclassTimeMap.put(s.getAdminclass(), atime);
            teacherTimeMap.put(s.getTeacher(), ttime);
        }
        return tmp;
    }

    /**
     * 交叉 根据精英种群集合 在将其中两个染色体交叉后 返回一个新的染色体
     */
    List<Schedule> crossover(List<List<Schedule>> eiltePopulation) {
        if (eiltePopulation == null || eiltePopulation.isEmpty()) {
            return new ArrayList<>();
        }
        int getIndex1 = random.nextInt(eiltePopulation.size());
        int getIndex2 = random.nextInt(eiltePopulation.size());

        List<Schedule> e1 = eiltePopulation.get(getIndex1);
        List<Schedule> e2 = eiltePopulation.get(getIndex2);
        List<Schedule> tmp = e1.stream().map(Schedule::new).collect(Collectors.toList());
        for (int i = 0; i < Math.min(e1.size(), e2.size()); i++) {
            if (random.nextDouble() < 0.3) {
                tmp.get(i).setSlot(e2.get(i).getSlot());
            }
        }
        return tmp;
    }

}
