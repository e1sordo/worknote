<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { addMonths, eachDayOfInterval, endOfMonth, format, getDay, isAfter, isBefore, isSameDay, isWeekend, startOfMonth, startOfToday } from 'date-fns';
import { useI18n } from 'vue-i18n';
import { CalendarDays, ChevronLeft, ChevronRight, Clock3, MessageSquareText, Palmtree, Sparkles } from '@lucide/vue';
import {
    TooltipArrow,
    TooltipContent,
    TooltipPortal,
    TooltipProvider,
    TooltipRoot,
    TooltipTrigger
} from 'reka-ui';
import UiButton from '@/components/ui/button/Button.vue';
import type { DayInfo } from '@/api/backend-api';
import { dateKey, formatDuration, homeDateLocale, localizedWeekDayLabels, totalMinutes } from '@/utils/home';
import { cn } from '@/lib/utils';

const props = defineProps<{
    monthOffset: number;
    selectedDate: Date;
    days: Record<string, DayInfo>;
}>();

const emit = defineEmits<{
    'update:monthOffset': [value: number];
    selectDate: [date: Date];
    today: [];
}>();

interface PiInfo {
    id: string;
    period: string;
    colorClass: string;
}

interface PiGroup {
    info: PiInfo;
    months: { date: Date; position: number }[];
}

const today = startOfToday();
const { t, locale } = useI18n();
const dateLocale = computed(() => homeDateLocale(locale.value));
const duration = (minutes: number) => formatDuration(minutes, t('time.shortHour'), t('time.shortMinute'));
const calendarScroll = ref<HTMLElement>();
const weekDayLabels = computed(() => localizedWeekDayLabels(dateLocale.value));
const months = computed(() =>
    Array.from({ length: 5 }, (_, index) => addMonths(startOfMonth(today), props.monthOffset + index - 1))
);

const piColors = [
    'bg-[#e3eee5] text-[#315f43] dark:bg-[#293e30] dark:text-[#b8ddc4]',
    'bg-[#f5ecd7] text-[#71551f] dark:bg-[#403722] dark:text-[#ead49c]',
    'bg-[#e5eef3] text-[#41677a] dark:bg-[#293b45] dark:text-[#b4d5e5]',
    'bg-[#eee8f3] text-[#6e537d] dark:bg-[#392f41] dark:text-[#d4bde2]'
];

function piForMonth(date: Date): PiInfo {
    const month = date.getMonth();
    const year = date.getFullYear();
    let part: number;
    let labelYear: number;
    let start: Date;
    let end: Date;

    if (month >= 8 && month <= 10) {
        part = 1;
        labelYear = year + 1;
        start = new Date(year, 8, 1);
        end = endOfMonth(new Date(year, 10, 1));
    } else if (month === 11 || month <= 1) {
        part = 2;
        labelYear = month === 11 ? year + 1 : year;
        start = new Date(labelYear - 1, 11, 1);
        end = endOfMonth(new Date(labelYear, 1, 1));
    } else if (month <= 4) {
        part = 3;
        labelYear = year;
        start = new Date(year, 2, 1);
        end = endOfMonth(new Date(year, 4, 1));
    } else {
        part = 4;
        labelYear = year;
        start = new Date(year, 5, 1);
        end = endOfMonth(new Date(year, 7, 1));
    }

    return {
        id: `PI ${String(labelYear).slice(-2)}.${part}`,
        period: `${format(start, 'LLL yyyy', { locale: dateLocale.value })} — ${format(end, 'LLL yyyy', { locale: dateLocale.value })}`,
        colorClass: piColors[part - 1]
    };
}

const piGroups = computed<PiGroup[]>(() => {
    const groups: PiGroup[] = [];
    months.value.forEach((date, position) => {
        const info = piForMonth(date);
        const previous = groups.at(-1);
        if (previous?.info.id === info.id) previous.months.push({ date, position });
        else groups.push({ info, months: [{ date, position }] });
    });
    return groups;
});

function groupStyle(monthCount: number) {
    return { '--month-count': String(monthCount) };
}

async function scrollToCurrentMonth() {
    await nextTick();
    const container = calendarScroll.value;
    if (!container || window.innerWidth >= 1280) return;
    const current = container.querySelector('[data-month-position="1"]') as HTMLElement | null;
    if (!current) return;
    const left = current.getBoundingClientRect().left - container.getBoundingClientRect().left + container.scrollLeft;
    const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    container.scrollTo({ left, behavior: reduceMotion ? 'auto' : 'smooth' });
}

onMounted(scrollToCurrentMonth);
watch(() => props.monthOffset, scrollToCurrentMonth);

function calendarCells(month: Date) {
    const days = eachDayOfInterval({ start: startOfMonth(month), end: endOfMonth(month) });
    const leading = (getDay(startOfMonth(month)) + 6) % 7;
    const trailing = (7 - ((leading + days.length) % 7)) % 7;
    return { days, leading: Array.from({ length: leading }), trailing: Array.from({ length: trailing }) };
}

function dayInfo(date: Date) {
    return props.days[dateKey(date)];
}

function dayKind(date: Date) {
    const day = dayInfo(date);
    if (day?.vacation) return 'vacation';
    if (day?.reducedWorkingDay) return 'reduced';
    if (isWeekend(date)) return 'weekend';
    if (day?.nonWorkingDay) return 'holiday';
    return 'workday';
}

function dayStatus(date: Date) {
    const day = dayInfo(date);
    const kind = dayKind(date);
    const total = totalMinutes(day);
    if (kind === 'vacation') return t('home.calendar.vacation');
    if (kind === 'holiday') return day?.additionalInfo || t('home.calendar.holiday');
    if (kind === 'weekend') return t('home.calendar.weekend');
    if (kind === 'reduced') return t('home.calendar.reducedLogged', { duration: duration(total) });
    return total ? t('home.calendar.logged', { duration: duration(total) }) : t('home.calendar.empty');
}

function dayTarget(date: Date) {
    if (['vacation', 'weekend', 'holiday'].includes(dayKind(date))) return 0;
    return dayInfo(date)?.workingMinutes ?? 480;
}

function isComplete(date: Date) {
    const day = dayInfo(date);
    const target = day?.workingMinutes ?? 480;
    return ['workday', 'reduced'].includes(dayKind(date)) && totalMinutes(day) >= target && totalMinutes(day) > 0;
}

function isIncomplete(date: Date) {
    const day = dayInfo(date);
    const total = totalMinutes(day);
    if (!['workday', 'reduced'].includes(dayKind(date)) || isComplete(date)) return false;
    return total > 0 || isBefore(date, today);
}
</script>

<template>
    <TooltipProvider :delay-duration="100" :skip-delay-duration="80">
        <section aria-labelledby="calendar-heading" class="mb-6">
            <div class="mb-3 flex flex-wrap items-center justify-between gap-3">
                <div class="min-w-0">
                    <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
                        <div class="flex items-center gap-2">
                            <CalendarDays class="size-5 text-primary" aria-hidden="true" />
                            <h2 id="calendar-heading" class="m-0 text-xl font-bold tracking-[-0.025em]">{{ t('home.calendar.title') }}</h2>
                        </div>
                        <div class="ml-0.5 mt-0.5 flex flex-wrap gap-x-4 gap-y-1.5 text-xs text-muted-foreground">
                            <span class="flex items-center gap-1.5"><span class="size-3 rounded-full bg-[#dbe9de] ring-1 ring-[#acc8b4] dark:bg-[#2c4836]" />{{ t('home.calendar.complete') }}</span>
                            <span class="flex items-center gap-1.5"><span class="size-3 rounded-full bg-[#f1d6d6] ring-1 ring-[#d79e9e] dark:bg-[#59363c]" />{{ t('home.calendar.incomplete') }}</span>
                            <span class="flex items-center gap-1.5"><Palmtree class="size-3.5 text-[#b79a58] dark:text-[#dfce9f]" />{{ t('home.calendar.vacation') }}</span>
                            <span class="flex items-center gap-1.5"><Sparkles class="size-3.5 text-[#c94f4f] dark:text-[#e58d8d]" />{{ t('home.calendar.holiday') }}</span>
                            <span class="flex items-center gap-1.5"><Clock3 class="size-3.5" />{{ t('home.calendar.reduced') }}</span>
                        </div>
                    </div>
                </div>
                <div class="flex items-center gap-1">
                    <UiButton size="sm" variant="ghost" class="mr-1 px-3" @click="emit('today')">{{ t('home.calendar.today') }}</UiButton>
                    <UiButton variant="outline" size="sm" :aria-label="t('home.calendar.previousMonths')" @click="emit('update:monthOffset', monthOffset - 1)">
                        <ChevronLeft class="size-4" aria-hidden="true" />
                    </UiButton>
                    <UiButton variant="outline" size="sm" :aria-label="t('home.calendar.nextMonths')" @click="emit('update:monthOffset', monthOffset + 1)">
                        <ChevronRight class="size-4" aria-hidden="true" />
                    </UiButton>
                </div>
            </div>

            <div class="overflow-hidden rounded-2xl border border-border bg-card shadow-xs">
                <div ref="calendarScroll" class="pi-groups">
                    <div
                        v-for="group in piGroups"
                        :key="group.info.id"
                        class="pi-group border-r border-border last:border-r-0"
                        :style="groupStyle(group.months.length)"
                    >
                        <div class="px-3 pt-3">
                            <div :class="cn('flex min-h-8 flex-wrap items-center justify-between gap-x-3 gap-y-0.5 rounded-lg px-3 py-1.5', group.info.colorClass)">
                                <span class="font-mono text-xs font-bold tracking-[-0.02em]">{{ group.info.id }}</span>
                                <span class="text-[10px] font-medium opacity-80">{{ group.info.period }}</span>
                            </div>
                        </div>
                        <div class="pi-months">
                            <div
                                v-for="monthEntry in group.months"
                                :key="dateKey(monthEntry.date)"
                                :data-month-position="monthEntry.position"
                                class="border-r border-border p-4 pt-2 last:border-r-0"
                            >
                                <div class="mb-3 flex h-7 items-baseline justify-between px-1">
                                    <h3 class="m-0 text-sm font-bold capitalize">{{ format(monthEntry.date, 'LLLL', { locale: dateLocale }) }}</h3>
                                    <span class="font-mono text-xs text-muted-foreground">{{ format(monthEntry.date, 'yyyy') }}</span>
                                </div>
                                <div class="mb-1 grid grid-cols-7 text-center text-[11px] font-semibold uppercase tracking-wide text-muted-foreground">
                                    <span v-for="(day, index) in weekDayLabels" :key="day" :class="{ 'opacity-60': index > 4 }">{{ day }}</span>
                                </div>
                                <div class="grid grid-cols-7 gap-1">
                                    <span v-for="(_, index) in calendarCells(monthEntry.date).leading" :key="`leading-${index}`" aria-hidden="true" />
                                    <TooltipRoot v-for="day in calendarCells(monthEntry.date).days" :key="dateKey(day)">
                                        <TooltipTrigger as-child>
                                            <button
                                                type="button"
                                                :aria-pressed="isSameDay(day, selectedDate)"
                                                :aria-current="isSameDay(day, today) ? 'date' : undefined"
                                                :aria-label="`${format(day, 'd MMMM yyyy', { locale: dateLocale })}: ${dayStatus(day)}`"
                                                :class="cn(
                                                    'relative mx-auto flex size-11 cursor-pointer items-center justify-center rounded-full border-0 bg-transparent text-[13px] font-normal transition-[background-color,color,box-shadow,transform,opacity] duration-200 hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 active:scale-95 xl:size-8 2xl:size-9',
                                                    ['weekend', 'holiday'].includes(dayKind(day)) && '!font-semibold text-[#c94f4f] hover:text-[#ad3f3f] dark:text-[#e58d8d] dark:hover:text-[#f0a6a6]',
                                                    isComplete(day) && 'bg-[#e3eee5] text-[#28533c] hover:bg-[#d6e7da] dark:bg-[#243b2d] dark:text-[#b8ddc4] dark:hover:bg-[#2c4836]',
                                                    isIncomplete(day) && 'bg-[#f1d6d6] text-[#8f3f3f] hover:bg-[#e9c7c7] dark:bg-[#472c31] dark:text-[#e5aaaa] dark:hover:bg-[#59363c]',
                                                    dayKind(day) === 'vacation' && 'bg-[#ead79f] text-[#654b12] hover:bg-[#e3ce91] dark:bg-[#4b4127] dark:text-[#dfce9f] dark:hover:bg-[#5a4d2c]',
                                                    isAfter(day, today) && !['weekend', 'holiday'].includes(dayKind(day)) && !isSameDay(day, selectedDate) && 'opacity-45 hover:opacity-80',
                                                    isSameDay(day, selectedDate) && 'bg-primary text-primary-foreground opacity-100 shadow-sm hover:bg-primary/90 dark:bg-primary dark:text-primary-foreground',
                                                    isSameDay(day, today) && !isSameDay(day, selectedDate) && 'ring-2 ring-primary ring-offset-2 ring-offset-card'
                                                )"
                                                @click="emit('selectDate', day)"
                                            >
                                                {{ format(day, 'd') }}
                                                <span v-if="['vacation', 'holiday', 'reduced'].includes(dayKind(day))" class="absolute bottom-0.5 right-0.5 xl:-bottom-0.5 xl:-right-0.5">
                                                    <Palmtree v-if="dayKind(day) === 'vacation'" class="size-2.5" aria-hidden="true" />
                                                    <Sparkles v-else-if="dayKind(day) === 'holiday'" class="size-2.5" aria-hidden="true" />
                                                    <Clock3 v-else class="size-2.5" aria-hidden="true" />
                                                </span>
                                            </button>
                                        </TooltipTrigger>
                                        <TooltipPortal>
                                            <TooltipContent
                                                :side-offset="8"
                                                :collision-padding="12"
                                                class="new-home-portal z-50 w-64 rounded-xl border border-[#405349] bg-[#1d2d24] p-3 text-left text-[#f4f8f4] shadow-xl outline-none"
                                            >
                                                <p class="m-0 text-sm font-bold capitalize">{{ format(day, 'EEEE, d MMMM yyyy', { locale: dateLocale }) }}</p>
                                                <p class="mb-0 mt-1.5 text-xs font-medium text-[#cfdbd3]">{{ dayStatus(day) }}</p>
                                                <p class="mb-0 mt-1 text-xs text-[#cfdbd3]">
                                                    <template v-if="dayTarget(day)">{{ t('home.calendar.target', { duration: duration(dayTarget(day)) }) }} · </template>{{ t('home.calendar.tasks', { count: dayInfo(day)?.worklogs.length ?? 0 }) }}
                                                </p>
                                                <div v-if="dayInfo(day)?.summary?.trim()" class="mt-3 flex gap-2 border-t border-[#405349] pt-3">
                                                    <MessageSquareText class="mt-0.5 size-4 shrink-0 text-[#a8c9b3]" aria-hidden="true" />
                                                    <div class="min-w-0">
                                                        <p class="m-0 text-[11px] font-semibold uppercase tracking-wide text-[#a8c9b3]">{{ t('home.calendar.comment') }}</p>
                                                        <p class="mb-0 mt-1 max-h-32 overflow-hidden whitespace-pre-wrap break-words text-xs leading-relaxed text-[#f4f8f4]">{{ dayInfo(day)?.summary }}</p>
                                                    </div>
                                                </div>
                                                <TooltipArrow class="fill-[#1d2d24]" />
                                            </TooltipContent>
                                        </TooltipPortal>
                                    </TooltipRoot>
                                    <span v-for="(_, index) in calendarCells(monthEntry.date).trailing" :key="`trailing-${index}`" aria-hidden="true" />
                                </div>
                            </div>
                        </div>
                    </div>
                </div>
            </div>
        </section>
    </TooltipProvider>
</template>

<style scoped>
.pi-groups {
    display: flex;
    overflow-x: auto;
}

.pi-group {
    flex: 0 0 auto;
    min-width: 0;
}

.pi-months {
    display: grid;
    grid-auto-flow: column;
    grid-auto-columns: minmax(290px, 1fr);
}

@media (min-width: 1280px) {
    .pi-groups {
        display: grid;
        grid-template-columns: repeat(5, minmax(0, 1fr));
        overflow: visible;
    }

    .pi-group {
        grid-column: span var(--month-count);
    }

    .pi-months {
        grid-auto-flow: row;
        grid-template-columns: repeat(var(--month-count), minmax(0, 1fr));
    }
}
</style>
