<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { CalendarDays, ChevronLeft, ChevronRight, CircleAlert, Clock3, FolderOpen, ListChecks, LoaderCircle } from '@lucide/vue';
import api, { type DayInfo } from '@/api/backend-api';
import PageHeader from '@/components/layout/PageHeader.vue';
import UiButton from '@/components/ui/button/Button.vue';
import { dateKey, formatDuration } from '@/utils/home';

interface ProcessedTask {
    taskCode: string;
    taskTitle: string;
    dailyMinutes: Record<string, number>;
    totalMinutes: number;
}

interface ProcessedProject {
    projectName: string;
    tasks: ProcessedTask[];
    dailyTotals: Record<string, number>;
    totalMinutes: number;
}

const loading = ref(false);
const error = ref<string | null>(null);
const weekData = ref<DayInfo[]>([]);
const currentWeekStart = ref(getWeekStart(new Date()));
const todayStr = dateKey(new Date());

const weekDays = computed(() => {
    const days = [];
    const start = new Date(currentWeekStart.value);

    for (let i = 0; i < 7; i++) {
        const day = new Date(start);
        day.setDate(start.getDate() + i);
        days.push({ date: dateKey(day), dayOfWeek: day.getDay() });
    }

    return days;
});

const sortedProjects = computed(() => {
    const projectMap = new Map<string, ProcessedProject>();

    weekData.value.forEach((dayInfo) => {
        dayInfo.worklogs.forEach((worklog) => {
            const projectName = worklog.task.code.split('-')[0] || 'Без проекта';
            const taskCode = `${worklog.task.code}-${worklog.task.id}`;
            const taskTitle = worklog.task.title;

            if (!projectMap.has(projectName)) {
                projectMap.set(projectName, {
                    projectName,
                    tasks: [],
                    dailyTotals: {},
                    totalMinutes: 0
                });
            }

            const project = projectMap.get(projectName)!;
            let task = project.tasks.find((item) => item.taskCode === taskCode);
            if (!task) {
                task = { taskCode, taskTitle, dailyMinutes: {}, totalMinutes: 0 };
                project.tasks.push(task);
            }

            const dayKey = dayInfo.date;
            task.dailyMinutes[dayKey] = (task.dailyMinutes[dayKey] || 0) + worklog.durationInMinutes;
            task.totalMinutes += worklog.durationInMinutes;
            project.dailyTotals[dayKey] = (project.dailyTotals[dayKey] || 0) + worklog.durationInMinutes;
            project.totalMinutes += worklog.durationInMinutes;
        });
    });

    return Array.from(projectMap.values())
        .sort((a, b) => a.projectName.localeCompare(b.projectName))
        .map((project) => ({
            ...project,
            tasks: project.tasks.sort((a, b) => a.taskCode.localeCompare(b.taskCode))
        }));
});

const dailyTotals = computed(() => {
    const totals: Record<string, number> = {};
    weekData.value.forEach((dayInfo) => {
        totals[dayInfo.date] = dayInfo.worklogs.reduce((sum, worklog) => sum + worklog.durationInMinutes, 0);
    });
    return totals;
});

const grandTotal = computed(() => Object.values(dailyTotals.value).reduce((sum, minutes) => sum + minutes, 0));
const totalTasks = computed(() => sortedProjects.value.reduce((sum, project) => sum + project.tasks.length, 0));
const isCurrentWeek = computed(() => currentWeekStart.value.getTime() === getWeekStart(new Date()).getTime());
const weekRange = computed(() => formatWeekRange(currentWeekStart.value));

function formatDayHeader(date: string) {
    return new Date(`${date}T12:00:00`).toLocaleDateString('ru-RU', { weekday: 'short' });
}

function formatDayDate(date: string) {
    return new Date(`${date}T12:00:00`).getDate();
}

function formatWeekRange(startDate: Date) {
    const endDate = new Date(startDate);
    endDate.setDate(startDate.getDate() + 6);
    const start = startDate.toLocaleDateString('ru-RU', { day: 'numeric', month: 'short' });
    const end = endDate.toLocaleDateString('ru-RU', { day: 'numeric', month: 'short', year: 'numeric' });
    return `${start} — ${end}`;
}

function getWeekStart(date: Date) {
    const result = new Date(date);
    const day = result.getDay();
    result.setDate(result.getDate() - day + (day === 0 ? -6 : 1));
    result.setHours(0, 0, 0, 0);
    return result;
}

async function loadWeekData() {
    loading.value = true;
    error.value = null;

    try {
        const actualWeekStart = getWeekStart(new Date());
        const offset = Math.round((currentWeekStart.value.getTime() - actualWeekStart.getTime()) / 604800000);
        const response = offset >= 0 ? await api.futureWeeks(offset + 1) : await api.weeks(-offset + 1);
        const endOfWeek = new Date(currentWeekStart.value);
        endOfWeek.setDate(endOfWeek.getDate() + 7);
        weekData.value = response.data.filter((day) => {
            const date = new Date(`${day.date}T12:00:00`);
            return date >= currentWeekStart.value && date < endOfWeek;
        });
    } catch (err) {
        error.value = err instanceof Error ? err.message : 'Неизвестная ошибка';
        console.error('Failed to load week data:', err);
    } finally {
        loading.value = false;
    }
}

function previousWeek() {
    const date = new Date(currentWeekStart.value);
    date.setDate(date.getDate() - 7);
    currentWeekStart.value = date;
    loadWeekData();
}

function nextWeek() {
    const date = new Date(currentWeekStart.value);
    date.setDate(date.getDate() + 7);
    currentWeekStart.value = date;
    loadWeekData();
}

function goCurrentWeek() {
    if (isCurrentWeek.value) return;
    currentWeekStart.value = getWeekStart(new Date());
    loadWeekData();
}

onMounted(loadWeekData);
</script>

<template>
    <main class="mx-auto max-w-[1600px] px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
        <PageHeader title="Неделя" description="Сводка рабочего времени по проектам и задачам за семь дней.">
            <template #actions>
                <UiButton variant="ghost" :disabled="isCurrentWeek" @click="goCurrentWeek">Текущая неделя</UiButton>
                <div class="flex items-center gap-1">
                    <UiButton variant="outline" size="icon" aria-label="Предыдущая неделя" @click="previousWeek">
                        <ChevronLeft class="size-4" aria-hidden="true" />
                    </UiButton>
                    <span class="min-w-52 px-2 text-center font-mono text-sm font-semibold">{{ weekRange }}</span>
                    <UiButton variant="outline" size="icon" aria-label="Следующая неделя" @click="nextWeek">
                        <ChevronRight class="size-4" aria-hidden="true" />
                    </UiButton>
                </div>
            </template>
        </PageHeader>

        <div v-if="error" role="alert" class="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-xl border border-destructive/30 bg-destructive/10 p-4">
            <div class="flex items-center gap-3">
                <CircleAlert class="size-5 shrink-0 text-destructive" aria-hidden="true" />
                <span>Не удалось загрузить табель: {{ error }}</span>
            </div>
            <UiButton variant="outline" @click="loadWeekData">Повторить</UiButton>
        </div>

        <div class="mb-6 grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div class="rounded-xl border border-border bg-card p-4 shadow-xs">
                <div class="flex items-center gap-2 text-sm text-muted-foreground">
                    <Clock3 class="size-4 text-primary" aria-hidden="true" /> Всего за неделю
                </div>
                <p class="mb-0 mt-2 font-mono text-2xl font-semibold tracking-[-0.04em]">{{ formatDuration(grandTotal) }}</p>
            </div>
            <div class="rounded-xl border border-border bg-card p-4 shadow-xs">
                <div class="flex items-center gap-2 text-sm text-muted-foreground">
                    <FolderOpen class="size-4 text-primary" aria-hidden="true" /> Проекты
                </div>
                <p class="mb-0 mt-2 font-mono text-2xl font-semibold tracking-[-0.04em]">{{ sortedProjects.length }}</p>
            </div>
            <div class="rounded-xl border border-border bg-card p-4 shadow-xs">
                <div class="flex items-center gap-2 text-sm text-muted-foreground">
                    <ListChecks class="size-4 text-primary" aria-hidden="true" /> Задачи
                </div>
                <p class="mb-0 mt-2 font-mono text-2xl font-semibold tracking-[-0.04em]">{{ totalTasks }}</p>
            </div>
        </div>

        <section class="overflow-hidden rounded-2xl border border-border bg-card shadow-xs" aria-labelledby="timesheet-heading">
            <header class="flex flex-wrap items-center justify-between gap-3 p-5 sm:px-6">
                <div>
                    <h2 id="timesheet-heading" class="m-0 text-xl font-bold tracking-[-0.025em]">Табель по задачам</h2>
                    <p class="mb-0 mt-1 text-sm text-muted-foreground">Часы сгруппированы по проектам и дням недели.</p>
                </div>
                <span class="flex items-center gap-2 text-sm text-muted-foreground">
                    <CalendarDays class="size-4" aria-hidden="true" /> Пн — Вс
                </span>
            </header>

            <div v-if="loading" class="flex min-h-56 flex-col items-center justify-center gap-3 border-t border-border p-8 text-muted-foreground">
                <LoaderCircle class="size-6 animate-spin text-primary" aria-hidden="true" />
                <span>Загружаем данные за неделю…</span>
            </div>
            <div v-else-if="!sortedProjects.length" class="flex min-h-56 flex-col items-center justify-center border-t border-border p-8 text-center">
                <ListChecks class="mb-3 size-7 text-muted-foreground" aria-hidden="true" />
                <p class="m-0 font-semibold">За эту неделю записей нет</p>
                <p class="mb-0 mt-1 text-sm text-muted-foreground">Выберите другую неделю или добавьте записи на главной.</p>
            </div>
            <div v-else class="overflow-x-auto border-t border-border">
                <table class="w-full border-collapse text-left text-sm">
                    <thead class="bg-muted/60 text-xs text-muted-foreground">
                        <tr>
                            <th class="min-w-40 px-5 py-3 font-semibold">Проект</th>
                            <th class="min-w-32 px-4 py-3 font-semibold">Задача</th>
                            <th class="min-w-64 px-4 py-3 font-semibold">Название</th>
                            <th v-for="day in weekDays" :key="day.date" class="min-w-20 px-3 py-3 text-center font-semibold" :class="{ 'bg-accent/60 text-foreground': todayStr === day.date }">
                                <div class="capitalize">{{ formatDayHeader(day.date) }}</div>
                                <div class="mt-0.5 font-mono text-[11px]">{{ formatDayDate(day.date) }}</div>
                            </th>
                            <th class="min-w-24 px-5 py-3 text-right font-semibold">Итого</th>
                        </tr>
                    </thead>
                    <tbody>
                        <template v-for="project in sortedProjects" :key="project.projectName">
                            <tr class="border-t border-border bg-secondary/65">
                                <td colspan="3" class="px-5 py-3 font-bold">
                                    <span class="flex items-center gap-2"><FolderOpen class="size-4 text-primary" aria-hidden="true" />{{ project.projectName }}</span>
                                </td>
                                <td v-for="day in weekDays" :key="day.date" class="px-3 py-3 text-center font-mono text-xs font-semibold" :class="{ 'bg-accent/45': todayStr === day.date }">
                                    {{ formatDuration(project.dailyTotals[day.date] || 0) }}
                                </td>
                                <td class="px-5 py-3 text-right font-mono font-semibold">{{ formatDuration(project.totalMinutes) }}</td>
                            </tr>
                            <tr v-for="task in project.tasks" :key="task.taskCode" class="border-t border-border transition-colors hover:bg-muted/35">
                                <td class="px-5 py-4 text-muted-foreground">{{ project.projectName }}</td>
                                <td class="px-4 py-4 font-mono text-xs font-semibold text-primary">{{ task.taskCode }}</td>
                                <td class="max-w-80 truncate px-4 py-4 font-medium" :title="task.taskTitle">{{ task.taskTitle }}</td>
                                <td v-for="day in weekDays" :key="day.date" class="px-3 py-4 text-center" :class="{ 'bg-accent/35': todayStr === day.date }">
                                    <span v-if="task.dailyMinutes[day.date]" class="inline-flex rounded-md bg-secondary px-2 py-1 font-mono text-xs font-semibold">
                                        {{ formatDuration(task.dailyMinutes[day.date]) }}
                                    </span>
                                    <span v-else class="text-muted-foreground">—</span>
                                </td>
                                <td class="px-5 py-4 text-right font-mono font-semibold">{{ formatDuration(task.totalMinutes) }}</td>
                            </tr>
                        </template>
                        <tr class="border-t border-border bg-foreground text-background">
                            <td colspan="3" class="px-5 py-4 font-bold">Всего · задач: {{ totalTasks }}</td>
                            <td v-for="day in weekDays" :key="day.date" class="px-3 py-4 text-center font-mono text-xs font-semibold">
                                {{ formatDuration(dailyTotals[day.date] || 0) }}
                            </td>
                            <td class="px-5 py-4 text-right font-mono font-bold">{{ formatDuration(grandTotal) }}</td>
                        </tr>
                    </tbody>
                </table>
            </div>
        </section>
    </main>
</template>
