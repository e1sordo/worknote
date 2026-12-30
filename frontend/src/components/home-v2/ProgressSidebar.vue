<script setup lang="ts">
import { computed } from 'vue';
import { eachDayOfInterval, endOfMonth, endOfWeek, format, isAfter, isSameDay, isWeekend, startOfMonth, startOfToday, startOfWeek, subWeeks } from 'date-fns';
import { useI18n } from 'vue-i18n';
import { Check, Flame, Leaf, MessageSquareQuote } from '@lucide/vue';
import UiProgress from '@/components/ui/progress/Progress.vue';
import type { DayInfo } from '@/api/backend-api';
import { dateKey, formatDuration, homeDateLocale, localizedWeekDayLabels, totalMinutes } from '@/utils/home';
import { cn } from '@/lib/utils';

const props = defineProps<{ days: Record<string, DayInfo> }>();
const { t, locale } = useI18n();
const dateLocale = computed(() => homeDateLocale(locale.value));
const duration = (minutes: number) => formatDuration(minutes, t('time.shortHour'), t('time.shortMinute'));
const today = startOfToday();
const shortWeekDays = computed(() => localizedWeekDayLabels(dateLocale.value));

function dayAt(date: Date) {
    return props.days[dateKey(date)];
}

function isWorkday(date: Date) {
    const day = dayAt(date);
    return !isWeekend(date) && !day?.nonWorkingDay && !day?.vacation;
}

function calendarDayKind(date: Date) {
    const day = dayAt(date);
    if (day?.vacation) return 'vacation';
    if (day?.reducedWorkingDay) return 'reduced';
    if (isWeekend(date)) return 'weekend';
    if (day?.nonWorkingDay) return 'holiday';
    return 'workday';
}

const weekDays = computed(() =>
    eachDayOfInterval({
        start: startOfWeek(today, { weekStartsOn: 1 }),
        end: endOfWeek(today, { weekStartsOn: 1 })
    })
);
const workdaysThisWeek = computed(() => weekDays.value.filter(isWorkday));
const weekFilled = computed(() => workdaysThisWeek.value.filter((day) => totalMinutes(dayAt(day)) > 0).length);
const weekMinutes = computed(() => workdaysThisWeek.value.reduce((sum, day) => sum + totalMinutes(dayAt(day)), 0));
const weekTarget = computed(() => workdaysThisWeek.value.reduce((sum, day) => sum + (dayAt(day)?.workingMinutes ?? 480), 0));
const weekAhead = computed(() => workdaysThisWeek.value.filter((day) => isAfter(day, today)).length);
const weekMissed = computed(() => workdaysThisWeek.value.filter((day) => !isAfter(day, today) && totalMinutes(dayAt(day)) === 0).length);

const monthStats = computed(() => {
    const days = eachDayOfInterval({ start: startOfMonth(today), end: endOfMonth(today) }).filter(isWorkday);
    const logs = days.flatMap((day) => dayAt(day)?.worklogs ?? []);
    const minutes = logs.reduce((sum, log) => sum + log.durationInMinutes, 0);
    const projectMinutes = logs
        .filter((log) => log.task.type === 'DEVELOPMENT')
        .reduce((sum, log) => sum + log.durationInMinutes, 0);
    const filled = days.filter((day) => totalMinutes(dayAt(day)) > 0).length;
    const commented = logs.filter((log) => log.summary?.trim()).length;
    return {
        filled,
        total: days.length,
        left: days.length - filled,
        progress: days.length ? Math.round((filled / days.length) * 100) : 0,
        minutes,
        projectShare: minutes ? Math.round((projectMinutes / minutes) * 100) : 0,
        commentShare: logs.length ? Math.round((commented / logs.length) * 100) : 0
    };
});

const streak = computed(() => {
    let result = 0;
    const currentWeek = startOfWeek(today, { weekStartsOn: 1 });
    for (let index = 0; index < 26; index++) {
        const start = subWeeks(currentWeek, index);
        const days = eachDayOfInterval({ start, end: endOfWeek(start, { weekStartsOn: 1 }) }).filter(
            (day) => isWorkday(day) && !isAfter(day, today)
        );
        const complete = days.length > 0 && days.every((day) => totalMinutes(dayAt(day)) > 0);
        if (complete) result++;
        else if (index > 0) break;
    }
    return result;
});

const circumference = 2 * Math.PI * 46;

function capitalize(value: string) {
    return value.charAt(0).toUpperCase() + value.slice(1);
}
</script>

<template>
    <aside :aria-label="t('home.progress.aria')" class="grid min-w-0 grid-cols-1 content-start gap-6 md:grid-cols-2">
        <section class="rounded-2xl border border-border bg-card p-5 shadow-xs sm:p-6">
            <div class="flex flex-wrap items-start justify-between gap-3">
                <div>
                    <h2 class="m-0 text-lg font-bold tracking-[-0.025em]">{{ t('home.progress.weekTitle') }}</h2>
                    <p class="mb-0 mt-1 text-sm text-muted-foreground">
                        {{ format(startOfWeek(today, { weekStartsOn: 1 }), 'd MMM', { locale: dateLocale }) }} —
                        {{ format(endOfWeek(today, { weekStartsOn: 1 }), 'd MMM', { locale: dateLocale }) }}
                    </p>
                </div>
                <div class="flex items-center gap-1.5 rounded-full bg-[#e3eee5] px-2.5 py-1 text-xs font-semibold text-[#315f43] dark:bg-[#293e30] dark:text-[#b8ddc4]">
                    <Flame class="size-3.5" aria-hidden="true" />
                    {{ streak ? t('home.progress.streak', streak) : t('home.progress.newStreak') }}
                </div>
            </div>

            <div class="mt-6 flex flex-wrap items-end justify-between gap-3">
                <div>
                    <span class="font-mono text-4xl font-semibold tracking-[-0.065em]">
                        {{ weekFilled }}<span class="text-2xl text-muted-foreground"> / {{ workdaysThisWeek.length }}</span>
                    </span>
                    <p class="mb-0 mt-1 text-sm text-muted-foreground">{{ t('home.progress.filled') }}</p>
                </div>
                <span class="pb-1 text-sm font-medium text-primary">{{ weekFilled ? t('home.progress.pace') : t('home.progress.start') }}</span>
            </div>

            <div class="mt-5 grid grid-cols-7 gap-1">
                <div v-for="(day, index) in weekDays" :key="dateKey(day)" class="grid justify-items-center gap-2">
                    <span class="text-[11px] font-medium text-muted-foreground">{{ shortWeekDays[index] }}</span>
                    <div
                        :class="cn(
                            'flex size-8 items-center justify-center rounded-full border text-xs font-normal transition-opacity duration-200 sm:size-9',
                            ['weekend', 'holiday'].includes(calendarDayKind(day)) && '!font-semibold text-[#c94f4f] dark:text-[#e58d8d]',
                            calendarDayKind(day) === 'vacation' && 'border-transparent bg-[#ead79f] text-[#654b12] dark:bg-[#4b4127] dark:text-[#dfce9f]',
                            totalMinutes(dayAt(day)) > 0 && 'border-primary bg-primary text-primary-foreground',
                            totalMinutes(dayAt(day)) === 0 && isAfter(day, today) && ['workday', 'reduced'].includes(calendarDayKind(day)) && 'border-dashed border-border text-muted-foreground',
                            totalMinutes(dayAt(day)) === 0 && !isAfter(day, today) && ['workday', 'reduced'].includes(calendarDayKind(day)) && 'border-border bg-secondary text-muted-foreground',
                            isAfter(day, today) && !['weekend', 'holiday'].includes(calendarDayKind(day)) && 'opacity-45',
                            isSameDay(day, today) && totalMinutes(dayAt(day)) === 0 && 'ring-2 ring-primary ring-offset-2 ring-offset-card'
                        )"
                        :title="`${format(day, 'd MMMM', { locale: dateLocale })}: ${totalMinutes(dayAt(day)) ? t('home.progress.hasLogs') : isAfter(day, today) ? t('home.progress.ahead') : t('home.progress.empty')}`"
                    >
                        <Check v-if="totalMinutes(dayAt(day)) > 0" class="size-4" aria-hidden="true" />
                        <template v-else>{{ format(day, 'd') }}</template>
                    </div>
                </div>
            </div>

            <div class="mt-6 border-t border-border pt-5">
                <div class="mb-2 flex flex-wrap items-center justify-between gap-2 text-sm">
                    <span class="text-muted-foreground">{{ t('home.progress.weekTime') }}</span>
                    <span class="font-mono font-semibold">{{ duration(weekMinutes) }} / {{ duration(weekTarget) }}</span>
                </div>
                <UiProgress class="h-3" :value="weekTarget ? Math.min(100, (weekMinutes / weekTarget) * 100) : 0" :aria-label="t('home.progress.weekProgress')" />
                <p class="mb-0 mt-3 text-sm leading-relaxed text-muted-foreground">
                    {{ t('home.progress.aheadCount', weekAhead) }}<template v-if="weekMissed">, {{ t('home.progress.missedCount', weekMissed) }}</template>. {{ t('home.progress.futureNote') }}
                </p>
            </div>
        </section>

        <section class="rounded-2xl border border-border bg-card p-5 shadow-xs sm:p-6">
            <div class="flex items-center justify-between gap-3">
                <div>
                    <h2 class="m-0 text-lg font-bold capitalize tracking-[-0.025em]">{{ capitalize(format(today, 'LLLL', { locale: dateLocale })) }}</h2>
                    <p class="mb-0 mt-1 text-sm text-muted-foreground">{{ t('home.progress.monthCompleteness') }}</p>
                </div>
                <Leaf class="size-5 text-primary" aria-hidden="true" />
            </div>

            <div class="mt-5 flex items-center gap-5">
                <div class="relative size-[116px] shrink-0" role="img" :aria-label="t('home.progress.monthAria', { progress: monthStats.progress })">
                    <svg viewBox="0 0 108 108" class="size-full -rotate-90" aria-hidden="true">
                        <circle cx="54" cy="54" r="46" fill="none" stroke-width="7" class="stroke-secondary" />
                        <circle
                            cx="54" cy="54" r="46" fill="none" stroke-width="7" stroke-linecap="round"
                            :stroke-dasharray="circumference"
                            :stroke-dashoffset="circumference - (monthStats.progress / 100) * circumference"
                            class="stroke-primary transition-[stroke-dashoffset] duration-300"
                        />
                    </svg>
                    <div class="absolute inset-0 flex flex-col items-center justify-center">
                        <span class="font-mono text-2xl font-semibold tracking-[-0.06em]">{{ monthStats.progress }}%</span>
                        <span class="text-[11px] text-muted-foreground">{{ t('home.progress.ofMonth') }}</span>
                    </div>
                </div>
                <div>
                    <p class="m-0 whitespace-nowrap font-mono text-2xl font-semibold tracking-[-0.05em]">{{ monthStats.filled }} / {{ monthStats.total }}</p>
                    <p class="mb-0 mt-1 text-sm leading-relaxed text-muted-foreground">{{ t('home.progress.workdaysWithLogs') }}</p>
                    <p class="mb-0 mt-3 text-sm font-semibold text-primary">{{ t('home.progress.daysLeft', monthStats.left) }}</p>
                </div>
            </div>

            <div class="mt-6 border-t border-border pt-5">
                <div class="mb-3 flex items-center justify-between text-sm">
                    <span class="text-muted-foreground">{{ t('home.progress.timeBalance') }}</span>
                    <span class="font-mono text-xs text-muted-foreground">{{ duration(monthStats.minutes) }}</span>
                </div>
                <div class="flex h-3 overflow-hidden rounded-md bg-secondary" :aria-label="t('home.progress.balanceAria')">
                    <div class="bg-[#2f6f4c] dark:bg-[#72c895]" :style="{ width: `${monthStats.projectShare}%` }" />
                    <div class="bg-[#b46a13] dark:bg-[#e0a24e]" :style="{ width: `${100 - monthStats.projectShare}%` }" />
                </div>
                <div class="mt-3 grid grid-cols-2 gap-3 text-xs">
                    <div>
                        <span class="mb-1 flex items-center gap-1.5 text-muted-foreground"><span class="size-2 rounded-full bg-[#2f6f4c] dark:bg-[#72c895]" />{{ t('home.progress.projectTasks') }}</span>
                        <span class="font-mono text-base font-semibold">{{ monthStats.projectShare }}%</span>
                    </div>
                    <div>
                        <span class="mb-1 flex items-center gap-1.5 text-muted-foreground"><span class="size-2 rounded-full bg-[#b46a13] dark:bg-[#e0a24e]" />{{ t('home.progress.internalWork') }}</span>
                        <span class="font-mono text-base font-semibold">{{ 100 - monthStats.projectShare }}%</span>
                    </div>
                </div>
            </div>

            <div class="mt-5 flex gap-3 border-t border-border pt-5">
                <MessageSquareQuote class="mt-0.5 size-5 shrink-0 text-primary" aria-hidden="true" />
                <div>
                    <p class="m-0 text-sm font-semibold">{{ t('home.progress.contextTitle') }}</p>
                    <p class="mb-0 mt-1 text-sm leading-relaxed text-muted-foreground">{{ t('home.progress.comments', { percent: monthStats.commentShare }) }}</p>
                </div>
            </div>
        </section>
    </aside>
</template>
