import { addDays, format, type Locale } from 'date-fns';
import { enUS, es, ru } from 'date-fns/locale';
import type { DayInfo, Worklog } from '@/api/backend-api';

export function dateKey(date: Date) {
    return format(date, 'yyyy-MM-dd');
}

export function homeDateLocale(language: string): Locale {
    if (language === 'ru') return ru;
    if (language === 'es') return es;
    return enUS;
}

export function localizedWeekDayLabels(locale: Locale) {
    const monday = new Date(2024, 0, 1);
    return Array.from({ length: 7 }, (_, index) => format(addDays(monday, index), 'EEEEEE', { locale }));
}

export function formatDuration(minutes: number, hourUnit = 'ч', minuteUnit = 'мин') {
    const hours = Math.floor(Math.abs(minutes) / 60);
    const rest = Math.abs(minutes) % 60;
    const sign = minutes < 0 ? '−' : '';
    if (!hours) return `${sign}${rest} ${minuteUnit}`;
    if (!rest) return `${sign}${hours} ${hourUnit}`;
    return `${sign}${hours} ${hourUnit} ${rest} ${minuteUnit}`;
}

export function totalMinutes(day?: DayInfo) {
    return day?.worklogs.reduce((sum, log) => sum + log.durationInMinutes, 0) ?? 0;
}

export function taskLabel(log: Worklog) {
    return `${log.task.code}-${log.task.id}`;
}

export function pluralDays(value: number) {
    const mod10 = value % 10;
    const mod100 = value % 100;
    if (mod10 === 1 && mod100 !== 11) return 'день';
    if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'дня';
    return 'дней';
}
