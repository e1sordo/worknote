<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { addMonths, differenceInCalendarWeeks, isWeekend, startOfMonth, startOfToday, startOfWeek } from 'date-fns';
import { CircleAlert } from '@lucide/vue';
import { useI18n } from 'vue-i18n';
import api, { type DayInfo, type Worklog } from '@/api/backend-api';
import HomeHeader from '@/components/home-v2/HomeHeader.vue';
import CalendarRibbon from '@/components/home-v2/CalendarRibbon.vue';
import DayDetails from '@/components/home-v2/DayDetails.vue';
import ProgressSidebar from '@/components/home-v2/ProgressSidebar.vue';
import UiButton from '@/components/ui/button/Button.vue';
import { dateKey } from '@/utils/home';

const { t } = useI18n();
const today = startOfToday();
const selectedDate = ref(today);
const monthOffset = ref(0);
const days = reactive<Record<string, DayInfo>>({});
const loading = ref(true);
const error = ref('');
const warning = ref('');
let requestId = 0;

const selectedDay = computed(() => days[dateKey(selectedDate.value)]);
const unsyncedCount = computed(() =>
    Object.values(days).reduce(
        (sum, day) => sum + day.worklogs.filter((worklog) => !worklog.synced).length,
        0
    )
);

async function loadCalendar() {
    const currentRequest = ++requestId;
    loading.value = true;
    error.value = '';
    warning.value = '';
    const firstVisibleWeek = startOfWeek(addMonths(startOfMonth(today), monthOffset.value - 1), { weekStartsOn: 1 });
    const currentWeek = startOfWeek(today, { weekStartsOn: 1 });
    const pastWeeks = Math.max(0, differenceInCalendarWeeks(currentWeek, firstVisibleWeek, { weekStartsOn: 1 }));
    const futureWeeks = 18 + Math.max(0, monthOffset.value) * 4;
    const [pastResult, futureResult] = await Promise.allSettled([
        api.weeks(pastWeeks),
        api.futureWeeks(futureWeeks)
    ]);
    if (currentRequest !== requestId) return;

    let loadedDays = 0;
    if (pastResult.status === 'fulfilled') {
        pastResult.value.data.forEach((day) => {
            days[day.date] = day;
        });
        loadedDays += pastResult.value.data.length;
    }
    if (futureResult.status === 'fulfilled') {
        futureResult.value.data.forEach((day) => {
            days[day.date] = day;
        });
        loadedDays += futureResult.value.data.length;
    }

    const failedRanges = [pastResult.status === 'rejected', futureResult.status === 'rejected'].filter(Boolean).length;
    if (failedRanges) {
        const reason = pastResult.status === 'rejected' ? pastResult.reason : futureResult.status === 'rejected' ? futureResult.reason : null;
        console.warn('Some calendar ranges could not be loaded', reason);
        if (!loadedDays && !Object.keys(days).length) {
            error.value = t('home.errors.load');
        } else {
            warning.value = t('home.errors.partial');
        }
    }
    if (currentRequest === requestId) loading.value = false;
}

function goToday() {
    selectedDate.value = today;
    if (monthOffset.value !== 0) monthOffset.value = 0;
}

function ensureDay(key: string) {
    if (!days[key]) {
        const date = new Date(`${key}T12:00:00`);
        days[key] = {
            date: key,
            nonWorkingDay: isWeekend(date),
            vacation: false,
            reducedWorkingDay: false,
            workingMinutes: isWeekend(date) ? 0 : 480,
            additionalInfo: '',
            summary: '',
            worklogs: []
        };
    }
    return days[key];
}

function createWorklog(date: string, worklog: Worklog) {
    ensureDay(date).worklogs.push(worklog);
}

function deleteWorklog(date: string, id: number) {
    const day = days[date];
    if (day) day.worklogs = day.worklogs.filter((worklog) => worklog.id !== id);
}

function syncWorklog(date: string, worklog: Worklog) {
    const day = days[date];
    if (!day) return;
    const index = day.worklogs.findIndex((item) => item.id === worklog.id);
    if (index >= 0) day.worklogs[index] = worklog;
}

function updateWorkingMinutes(date: string, minutes: number) {
    ensureDay(date).workingMinutes = minutes;
}

function updateNonWorking(date: string, value: boolean, workingMinutes: number) {
    const day = ensureDay(date);
    day.nonWorkingDay = value;
    day.workingMinutes = workingMinutes;
}

function updateVacation(date: string, value: boolean) {
    ensureDay(date).vacation = value;
}

function updateDaySummary(date: string, summary: string) {
    ensureDay(date).summary = summary;
}

onMounted(loadCalendar);
watch(monthOffset, loadCalendar);
</script>

<template>
    <div class="new-home bg-background text-foreground">
        <HomeHeader :unsynced-count="unsyncedCount" />

        <main class="mx-auto max-w-[1600px] px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
            <div v-if="error" role="alert" class="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-xl border border-destructive/30 bg-destructive/10 p-4">
                <div class="flex items-center gap-3">
                    <CircleAlert class="size-5 shrink-0 text-destructive" aria-hidden="true" />
                    <span>{{ error }}</span>
                </div>
                <UiButton variant="outline" @click="loadCalendar">{{ t('home.actions.retry') }}</UiButton>
            </div>

            <div v-if="warning" role="status" class="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-xl border border-[#d8bd7c] bg-[#f5ecd7] p-4 text-[#654d1c] dark:bg-[#403722] dark:text-[#ead49c]">
                <div class="flex items-center gap-3">
                    <CircleAlert class="size-5 shrink-0" aria-hidden="true" />
                    <span>{{ warning }}</span>
                </div>
                <UiButton variant="outline" @click="loadCalendar">{{ t('home.actions.refresh') }}</UiButton>
            </div>

            <CalendarRibbon
                v-model:month-offset="monthOffset"
                :selected-date="selectedDate"
                :days="days"
                @select-date="selectedDate = $event"
                @today="goToday"
            />

            <div class="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1fr)_330px] 2xl:grid-cols-[minmax(0,1fr)_360px]">
                <DayDetails
                    :selected-date="selectedDate"
                    :day="selectedDay"
                    @select-date="selectedDate = $event"
                    @create-worklog="createWorklog"
                    @delete-worklog="deleteWorklog"
                    @worklog-synced="syncWorklog"
                    @update-summary="updateDaySummary"
                    @update-working-minutes="updateWorkingMinutes"
                    @update-non-working="updateNonWorking"
                    @update-vacation="updateVacation"
                />
                <ProgressSidebar :days="days" />
            </div>

            <footer class="mt-8 flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                <span>{{ t('home.footer.title') }}</span>
                <span>{{ t('home.footer.description') }}</span>
            </footer>
        </main>
    </div>
</template>
