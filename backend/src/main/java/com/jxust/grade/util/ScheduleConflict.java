package com.jxust.grade.util;

/** 周节次时间冲突判定：同一天且节次区间重叠（含端点相等；相邻节次不冲突）。 */
public final class ScheduleConflict {

    private ScheduleConflict() {
    }

    public static boolean overlaps(Integer dayA, Integer startA, Integer endA,
                                   Integer dayB, Integer startB, Integer endB) {
        if (dayA == null || startA == null || endA == null
                || dayB == null || startB == null || endB == null) {
            return false;
        }
        return dayA.equals(dayB) && startA <= endB && endA >= startB;
    }
}