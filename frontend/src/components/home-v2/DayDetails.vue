<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { addDays, format, isSameDay, isWeekend, startOfToday } from 'date-fns';
import { useI18n } from 'vue-i18n';
import moment from 'moment-timezone';
import {
    CalendarCheck,
    CalendarX,
    CheckCircle2,
    ChevronLeft,
    ChevronRight,
    CircleAlert,
    CircleDashed,
    CloudUpload,
    Code2,
    GraduationCap,
    LoaderCircle,
    Minus,
    NotebookPen,
    Plus,
    RefreshCw,
    ShieldCheck,
    Trash2,
    Umbrella,
    Users,
    X
} from '@lucide/vue';
import UiButton from '@/components/ui/button/Button.vue';
import UiProgress from '@/components/ui/progress/Progress.vue';
import WorklogForm from '@/components/WorklogForm.vue';
import api, { type DayInfo, type Worklog } from '@/api/backend-api';
import clientApi from '@/api/client-api';
import { dateKey, formatDuration, homeDateLocale, taskLabel, totalMinutes } from '@/utils/home';
import { cn } from '@/lib/utils';

const props = defineProps<{ selectedDate: Date; day?: DayInfo }>();
const { t, locale } = useI18n();
const dateLocale = computed(() => homeDateLocale(locale.value));
const duration = (minutes: number) => formatDuration(minutes, t('time.shortHour'), t('time.shortMinute'));
const emit = defineEmits<{
    selectDate: [date: Date];
    createWorklog: [date: string, worklog: Worklog];
    deleteWorklog: [date: string, id: number];
    worklogSynced: [date: string, worklog: Worklog];
    updateSummary: [date: string, summary: string];
    updateWorkingMinutes: [date: string, minutes: number];
    updateNonWorking: [date: string, value: boolean, workingMinutes: number];
    updateVacation: [date: string, value: boolean];
}>();
const today = startOfToday();
const showForm = ref(false);
const notice = ref('');
const noticeKind = ref<'success' | 'error'>('success');
const syncingIds = ref<Set<number>>(new Set());
const deletingIds = ref<Set<number>>(new Set());
const syncingAll = ref(false);
const dayActionPending = ref(false);

watch(
    () => props.selectedDate,
    () => {
        showForm.value = false;
        notice.value = '';
        noticeKind.value = 'success';
    }
);

type SummaryStatus = 'idle' | 'dirty' | 'saving' | 'saved' | 'error';
const summaryText = ref(props.day?.summary ?? '');
const summaryStatus = ref<SummaryStatus>('idle');
let summaryDirty = false;
let summaryTimer: ReturnType<typeof setTimeout> | undefined;
let summarySaveInFlight = false;
let queuedSummarySave: { date: string; text: string } | null = null;

const summaryStatusText = computed(() => ({
    idle: t('home.day.summaryAuto'),
    dirty: t('home.day.summaryDirty'),
    saving: t('home.day.summarySaving'),
    saved: t('home.day.summarySaved'),
    error: t('home.day.summaryError')
})[summaryStatus.value]);

watch(
    () => dateKey(props.selectedDate),
    (date, previousDate) => {
        if (previousDate && summaryDirty) void saveSummary(previousDate, summaryText.value);
        else if (summaryTimer) clearTimeout(summaryTimer);
        summaryTimer = undefined;
        summaryDirty = false;
        summaryText.value = props.day?.summary ?? '';
        summaryStatus.value = 'idle';
    }
);

watch(
    () => props.day?.summary,
    (summary) => {
        if (!summaryDirty) summaryText.value = summary ?? '';
    }
);

function scheduleSummarySave() {
    summaryDirty = true;
    summaryStatus.value = 'dirty';
    if (summaryTimer) clearTimeout(summaryTimer);
    summaryTimer = setTimeout(() => {
        void saveSummary(dateKey(props.selectedDate), summaryText.value);
    }, 650);
}

function flushSummarySave() {
    if (summaryDirty) void saveSummary(dateKey(props.selectedDate), summaryText.value);
}

async function saveSummary(date: string, text: string) {
    if (summaryTimer) clearTimeout(summaryTimer);
    summaryTimer = undefined;
    if (summarySaveInFlight) {
        queuedSummarySave = { date, text };
        return;
    }

    summarySaveInFlight = true;
    if (date === dateKey(props.selectedDate)) summaryStatus.value = 'saving';
    try {
        await api.updateDaySummary(date, text);
        emit('updateSummary', date, text);
        if (date === dateKey(props.selectedDate) && summaryText.value === text) {
            summaryDirty = false;
            summaryStatus.value = 'saved';
        }
    } catch {
        if (date === dateKey(props.selectedDate)) {
            summaryDirty = true;
            summaryStatus.value = 'error';
        }
    } finally {
        summarySaveInFlight = false;
        const queued = queuedSummarySave;
        queuedSummarySave = null;
        if (queued) void saveSummary(queued.date, queued.text);
    }
}

onBeforeUnmount(() => {
    if (summaryDirty) void saveSummary(dateKey(props.selectedDate), summaryText.value);
});

const total = computed(() => totalMinutes(props.day));
const target = computed(() => props.day?.workingMinutes ?? (isWeekend(props.selectedDate) ? 0 : 480));
const completion = computed(() => (target.value ? Math.min(100, Math.round((total.value / target.value) * 100)) : total.value ? 100 : 0));
const sortedLogs = computed(() => [...(props.day?.worklogs ?? [])].sort((a, b) => b.durationInMinutes - a.durationInMinutes));
const unsyncedLogs = computed(() => sortedLogs.value.filter((log) => !log.synced));
const maxDuration = computed(() => Math.max(...sortedLogs.value.map((log) => log.durationInMinutes), 1));
const isToday = computed(() => isSameDay(props.selectedDate, today));
const isNonWorking = computed(() => props.day?.nonWorkingDay ?? isWeekend(props.selectedDate));
const isVacation = computed(() => props.day?.vacation ?? false);
const dayKind = computed(() => {
    if (isVacation.value) return t('home.day.vacation');
    if (props.day?.reducedWorkingDay) return t('home.day.reduced');
    if (isWeekend(props.selectedDate)) return t('home.day.weekend');
    if (isNonWorking.value) return t('home.day.holiday');
    return t('home.day.workday');
});

const typeMeta: Record<string, { icon: unknown; iconClass: string; barClass: string }> = {
    DEVELOPMENT: {
        icon: Code2,
        iconClass: 'bg-[#e3eee5] text-[#315f43] dark:bg-[#293e30] dark:text-[#b8ddc4]',
        barClass: 'bg-[#527b60] dark:bg-[#83b393]'
    },
    PROCESS_MAINTENANCE: {
        icon: Users,
        iconClass: 'bg-[#e5eef3] text-[#41677a] dark:bg-[#293b45] dark:text-[#b4d5e5]',
        barClass: 'bg-[#65899a] dark:bg-[#91b6c6]'
    },
    TRAINING_AND_DEVELOPMENT: {
        icon: GraduationCap,
        iconClass: 'bg-[#f5ecd7] text-[#7b5e24] dark:bg-[#403722] dark:text-[#ead49c]',
        barClass: 'bg-[#b28a3e] dark:bg-[#d0ad60]'
    },
    DUTY: {
        icon: ShieldCheck,
        iconClass: 'bg-[#eee8f3] text-[#6e537d] dark:bg-[#392f41] dark:text-[#d4bde2]',
        barClass: 'bg-[#8c739b] dark:bg-[#b79ac6]'
    }
};

function meta(type: string) {
    return typeMeta[type] ?? typeMeta.DEVELOPMENT;
}

function taskTypeLabel(type: string) {
    return t(`taskTypes.${type}`);
}

function capitalize(value: string) {
    return value.charAt(0).toUpperCase() + value.slice(1);
}

function setNotice(date: string, text: string, kind: 'success' | 'error' = 'success') {
    if (date !== dateKey(props.selectedDate)) return;
    notice.value = text;
    noticeKind.value = kind;
}

function createWorklog(worklog: Worklog) {
    const date = dateKey(props.selectedDate);
    emit('createWorklog', date, worklog);
    showForm.value = false;
    setNotice(date, t('home.day.created', { task: taskLabel(worklog) }));
}

async function syncWorklog(worklog: Worklog, withNotice = true, date = dateKey(props.selectedDate)) {
    if (worklog.synced || syncingIds.value.has(worklog.id)) return false;

    syncingIds.value.add(worklog.id);
    try {
        const issueId = taskLabel(worklog);
        const moscowDateTime = moment.tz(
            `${date} ${worklog.startTime}`,
            'YYYY-MM-DD HH:mm',
            'Europe/Moscow'
        );
        const formattedDateTime = moscowDateTime.format('YYYY-MM-DD[T]HH:mm:ss.SSS') + '+0300';
        const jiraWorklogId = await clientApi
            .createWorklog(issueId, worklog.durationInMinutes, worklog.summary, formattedDateTime)
            .then((response) => response.data.id);
        const updatedWorklog = await api.updateWorklogSync(worklog.id, jiraWorklogId);
        emit('worklogSynced', date, updatedWorklog.data);
        if (withNotice) setNotice(date, t('home.day.syncSuccess', { task: issueId }));
        return true;
    } catch (error) {
        console.error(error);
        if (withNotice) setNotice(date, t('home.day.syncError', { task: taskLabel(worklog) }), 'error');
        return false;
    } finally {
        syncingIds.value.delete(worklog.id);
    }
}

async function syncAll() {
    const date = dateKey(props.selectedDate);
    const pending = [...unsyncedLogs.value];
    if (!pending.length || syncingAll.value) return;

    syncingAll.value = true;
    let failed = 0;
    for (const worklog of pending) {
        if (!(await syncWorklog(worklog, false, date))) failed += 1;
    }
    syncingAll.value = false;

    if (failed) {
        setNotice(date, t('home.day.syncAllError', { done: pending.length - failed, total: pending.length }), 'error');
    } else {
        setNotice(date, t('home.day.syncAllSuccess', { count: pending.length }));
    }
}

async function deleteWorklog(worklog: Worklog) {
    const date = dateKey(props.selectedDate);
    const confirmation = worklog.synced
        ? t('home.day.deleteConfirmSynced', { task: taskLabel(worklog) })
        : t('home.day.deleteConfirm', { task: taskLabel(worklog) });
    if (!window.confirm(confirmation)) return;

    deletingIds.value.add(worklog.id);
    try {
        await api.deleteWorklog(worklog.id);
        emit('deleteWorklog', date, worklog.id);
        setNotice(date, t('home.day.deleteSuccess', { task: taskLabel(worklog) }));
    } catch (error) {
        console.error(error);
        setNotice(date, t('home.day.deleteError', { task: taskLabel(worklog) }), 'error');
    } finally {
        deletingIds.value.delete(worklog.id);
    }
}

async function changeWorkingMinutes(direction: 1 | -1) {
    const date = dateKey(props.selectedDate);
    const newValue = target.value + direction * 30;
    if (dayActionPending.value || newValue < 0 || newValue > 24 * 60) return;

    dayActionPending.value = true;
    try {
        await api.updateWorkingMinutesCount(date, newValue);
        emit('updateWorkingMinutes', date, newValue);
    } catch (error) {
        console.error(error);
        setNotice(date, t('home.day.targetError'), 'error');
    } finally {
        dayActionPending.value = false;
    }
}

async function toggleNonWorking(value: boolean) {
    const date = dateKey(props.selectedDate);
    if (dayActionPending.value) return;

    dayActionPending.value = true;
    try {
        const response = await api.updateDayNonWorkingStatus(date, value);
        emit('updateNonWorking', date, value, response.data);
    } catch (error) {
        console.error(error);
        setNotice(date, t('home.day.statusError'), 'error');
    } finally {
        dayActionPending.value = false;
    }
}

async function toggleVacation(value: boolean) {
    const date = dateKey(props.selectedDate);
    if (dayActionPending.value) return;

    dayActionPending.value = true;
    try {
        await api.updateDayVacation(date, value);
        emit('updateVacation', date, value);
        if (value) showForm.value = false;
    } catch (error) {
        console.error(error);
        setNotice(date, t('home.day.vacationError'), 'error');
    } finally {
        dayActionPending.value = false;
    }
}
</script>

<template>
    <section aria-labelledby="day-heading" class="min-w-0 overflow-hidden rounded-2xl border border-border bg-card shadow-xs">
        <div class="p-4">
            <div class="flex flex-wrap items-start justify-between gap-2">
                <div>
                    <div class="mb-0.5 flex items-center gap-2 text-xs text-muted-foreground">
                        <span>{{ isToday ? t('home.day.today') : capitalize(format(selectedDate, 'EEEE', { locale: dateLocale })) }}</span>
                        <span aria-hidden="true">·</span>
                        <span>{{ dayKind }}</span>
                    </div>
                    <h2 id="day-heading" class="m-0 text-xl font-bold capitalize tracking-[-0.035em] sm:text-2xl">
                        {{ format(selectedDate, 'd MMMM', { locale: dateLocale }) }}
                    </h2>
                </div>
                <div class="flex items-center gap-1">
                    <UiButton variant="ghost" size="sm" class="mr-1 px-3" :disabled="isToday" @click="emit('selectDate', today)">{{ t('home.day.today') }}</UiButton>
                    <UiButton variant="outline" size="sm" class="size-9 px-0" :aria-label="t('home.day.previous')" @click="emit('selectDate', addDays(selectedDate, -1))">
                        <ChevronLeft class="size-4" aria-hidden="true" />
                    </UiButton>
                    <UiButton variant="outline" size="sm" class="size-9 px-0" :aria-label="t('home.day.next')" @click="emit('selectDate', addDays(selectedDate, 1))">
                        <ChevronRight class="size-4" aria-hidden="true" />
                    </UiButton>
                </div>
            </div>

            <div class="mt-3 flex flex-wrap items-center gap-2">
                <div v-if="!isNonWorking && !isVacation" class="flex items-center gap-1 text-xs text-muted-foreground">
                    <span class="mr-1">{{ t('home.day.targetLabel') }}</span>
                    <UiButton
                        variant="outline"
                        size="sm"
                        class="size-8 px-0"
                        :aria-label="t('home.day.decreaseTarget')"
                        :disabled="dayActionPending || target <= 0"
                        @click="changeWorkingMinutes(-1)"
                    >
                        <Minus class="size-3.5" aria-hidden="true" />
                    </UiButton>
                    <span class="min-w-16 text-center font-mono text-xs font-semibold text-foreground">{{ duration(target) }}</span>
                    <UiButton
                        variant="outline"
                        size="sm"
                        class="size-8 px-0"
                        :aria-label="t('home.day.increaseTarget')"
                        :disabled="dayActionPending || target >= 24 * 60"
                        @click="changeWorkingMinutes(1)"
                    >
                        <Plus class="size-3.5" aria-hidden="true" />
                    </UiButton>
                </div>
                <UiButton
                    :variant="isNonWorking ? 'secondary' : 'outline'"
                    size="sm"
                    :aria-pressed="isNonWorking"
                    :title="isNonWorking ? t('home.day.markWorking') : t('home.day.markNonWorking')"
                    :disabled="dayActionPending"
                    @click="toggleNonWorking(!isNonWorking)"
                >
                    <CalendarCheck v-if="isNonWorking" class="size-3.5" aria-hidden="true" />
                    <CalendarX v-else class="size-3.5" aria-hidden="true" />
                    {{ t('home.day.nonWorking') }}
                </UiButton>
                <UiButton
                    :variant="isVacation ? 'secondary' : 'outline'"
                    size="sm"
                    :aria-pressed="isVacation"
                    :title="isVacation ? t('home.day.unmarkVacation') : t('home.day.markVacation')"
                    :disabled="dayActionPending"
                    @click="toggleVacation(!isVacation)"
                >
                    <Umbrella class="size-3.5" aria-hidden="true" />
                    {{ t('home.day.vacationButton') }}
                </UiButton>
            </div>

            <p
                v-if="notice"
                :role="noticeKind === 'error' ? 'alert' : 'status'"
                :class="cn(
                    'mt-3 rounded-md px-2.5 py-1.5 text-xs font-medium',
                    noticeKind === 'error'
                        ? 'bg-destructive/10 text-destructive'
                        : 'bg-[#e3eee5] text-[#315f43] dark:bg-[#293e30] dark:text-[#b8ddc4]'
                )"
            >
                {{ notice }}
            </p>

            <div class="mt-4">
                <div class="mb-1.5 flex flex-wrap items-end justify-between gap-2">
                    <div>
                        <span class="mr-2 font-mono text-lg font-semibold tracking-[-0.04em]">{{ duration(total) }}</span>
                        <span class="text-xs text-muted-foreground">{{ target ? t('home.day.of', { duration: duration(target) }) : t('home.day.noTarget') }}</span>
                    </div>
                    <span class="font-mono text-xs font-semibold text-primary">{{ completion }}%</span>
                </div>
                <UiProgress :value="completion" class="h-1.5" :aria-label="t('home.day.progressAria', { completion })" />
                <p class="mb-0 mt-1.5 text-xs text-muted-foreground">
                    <template v-if="target && total < target">{{ t('home.day.remaining', { duration: duration(target - total) }) }}</template>
                    <template v-else-if="target">{{ t('home.day.targetComplete') }}</template>
                    <template v-else>{{ t('home.day.canLog') }}</template>
                </p>
                <div class="mt-3 border-t border-border pt-3">
                    <div class="mb-1.5 flex flex-wrap items-center justify-between gap-2">
                        <label for="day-summary" class="flex items-center gap-2 text-xs font-semibold">
                            <NotebookPen class="size-3.5 text-primary" aria-hidden="true" /> {{ t('home.day.summary') }}
                        </label>
                        <span
                            role="status"
                            class="flex items-center gap-1.5 text-xs"
                            :class="summaryStatus === 'error' ? 'text-destructive' : 'text-muted-foreground'"
                        >
                            <LoaderCircle v-if="summaryStatus === 'saving'" class="size-3 animate-spin" aria-hidden="true" />
                            <CheckCircle2 v-else-if="summaryStatus === 'saved'" class="size-3 text-primary" aria-hidden="true" />
                            <CircleAlert v-else-if="summaryStatus === 'error'" class="size-3" aria-hidden="true" />
                            <CircleDashed v-else-if="summaryStatus === 'dirty'" class="size-3" aria-hidden="true" />
                            {{ summaryStatusText }}
                        </span>
                    </div>
                    <textarea
                        id="day-summary"
                        v-model="summaryText"
                        rows="2"
                        :placeholder="t('home.day.summaryPlaceholder')"
                        class="min-h-16 w-full resize-y rounded-lg border border-input bg-background px-2.5 py-2 text-sm leading-relaxed text-foreground outline-none transition-[border-color,box-shadow] placeholder:text-muted-foreground/70 focus:border-ring focus:ring-2 focus:ring-ring/20"
                        @input="scheduleSummarySave"
                        @blur="flushSummarySave"
                    />
                </div>
            </div>
        </div>

        <div class="border-t border-border px-4 py-3">
            <div class="mb-2 flex flex-wrap items-center gap-2">
                <h3 class="m-0 text-sm font-bold">
                    {{ t('home.day.logsTitle') }}
                    <span class="ml-1 font-normal text-muted-foreground">· {{ sortedLogs.length }}</span>
                </h3>
                <div class="ml-auto flex flex-wrap items-center gap-2">
                    <UiButton
                        v-if="unsyncedLogs.length"
                        variant="outline"
                        size="sm"
                        :disabled="syncingAll"
                        @click="syncAll"
                    >
                        <LoaderCircle v-if="syncingAll" class="size-3.5 animate-spin" aria-hidden="true" />
                        <CloudUpload v-else class="size-3.5" aria-hidden="true" />
                        {{ t('home.day.syncAll', { count: unsyncedLogs.length }) }}
                    </UiButton>
                    <UiButton
                        v-if="!isVacation"
                        :variant="showForm ? 'secondary' : 'default'"
                        size="sm"
                        :aria-expanded="showForm"
                        @click="showForm = !showForm"
                    >
                        <X v-if="showForm" class="size-3.5" aria-hidden="true" />
                        <Plus v-else class="size-3.5" aria-hidden="true" />
                        {{ showForm ? t('home.day.close') : t('home.day.add') }}
                    </UiButton>
                </div>
            </div>

            <div v-if="showForm && !isVacation" class="new-worklog-form my-3 rounded-lg border border-border bg-muted/45 p-3">
                <WorklogForm :key="dateKey(selectedDate)" :date="dateKey(selectedDate)" @createWorklog="createWorklog" />
            </div>

            <div v-if="!sortedLogs.length" class="py-5 text-center text-sm text-muted-foreground">
                {{ t('home.day.empty') }}
            </div>

            <article v-for="log in sortedLogs" v-else :key="log.id" class="border-b border-border py-3 last:border-b-0 last:pb-1">
                <div class="flex gap-2.5">
                    <div :class="cn('flex size-8 shrink-0 items-center justify-center rounded-md', meta(log.task.type).iconClass)" :title="taskTypeLabel(log.task.type)">
                        <component :is="meta(log.task.type).icon" class="size-4" aria-hidden="true" />
                    </div>
                    <div class="min-w-0 flex-1">
                        <div class="min-w-0">
                            <div class="mb-0.5 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                                <span class="shrink-0 font-mono text-sm font-semibold tracking-[-0.03em] text-foreground">{{ duration(log.durationInMinutes) }}</span>
                                <div
                                    class="h-0.5 w-16 shrink-0 overflow-hidden rounded-full bg-secondary sm:w-20"
                                    :title="t('home.day.relativeVolume', { percent: Math.round((log.durationInMinutes / maxDuration) * 100) })"
                                >
                                    <div
                                        :class="cn('h-full rounded-full', meta(log.task.type).barClass)"
                                        :style="{ width: `${Math.max(8, (log.durationInMinutes / maxDuration) * 100)}%` }"
                                        aria-hidden="true"
                                    />
                                </div>
                                <span aria-hidden="true">·</span>
                                <span class="font-mono font-semibold text-foreground">{{ taskLabel(log) }}</span>
                                <span aria-hidden="true">·</span>
                                <span>{{ taskTypeLabel(log.task.type) }}</span>
                            </div>
                            <h4 class="m-0 text-sm font-semibold leading-snug">{{ log.task.title }}</h4>
                        </div>
                        <p class="mb-0 mt-1 max-w-[68ch] text-sm leading-relaxed text-muted-foreground">
                            {{ log.summary || t('home.day.noSummary') }}
                        </p>
                        <div class="mt-2 flex flex-wrap items-center gap-x-2 gap-y-1.5">
                            <span class="shrink-0 font-mono text-xs text-muted-foreground">{{ log.startTime.slice(0, 5) }}</span>
                            <span
                                :class="cn('flex shrink-0 items-center gap-1 text-xs font-medium', log.synced ? 'text-primary' : 'text-[#8a6727] dark:text-[#dec485]')"
                                :title="log.synced ? t('home.day.syncedTitle') : t('home.day.unsyncedTitle')"
                            >
                                <CheckCircle2 v-if="log.synced" class="size-3" aria-hidden="true" />
                                <CircleDashed v-else class="size-3" aria-hidden="true" />
                                {{ log.synced ? t('home.day.inJira') : t('home.day.draft') }}
                            </span>
                            <div class="ml-auto flex flex-wrap items-center gap-1.5">
                                <UiButton
                                    v-if="!log.synced"
                                    variant="outline"
                                    size="sm"
                                    class="h-8 px-2 text-xs"
                                    :disabled="syncingAll || syncingIds.has(log.id)"
                                    @click="syncWorklog(log)"
                                >
                                    <LoaderCircle v-if="syncingIds.has(log.id)" class="size-3 animate-spin" aria-hidden="true" />
                                    <RefreshCw v-else class="size-3" aria-hidden="true" />
                                    {{ t('home.day.sync') }}
                                </UiButton>
                                <UiButton
                                    variant="ghost"
                                    size="sm"
                                    class="h-8 px-2 text-xs text-destructive hover:bg-destructive/10"
                                    :aria-label="t('home.day.deleteAria', { task: taskLabel(log) })"
                                    :disabled="syncingAll || syncingIds.has(log.id) || deletingIds.has(log.id)"
                                    @click="deleteWorklog(log)"
                                >
                                    <LoaderCircle v-if="deletingIds.has(log.id)" class="size-3 animate-spin" aria-hidden="true" />
                                    <Trash2 v-else class="size-3" aria-hidden="true" />
                                    {{ t('home.day.delete') }}
                                </UiButton>
                            </div>
                        </div>
                    </div>
                </div>
            </article>
        </div>
    </section>
</template>

<style scoped>
.new-worklog-form :deep(.container) {
    max-width: none;
    padding: 0;
}

.new-worklog-form :deep(.form-control) {
    min-height: 40px;
    border-color: oklch(var(--input));
    background-color: oklch(var(--card));
    color: oklch(var(--foreground));
}

.new-worklog-form :deep(.form-control:focus) {
    border-color: oklch(var(--ring));
    box-shadow: 0 0 0 2px oklch(var(--ring) / 0.2);
}

.new-worklog-form :deep(.d-flex.gap-3) {
    flex-wrap: wrap;
    gap: 0.5rem !important;
}

.new-worklog-form :deep(#text-input) {
    min-width: 200px;
}

.new-worklog-form :deep(.btn-outline-primary) {
    min-height: 40px;
    border-color: oklch(var(--primary));
    color: oklch(var(--primary));
}

.new-worklog-form :deep(.btn-outline-primary:hover) {
    background-color: oklch(var(--primary));
    color: oklch(var(--primary-foreground));
}

.new-worklog-form :deep(.autocomplete-dropdown) {
    z-index: 10;
    background-color: oklch(var(--card));
    color: oklch(var(--foreground));
    text-align: left;
}
</style>
