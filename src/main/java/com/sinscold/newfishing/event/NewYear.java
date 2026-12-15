package com.sinscold.newfishing.event;

import java.time.LocalDate;

import com.sinscold.newfishing.Config;

/** Новогодний ивент: с 20 декабря по 10 января по дате сервера (или всегда, если включена настройка newYearAlways). */
public final class NewYear {
    private NewYear() {
    }

    public static boolean isActive() {
        if (Config.newYearAlways()) return true;
        LocalDate today = LocalDate.now();
        return (today.getMonthValue() == 12 && today.getDayOfMonth() >= 20) || (today.getMonthValue() == 1 && today.getDayOfMonth() <= 10);
    }
}
