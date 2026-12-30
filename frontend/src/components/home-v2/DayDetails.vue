<script setup lang="ts">
import axios from 'axios';
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { addDays, format, isSameDay, isWeekend, startOfToday } from 'date-fns';
import { useI18n } from 'vue-i18n';
import moment from 'moment-timezone';
import {
    BriefcaseBusiness,
    CalendarX,
    Check,
    CheckCircle2,
    ChevronDown,
    ChevronLeft,
    ChevronRight,
    CircleAlert,
    CircleDashed,
    CloudUpload,
    LoaderCircle,
    Minus,
    MousePointer2,
    NotebookPen,
    Pencil,
    Plus,
    Umbrella
} from '@lucide/vue';
import {
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuLabel,
    DropdownMenuPortal,
    DropdownMenuRoot,
    DropdownMenuSeparator,
    DropdownMenuTrigger
} from 'reka-ui';
import UiButton from '@/components/ui/button/Button.vue';
import WorklogComposer from '@/components/home-v2/WorklogComposer.vue';
import api, { type DayInfo, type Worklog } from '@/api/backend-api';
import clientApi from '@/api/client-api';
import { dateKey, formatDuration, homeDateLocale, taskLabel, totalMinutes } from '@/utils/home';

const props = withDefaults(defineProps<{ selectedDate: Date; day?: DayInfo; loading?: boolean }>(), { loading: false });
const { t, locale } = useI18n();
const dateLocale = computed(() => homeDateLocale(locale.value));
const duration = (minutes: number) => formatDuration(minutes, t('time.shortHour'), t('time.shortMinute'));
const emit = defineEmits<{
    selectDate: [date: Date];
    createWorklog: [date: string, worklog: Worklog];
    updateWorklog: [date: string, worklog: Worklog];
    deleteWorklog: [date: string, id: number];
    updateSummary: [date: string, summary: string];
    updateWorkingMinutes: [date: string, minutes: number];
    updateNonWorking: [date: string, value: boolean, workingMinutes: number];
    updateVacation: [date: string, value: boolean];
}>();

const SNAP_MINUTES = 15;
const HOUR_HEIGHT = 80;
const today = startOfToday();
const syncingIds = ref<Set<number>>(new Set());
const deletingIds = ref<Set<number>>(new Set());
const editPendingIds = ref<Set<number>>(new Set());
const syncingAll = ref(false);
const dayActionPending = ref(false);
const syncErrors = ref<Record<number, string>>({});
const selectedWorklogId = ref<number | null>(null);
const draftEvent = ref<{ startTime: string; durationInMinutes: number } | null>(null);
const timelineScroll = ref<HTMLDivElement>();
const timelineBody = ref<HTMLDivElement>();
const now = ref(new Date());
let clockTimer: ReturnType<typeof setInterval> | undefined;

interface Notice {
    text: string;
    kind: 'success' | 'error';
    actionLabel?: string;
    action?: () => void;
}
const notice = ref<Notice | null>(null);
let noticeTimer: ReturnType<typeof setTimeout> | undefined;
const pendingDraftDeletion = ref<{ date: string; worklog: Worklog } | null>(null);
let draftDeletionTimer: ReturnType<typeof setTimeout> | undefined;

const total = computed(() => totalMinutes(props.day));
const workingTarget = computed(() => props.day?.workingMinutes ?? (isWeekend(props.selectedDate) ? 0 : 480));
const isToday = computed(() => isSameDay(props.selectedDate, today));
const isNonWorking = computed(() => props.day?.nonWorkingDay ?? isWeekend(props.selectedDate));
const isVacation = computed(() => props.day?.vacation ?? false);
const target = computed(() => isNonWorking.value || isVacation.value ? 0 : workingTarget.value);
const remainder = computed(() => Math.max(0, target.value - total.value));
const overtime = computed(() => target.value > 0 ? Math.max(0, total.value - target.value) : 0);
const sortedLogs = computed(() => [...(props.day?.worklogs ?? [])].sort((a, b) => a.startTime.localeCompare(b.startTime)));
const selectedWorklog = computed(() => sortedLogs.value.find((log) => log.id === selectedWorklogId.value) ?? null);
const pendingLogs = computed(() => sortedLogs.value.filter((log) => !log.synced || log.modifiedAfterSync || syncErrors.value[log.id]));
const barBase = computed(() => Math.max(total.value, target.value, 1));
const currentDayType = computed<'working' | 'nonWorking' | 'vacation'>(() => {
    if (isVacation.value) return 'vacation';
    return isNonWorking.value ? 'nonWorking' : 'working';
});
const dayKind = computed(() => {
    if (isVacation.value) return t('home.day.vacation');
    if (isNonWorking.value) return t('home.day.nonWorking');
    if (props.day?.reducedWorkingDay) return t('home.day.reduced');
    return t('home.day.workday');
});

const typeBarClasses: Record<string, string> = {
    DEVELOPMENT: 'bg-[#2f6f4c] dark:bg-[#72c895]',
    PROCESS_MAINTENANCE: 'bg-[#276c8c] dark:bg-[#74badb]',
    TRAINING_AND_DEVELOPMENT: 'bg-[#a36a00] dark:bg-[#e7b654]',
    DUTY: 'bg-[#76508f] dark:bg-[#c29bd7]',
    CLUBS_AND_EVENTS: 'bg-[#a44563] dark:bg-[#e49ab0]',
    ORGANIZING_ACTIVITIES: 'bg-[#71621f] dark:bg-[#c5b66b]',
    INTERVIEWS: 'bg-[#16766b] dark:bg-[#70c9bb]',
    ABSENCES: 'bg-[#5f6065] dark:bg-[#b1b3ba]'
};

function timeToMinutes(value: string) {
    const [hours, minutes] = value.split(':').map(Number);
    return hours * 60 + minutes;
}

function minutesToTime(value: number) {
    const normalized = Math.max(0, Math.min(24 * 60, value));
    if (normalized === 24 * 60) return '24:00';
    return `${String(Math.floor(normalized / 60)).padStart(2, '0')}:${String(normalized % 60).padStart(2, '0')}`;
}

function worklogEnd(worklog: Worklog) {
    return timeToMinutes(worklog.startTime) + worklog.durationInMinutes;
}

function positionedInterval(item: PositionedLog) {
    return `${minutesToTime(item.start)}–${minutesToTime(item.end)}`;
}

const defaultStartTime = computed(() => {
    const last = sortedLogs.value.at(-1);
    if (!last) return '10:00';
    return minutesToTime(Math.min(worklogEnd(last), 24 * 60 - 45));
});

const dayStart = computed(() => {
    const first = sortedLogs.value[0];
    if (!first) return 8 * 60;
    return Math.min(8 * 60, Math.floor(timeToMinutes(first.startTime) / 60) * 60);
});
const dayEnd = computed(() => {
    const resizing = resizeState.value;
    const resizingLog = resizing ? sortedLogs.value.find((log) => log.id === resizing.id) : null;
    const resizingEnd = resizing && resizingLog ? timeToMinutes(resizingLog.startTime) + resizing.currentDuration : 0;
    const lastEnd = Math.max(0, ...sortedLogs.value.map(worklogEnd), resizingEnd);
    return Math.min(24 * 60, Math.max(20 * 60, Math.ceil(lastEnd / 60) * 60));
});
const hours = computed(() => {
    const values: number[] = [];
    for (let value = dayStart.value; value <= dayEnd.value; value += 60) values.push(value);
    return values;
});
const timelineHeight = computed(() => ((dayEnd.value - dayStart.value) / 60) * HOUR_HEIGHT);
const currentTimeStyle = computed(() => {
    const minutes = now.value.getHours() * 60 + now.value.getMinutes();
    if (!isToday.value || minutes < dayStart.value || minutes > dayEnd.value) return null;
    return { top: `${((minutes - dayStart.value) / 60) * HOUR_HEIGHT}px` };
});

interface PositionedLog {
    log: Worklog;
    start: number;
    end: number;
    lane: number;
    lanes: number;
}

interface MoveState {
    id: number;
    pointerId: number;
    pointerStartY: number;
    originalStart: number;
    currentStart: number;
    moved: boolean;
}
const moveState = ref<MoveState | null>(null);

interface ResizeState {
    id: number;
    pointerId: number;
    pointerStartY: number;
    originalDuration: number;
    currentDuration: number;
    resized: boolean;
}
const resizeState = ref<ResizeState | null>(null);

const positionedLogs = computed(() => {
    const items: PositionedLog[] = sortedLogs.value.map((log) => {
        const start = moveState.value?.id === log.id ? moveState.value.currentStart : timeToMinutes(log.startTime);
        const duration = resizeState.value?.id === log.id ? resizeState.value.currentDuration : log.durationInMinutes;
        return { log, start, end: start + duration, lane: 0, lanes: 1 };
    }).sort((a, b) => a.start - b.start || a.end - b.end);

    let cluster: PositionedLog[] = [];
    let columns: PositionedLog[][] = [];
    let clusterEnd = -1;
    const finishCluster = () => {
        cluster.forEach((item) => { item.lanes = Math.max(1, columns.length); });
    };
    items.forEach((item) => {
        if (cluster.length && item.start >= clusterEnd) {
            finishCluster();
            cluster = [];
            columns = [];
        }
        if (!cluster.length) clusterEnd = item.end;
        cluster.push(item);
        let lane = columns.findIndex((column) => column.every((other) => other.end <= item.start));
        if (lane < 0) lane = columns.length;
        item.lane = lane;
        if (!columns[lane]) columns[lane] = [];
        columns[lane].push(item);
        clusterEnd = Math.max(clusterEnd, item.end);
    });
    finishCluster();
    return items;
});

function eventStyle(item: PositionedLog) {
    const width = 100 / item.lanes;
    const verticalInset = item.end - item.start === SNAP_MINUTES ? 1 : 2;
    return {
        top: `${((item.start - dayStart.value) / 60) * HOUR_HEIGHT + verticalInset}px`,
        height: `${Math.max(18, ((item.end - item.start) / 60) * HOUR_HEIGHT - verticalInset * 2)}px`,
        left: `calc(${item.lane * width}% + 4px)`,
        width: `calc(${width}% - 8px)`
    };
}

interface CreationState {
    pointerId: number;
    anchor: number;
    start: number;
    end: number;
}
const creationState = ref<CreationState | null>(null);

function snappedMinute(event: PointerEvent) {
    const body = timelineBody.value;
    if (!body) return dayStart.value;
    const rect = body.getBoundingClientRect();
    const raw = dayStart.value + ((event.clientY - rect.top) / HOUR_HEIGHT) * 60;
    return Math.max(dayStart.value, Math.min(dayEnd.value, Math.round(raw / SNAP_MINUTES) * SNAP_MINUTES));
}

function onCanvasPointerDown(event: PointerEvent) {
    if (event.button !== 0 || isVacation.value || props.loading) return;
    const minute = Math.min(snappedMinute(event), dayEnd.value - SNAP_MINUTES);
    creationState.value = { pointerId: event.pointerId, anchor: minute, start: minute, end: Math.min(dayEnd.value, minute + 30) };
    selectedWorklogId.value = null;
    draftEvent.value = null;
    timelineBody.value?.setPointerCapture(event.pointerId);
    event.preventDefault();
}

function onCanvasPointerMove(event: PointerEvent) {
    const creation = creationState.value;
    if (!creation || creation.pointerId !== event.pointerId) return;
    const minute = snappedMinute(event);
    if (minute >= creation.anchor) {
        creation.start = creation.anchor;
        creation.end = Math.max(creation.anchor + SNAP_MINUTES, Math.min(minute, dayEnd.value));
    } else {
        creation.start = Math.max(dayStart.value, minute);
        creation.end = creation.anchor;
    }
}

function onCanvasPointerUp(event: PointerEvent) {
    const creation = creationState.value;
    if (!creation || creation.pointerId !== event.pointerId) return;
    draftEvent.value = {
        startTime: minutesToTime(creation.start),
        durationInMinutes: Math.max(SNAP_MINUTES, creation.end - creation.start)
    };
    creationState.value = null;
}

const previewStyle = computed(() => {
    const source = creationState.value
        ? { startTime: minutesToTime(creationState.value.start), durationInMinutes: creationState.value.end - creationState.value.start }
        : draftEvent.value;
    if (!source) return null;
    const start = timeToMinutes(source.startTime);
    return {
        top: `${((start - dayStart.value) / 60) * HOUR_HEIGHT}px`,
        height: `${(source.durationInMinutes / 60) * HOUR_HEIGHT}px`
    };
});

function selectWorklog(worklog: Worklog) {
    selectedWorklogId.value = worklog.id;
    draftEvent.value = null;
}

function eventDescription(worklog: Worklog) {
    return worklog.summary?.trim() || format(props.selectedDate, 'd MMMM yyyy', { locale: dateLocale.value });
}

function onEventPointerDown(event: PointerEvent, worklog: Worklog) {
    if (event.button !== 0 || editPendingIds.value.has(worklog.id)) return;
    selectWorklog(worklog);
    const start = timeToMinutes(worklog.startTime);
    moveState.value = {
        id: worklog.id,
        pointerId: event.pointerId,
        pointerStartY: event.clientY,
        originalStart: start,
        currentStart: start,
        moved: false
    };
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
    event.preventDefault();
}

function onEventPointerMove(event: PointerEvent, worklog: Worklog) {
    const move = moveState.value;
    if (!move || move.id !== worklog.id || move.pointerId !== event.pointerId) return;
    const delta = Math.round(((event.clientY - move.pointerStartY) / HOUR_HEIGHT) * 60 / SNAP_MINUTES) * SNAP_MINUTES;
    if (delta !== 0) move.moved = true;
    move.currentStart = Math.max(dayStart.value, Math.min(dayEnd.value - worklog.durationInMinutes, move.originalStart + delta));
}

async function onEventPointerUp(event: PointerEvent, worklog: Worklog) {
    const move = moveState.value;
    if (!move || move.id !== worklog.id || move.pointerId !== event.pointerId) return;
    const nextStart = move.currentStart;
    const changed = move.moved && nextStart !== move.originalStart;
    moveState.value = null;
    if (changed) await persistMove(worklog, minutesToTime(nextStart));
}

function onResizePointerDown(event: PointerEvent, worklog: Worklog) {
    if (event.button !== 0 || editPendingIds.value.has(worklog.id)) return;
    selectWorklog(worklog);
    resizeState.value = {
        id: worklog.id,
        pointerId: event.pointerId,
        pointerStartY: event.clientY,
        originalDuration: worklog.durationInMinutes,
        currentDuration: worklog.durationInMinutes,
        resized: false
    };
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
    event.preventDefault();
}

function onResizePointerMove(event: PointerEvent, worklog: Worklog) {
    const resize = resizeState.value;
    if (!resize || resize.id !== worklog.id || resize.pointerId !== event.pointerId) return;
    const delta = Math.round(((event.clientY - resize.pointerStartY) / HOUR_HEIGHT) * 60 / SNAP_MINUTES) * SNAP_MINUTES;
    if (delta !== 0) resize.resized = true;
    const maximumDuration = 24 * 60 - timeToMinutes(worklog.startTime);
    resize.currentDuration = Math.max(SNAP_MINUTES, Math.min(maximumDuration, resize.originalDuration + delta));
}

async function onResizePointerUp(event: PointerEvent, worklog: Worklog) {
    const resize = resizeState.value;
    if (!resize || resize.id !== worklog.id || resize.pointerId !== event.pointerId) return;
    const nextDuration = resize.currentDuration;
    const changed = resize.resized && nextDuration !== resize.originalDuration;
    resizeState.value = null;
    if (changed) await persistResize(worklog, nextDuration);
}

async function resizeByKeyboard(worklog: Worklog, direction: 1 | -1) {
    if (editPendingIds.value.has(worklog.id)) return;
    const maximumDuration = 24 * 60 - timeToMinutes(worklog.startTime);
    const nextDuration = Math.max(SNAP_MINUTES, Math.min(maximumDuration, worklog.durationInMinutes + direction * SNAP_MINUTES));
    if (nextDuration !== worklog.durationInMinutes) await persistResize(worklog, nextDuration);
}

function cancelTimelineInteractions() {
    creationState.value = null;
    moveState.value = null;
    resizeState.value = null;
}

async function moveByKeyboard(worklog: Worklog, direction: 1 | -1) {
    if (editPendingIds.value.has(worklog.id)) return;
    const start = timeToMinutes(worklog.startTime);
    const nextStart = Math.max(dayStart.value, Math.min(dayEnd.value - worklog.durationInMinutes, start + direction * SNAP_MINUTES));
    if (nextStart !== start) await persistMove(worklog, minutesToTime(nextStart));
}

async function persistMove(worklog: Worklog, startTime: string) {
    editPendingIds.value.add(worklog.id);
    try {
        const response = await api.updateWorklog(worklog.id, startTime, worklog.durationInMinutes, worklog.summary);
        emit('updateWorklog', dateKey(props.selectedDate), response.data);
        setNotice(t('home.day.moveSuccess', { task: taskLabel(worklog), time: startTime }));
    } catch (error) {
        console.error(error);
        setNotice(t('home.day.editError', { reason: errorReason(error) }), 'error');
    } finally {
        editPendingIds.value.delete(worklog.id);
    }
}

async function persistResize(worklog: Worklog, durationInMinutes: number) {
    editPendingIds.value.add(worklog.id);
    try {
        const response = await api.updateWorklog(worklog.id, worklog.startTime, durationInMinutes, worklog.summary);
        emit('updateWorklog', dateKey(props.selectedDate), response.data);
        setNotice(t('home.day.resizeSuccess', { task: taskLabel(worklog), duration: duration(durationInMinutes) }));
    } catch (error) {
        console.error(error);
        setNotice(t('home.day.editError', { reason: errorReason(error) }), 'error');
    } finally {
        editPendingIds.value.delete(worklog.id);
    }
}

function createWorklog(worklog: Worklog) {
    emit('createWorklog', dateKey(props.selectedDate), worklog);
    selectedWorklogId.value = worklog.id;
    draftEvent.value = null;
    setNotice(t('home.day.created', { task: taskLabel(worklog) }));
}

function updateWorklog(worklog: Worklog) {
    emit('updateWorklog', dateKey(props.selectedDate), worklog);
    selectedWorklogId.value = worklog.id;
    setNotice(t('home.day.editSuccess', { task: taskLabel(worklog) }));
}

function requestCreate() {
    if (isVacation.value) return;
    selectedWorklogId.value = null;
    draftEvent.value = { startTime: defaultStartTime.value, durationInMinutes: 30 };
}

function clearSelection() {
    selectedWorklogId.value = null;
    draftEvent.value = null;
}

function setNotice(text: string, kind: 'success' | 'error' = 'success', action?: { label: string; run: () => void }) {
    if (noticeTimer) clearTimeout(noticeTimer);
    notice.value = { text, kind, actionLabel: action?.label, action: action?.run };
    noticeTimer = setTimeout(() => { notice.value = null; }, action ? 6500 : 4500);
}

function runNoticeAction() {
    const action = notice.value?.action;
    notice.value = null;
    action?.();
}

function errorReason(error: unknown) {
    if (axios.isAxiosError(error)) {
        const data = error.response?.data;
        if (typeof data === 'string' && data.trim()) return data;
        if (data && typeof data.message === 'string') return data.message;
        return error.message;
    }
    return error instanceof Error ? error.message : String(error);
}

async function syncWorklog(worklog: Worklog, withNotice = true, date = dateKey(props.selectedDate)) {
    if (syncingIds.value.has(worklog.id)) return false;
    syncingIds.value.add(worklog.id);
    delete syncErrors.value[worklog.id];
    try {
        const issueId = taskLabel(worklog);
        const moscowDateTime = moment.tz(`${date} ${worklog.startTime}`, 'YYYY-MM-DD HH:mm', 'Europe/Moscow');
        const formattedDateTime = moscowDateTime.format('YYYY-MM-DD[T]HH:mm:ss.SSS') + '+0300';
        const shouldUpdate = worklog.synced && Boolean(worklog.jiraId);
        let jiraWorklogId = worklog.jiraId;
        if (shouldUpdate) {
            await clientApi.updateWorklog(issueId, worklog.jiraId, worklog.durationInMinutes, worklog.summary, formattedDateTime);
        } else {
            const response = await clientApi.createWorklog(issueId, worklog.durationInMinutes, worklog.summary, formattedDateTime);
            jiraWorklogId = response.data.id;
        }
        const updatedWorklog = await api.updateWorklogSync(worklog.id, jiraWorklogId);
        emit('updateWorklog', date, updatedWorklog.data);
        if (withNotice) setNotice(t(shouldUpdate ? 'home.day.resyncSuccess' : 'home.day.syncSuccess', { task: issueId }));
        return true;
    } catch (error) {
        console.error(error);
        const reason = errorReason(error);
        syncErrors.value[worklog.id] = reason;
        if (withNotice) {
            setNotice(t('home.day.syncErrorReason', { task: taskLabel(worklog), reason }), 'error', {
                label: t('home.day.retry'),
                run: () => void syncWorklog(worklog)
            });
        }
        return false;
    } finally {
        syncingIds.value.delete(worklog.id);
    }
}

async function syncAll() {
    const date = dateKey(props.selectedDate);
    const pending = [...pendingLogs.value];
    if (!pending.length || syncingAll.value) return;
    syncingAll.value = true;
    let failed = 0;
    for (const worklog of pending) {
        if (!(await syncWorklog(worklog, false, date))) failed += 1;
    }
    syncingAll.value = false;
    if (failed) {
        setNotice(t('home.day.syncAllError', { done: pending.length - failed, total: pending.length }), 'error');
    } else {
        setNotice(t('home.day.syncAllSuccess', { count: pending.length }));
    }
}

function undoDraftDeletion() {
    const pending = pendingDraftDeletion.value;
    if (!pending) return;
    if (draftDeletionTimer) clearTimeout(draftDeletionTimer);
    pendingDraftDeletion.value = null;
    emit('createWorklog', pending.date, pending.worklog);
    selectedWorklogId.value = pending.worklog.id;
    setNotice(t('home.day.deleteRestored', { task: taskLabel(pending.worklog) }));
}

async function finalizeDraftDeletion() {
    const pending = pendingDraftDeletion.value;
    if (!pending) return;
    if (draftDeletionTimer) clearTimeout(draftDeletionTimer);
    pendingDraftDeletion.value = null;
    notice.value = null;
    try {
        await api.deleteWorklog(pending.worklog.id);
    } catch (error) {
        console.error(error);
        emit('createWorklog', pending.date, pending.worklog);
        setNotice(t('home.day.deleteError', { task: taskLabel(pending.worklog), reason: errorReason(error) }), 'error');
    }
}

async function deleteWorklog(worklog: Worklog) {
    const date = dateKey(props.selectedDate);
    if (!worklog.synced) {
        clearSelection();
        if (pendingDraftDeletion.value) await finalizeDraftDeletion();
        emit('deleteWorklog', date, worklog.id);
        pendingDraftDeletion.value = { date, worklog };
        setNotice(t('home.day.deleteDraftNotice', { task: taskLabel(worklog) }), 'success', {
            label: t('home.day.undo'),
            run: undoDraftDeletion
        });
        draftDeletionTimer = setTimeout(() => void finalizeDraftDeletion(), 6000);
        return;
    }

    if (!window.confirm(t('home.day.deleteConfirmJira', { task: taskLabel(worklog) }))) return;
    clearSelection();
    deletingIds.value.add(worklog.id);
    try {
        try {
            await clientApi.deleteWorklog(taskLabel(worklog), worklog.jiraId);
        } catch (error) {
            if (!axios.isAxiosError(error) || error.response?.status !== 404) throw error;
        }
        await api.deleteWorklog(worklog.id);
        emit('deleteWorklog', date, worklog.id);
        setNotice(t('home.day.deleteSuccess', { task: taskLabel(worklog) }));
    } catch (error) {
        console.error(error);
        setNotice(t('home.day.deleteError', { task: taskLabel(worklog), reason: errorReason(error) }), 'error');
    } finally {
        deletingIds.value.delete(worklog.id);
    }
}

async function applyNonWorking(value: boolean, date: string) {
    const response = await api.updateDayNonWorkingStatus(date, value);
    emit('updateNonWorking', date, value, response.data);
}

async function applyVacation(value: boolean, date: string) {
    await api.updateDayVacation(date, value);
    emit('updateVacation', date, value);
}

async function setDayType(value: 'working' | 'nonWorking' | 'vacation') {
    const date = dateKey(props.selectedDate);
    if (dayActionPending.value) return;
    dayActionPending.value = true;
    try {
        if (value === 'working') {
            if (isVacation.value) await applyVacation(false, date);
            if (isNonWorking.value) await applyNonWorking(false, date);
        } else if (value === 'nonWorking') {
            if (isVacation.value) await applyVacation(false, date);
            if (!isNonWorking.value) await applyNonWorking(true, date);
        } else {
            if (!isVacation.value) await applyVacation(true, date);
        }
    } catch (error) {
        console.error(error);
        setNotice(t('home.day.statusErrorReason', { reason: errorReason(error) }), 'error');
    } finally {
        dayActionPending.value = false;
    }
}

async function changeWorkingMinutes(direction: 1 | -1) {
    const date = dateKey(props.selectedDate);
    const newValue = workingTarget.value + direction * 30;
    if (dayActionPending.value || newValue < 0 || newValue > 24 * 60) return;
    dayActionPending.value = true;
    try {
        await api.updateWorkingMinutesCount(date, newValue);
        emit('updateWorkingMinutes', date, newValue);
    } catch (error) {
        console.error(error);
        setNotice(t('home.day.targetError'), 'error');
    } finally {
        dayActionPending.value = false;
    }
}

type SummaryStatus = 'idle' | 'dirty' | 'saving' | 'saved' | 'error';
const summaryText = ref(props.day?.summary ?? '');
const summaryEditor = ref<HTMLDivElement>();
const summaryStatus = ref<SummaryStatus>('idle');
let summaryDirty = false;
let summaryTimer: ReturnType<typeof setTimeout> | undefined;
let summarySaveInFlight = false;
let queuedSummarySave: { date: string; text: string } | null = null;
const summaryStatusText = computed(() => ({
    idle: t('home.day.notesPrivate'),
    dirty: t('home.day.summaryDirty'),
    saving: t('home.day.summarySaving'),
    saved: t('home.day.summarySaved'),
    error: t('home.day.summaryError')
})[summaryStatus.value]);

function scheduleSummarySave() {
    summaryDirty = true;
    summaryStatus.value = 'dirty';
    if (summaryTimer) clearTimeout(summaryTimer);
    summaryTimer = setTimeout(() => void saveSummary(dateKey(props.selectedDate), summaryText.value), 650);
}

function syncSummaryEditor() {
    if (summaryEditor.value && summaryEditor.value.innerText !== summaryText.value) {
        summaryEditor.value.innerText = summaryText.value;
    }
}

function onSummaryInput(event: Event) {
    summaryText.value = (event.currentTarget as HTMLElement).innerText.replace(/\n$/, '');
    scheduleSummarySave();
}

function commitSummary() {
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

async function scrollToWorkingHours() {
    await nextTick();
    const first = sortedLogs.value[0];
    const focusMinute = first ? timeToMinutes(first.startTime) - 60 : 9 * 60;
    if (timelineScroll.value) {
        timelineScroll.value.scrollTop = Math.max(0, ((focusMinute - dayStart.value) / 60) * HOUR_HEIGHT);
    }
}

watch(() => dateKey(props.selectedDate), (date, previousDate) => {
    if (previousDate && summaryDirty) void saveSummary(previousDate, summaryText.value);
    summaryText.value = props.day?.summary ?? '';
    summaryStatus.value = 'idle';
    summaryDirty = false;
    void nextTick(syncSummaryEditor);
    notice.value = null;
    syncErrors.value = {};
    clearSelection();
    cancelTimelineInteractions();
    void scrollToWorkingHours();
});

watch(() => props.day?.summary, (summary) => {
    if (!summaryDirty) {
        summaryText.value = summary ?? '';
        void nextTick(syncSummaryEditor);
    }
});

onMounted(() => {
    syncSummaryEditor();
    clockTimer = setInterval(() => { now.value = new Date(); }, 60_000);
    void scrollToWorkingHours();
});

onBeforeUnmount(() => {
    if (summaryTimer) clearTimeout(summaryTimer);
    if (noticeTimer) clearTimeout(noticeTimer);
    if (clockTimer) clearInterval(clockTimer);
    if (summaryDirty) void saveSummary(dateKey(props.selectedDate), summaryText.value);
    if (pendingDraftDeletion.value) void finalizeDraftDeletion();
});
</script>

<template>
    <section aria-labelledby="day-heading" class="relative min-w-0 overflow-hidden rounded-2xl border border-border bg-card shadow-xs">
        <header class="flex min-h-[76px] flex-wrap items-center gap-3 px-4 py-3 sm:px-6">
            <div class="flex min-w-0 items-center gap-1">
                <UiButton variant="ghost" size="sm" class="size-9 px-0" :aria-label="t('home.day.previous')" @click="emit('selectDate', addDays(selectedDate, -1))">
                    <ChevronLeft class="size-4" aria-hidden="true" />
                </UiButton>
                <div class="px-1">
                    <div class="mb-0.5 text-[11px] font-semibold uppercase tracking-[0.12em] text-muted-foreground">{{ format(selectedDate, 'EEEE', { locale: dateLocale }) }}</div>
                    <h2 id="day-heading" class="m-0 whitespace-nowrap text-xl font-bold capitalize tracking-[-0.035em]">
                        {{ format(selectedDate, 'd MMMM', { locale: dateLocale }) }}
                    </h2>
                </div>
                <UiButton variant="ghost" size="sm" class="size-9 px-0" :aria-label="t('home.day.next')" @click="emit('selectDate', addDays(selectedDate, 1))">
                    <ChevronRight class="size-4" aria-hidden="true" />
                </UiButton>
                <UiButton v-if="!isToday" variant="ghost" size="sm" class="h-9 px-2.5" @click="emit('selectDate', today)">{{ t('home.day.today') }}</UiButton>
            </div>

            <div class="ml-auto flex flex-wrap items-center gap-2">
                <DropdownMenuRoot>
                    <DropdownMenuTrigger as-child>
                        <UiButton variant="outline" size="sm" class="h-9" :disabled="dayActionPending" :aria-label="t('home.day.typeMenu')">
                            <LoaderCircle v-if="dayActionPending" class="size-3.5 animate-spin" aria-hidden="true" />
                            <component :is="currentDayType === 'vacation' ? Umbrella : currentDayType === 'nonWorking' ? CalendarX : BriefcaseBusiness" v-else class="size-3.5" aria-hidden="true" />
                            <span class="hidden sm:inline">{{ dayKind }}</span>
                            <ChevronDown class="size-3" aria-hidden="true" />
                        </UiButton>
                    </DropdownMenuTrigger>
                    <DropdownMenuPortal>
                        <DropdownMenuContent align="end" :side-offset="5" class="z-50 w-64 rounded-lg border border-border bg-card p-1 text-foreground shadow-xl outline-none">
                            <DropdownMenuLabel class="px-2 py-1 text-[11px] font-semibold uppercase text-muted-foreground">{{ t('home.day.typeMenu') }}</DropdownMenuLabel>
                            <DropdownMenuItem class="flex cursor-pointer items-center gap-2 rounded-md px-2 py-2 text-xs outline-none hover:bg-accent focus:bg-accent" @select="setDayType('working')">
                                <BriefcaseBusiness class="size-3.5" aria-hidden="true" />{{ t('home.day.workday') }}<Check v-if="currentDayType === 'working'" class="ml-auto size-3.5" aria-hidden="true" />
                            </DropdownMenuItem>
                            <DropdownMenuItem class="flex cursor-pointer items-center gap-2 rounded-md px-2 py-2 text-xs outline-none hover:bg-accent focus:bg-accent" @select="setDayType('nonWorking')">
                                <CalendarX class="size-3.5" aria-hidden="true" />{{ t('home.day.nonWorking') }}<Check v-if="currentDayType === 'nonWorking'" class="ml-auto size-3.5" aria-hidden="true" />
                            </DropdownMenuItem>
                            <DropdownMenuItem class="flex cursor-pointer items-center gap-2 rounded-md px-2 py-2 text-xs outline-none hover:bg-accent focus:bg-accent" @select="setDayType('vacation')">
                                <Umbrella class="size-3.5" aria-hidden="true" />{{ t('home.day.vacation') }}<Check v-if="currentDayType === 'vacation'" class="ml-auto size-3.5" aria-hidden="true" />
                            </DropdownMenuItem>
                            <DropdownMenuSeparator class="my-1 h-px bg-border" />
                            <div class="flex items-center gap-2 px-2 py-1.5 text-xs">
                                <span>{{ t('home.day.targetLabel') }}</span>
                                <div class="ml-auto flex items-center gap-1">
                                    <UiButton variant="outline" size="sm" class="size-7 px-0" :aria-label="t('home.day.decreaseTarget')" :disabled="dayActionPending || workingTarget <= 0" @click="changeWorkingMinutes(-1)"><Minus class="size-3" aria-hidden="true" /></UiButton>
                                    <span class="min-w-14 text-center font-mono font-semibold">{{ duration(workingTarget) }}</span>
                                    <UiButton variant="outline" size="sm" class="size-7 px-0" :aria-label="t('home.day.increaseTarget')" :disabled="dayActionPending || workingTarget >= 24 * 60" @click="changeWorkingMinutes(1)"><Plus class="size-3" aria-hidden="true" /></UiButton>
                                </div>
                            </div>
                        </DropdownMenuContent>
                    </DropdownMenuPortal>
                </DropdownMenuRoot>

                <UiButton size="sm" class="h-9" :disabled="!pendingLogs.length || syncingAll" @click="syncAll">
                    <LoaderCircle v-if="syncingAll" class="size-3.5 animate-spin" aria-hidden="true" />
                    <CloudUpload v-else class="size-3.5" aria-hidden="true" />
                    <span class="hidden md:inline">{{ t('home.day.sendJira', { count: pendingLogs.length }) }}</span>
                    <span class="md:hidden">{{ pendingLogs.length }}</span>
                </UiButton>
            </div>
        </header>

        <div class="border-t border-border px-4 py-4 sm:px-6">
            <div class="mb-2 flex items-center gap-2 text-xs">
                <NotebookPen class="size-3.5 shrink-0 text-primary" aria-hidden="true" />
                <span id="day-notes-label" class="shrink-0 font-semibold">{{ t('home.day.notes') }}</span>
                <span class="ml-auto shrink-0 text-[11px]" :class="summaryStatus === 'error' ? 'text-destructive' : 'text-muted-foreground'">{{ summaryStatusText }}</span>
            </div>
            <div
                id="day-summary"
                ref="summaryEditor"
                contenteditable="plaintext-only"
                role="textbox"
                aria-multiline="true"
                aria-labelledby="day-notes-label"
                spellcheck="true"
                class="summary-editor"
                :class="{ 'is-empty': !summaryText.trim() }"
                :data-placeholder="t('home.day.summaryPlaceholder')"
                @input="onSummaryInput"
                @blur="commitSummary"
            />
        </div>

        <div class="border-t border-border px-4 py-3 sm:px-6">
            <div class="mb-2 flex flex-wrap items-baseline gap-x-2 text-xs text-muted-foreground">
                <span class="font-mono text-lg font-semibold tracking-[-0.03em] text-foreground">{{ duration(total) }}</span>
                <span>{{ target ? t('home.day.of', { duration: duration(target) }) : t('home.day.noTarget') }}</span>
                <span v-if="loading" class="flex items-center gap-1"><LoaderCircle class="size-3 animate-spin" aria-hidden="true" />{{ t('home.day.loading') }}</span>
                <span v-else-if="overtime" class="ml-auto font-semibold text-[#9a6727] dark:text-[#dec485]">{{ t('home.day.overtime', { duration: duration(overtime) }) }}</span>
                <span v-else-if="target && remainder" class="ml-auto">{{ t('home.day.remainingShort', { duration: duration(remainder) }) }}</span>
                <span v-else-if="target" class="ml-auto text-primary">{{ t('home.day.targetComplete') }}</span>
                <span v-else class="ml-auto">{{ dayKind }}</span>
            </div>
            <div class="flex h-3 overflow-hidden rounded-md bg-secondary" role="img" :aria-label="t('home.day.segmentsAria', { total: duration(total), target: target ? duration(target) : t('home.day.noTarget') })">
                <div
                    v-for="log in sortedLogs"
                    :key="log.id"
                    :class="['h-full min-w-0.5', typeBarClasses[log.task.type] ?? typeBarClasses.DEVELOPMENT]"
                    :style="{ width: `${(log.durationInMinutes / barBase) * 100}%` }"
                />
            </div>
        </div>

        <div class="day-workspace border-t border-border">
            <div class="timeline-column bg-background/35">
                <div class="flex h-12 shrink-0 items-center gap-2 border-b border-border px-4 text-xs text-muted-foreground sm:px-5">
                    <MousePointer2 class="size-3.5 shrink-0" aria-hidden="true" />
                    <span>{{ isVacation ? t('home.day.vacationComposerHidden') : t('home.day.timelineHint') }}</span>
                    <span class="ml-auto hidden font-mono text-[11px] sm:inline">{{ t('home.day.quarterHourHint') }}</span>
                </div>

                <div v-if="loading && !day" class="flex h-[560px] items-center justify-center gap-2 text-sm text-muted-foreground">
                    <LoaderCircle class="size-4 animate-spin" aria-hidden="true" />{{ t('home.day.loadingLogs') }}
                </div>
                <div v-else ref="timelineScroll" class="timeline-scroll">
                    <div class="timeline-canvas" :style="{ height: `${timelineHeight}px` }" :aria-label="t('home.day.timelineAria')">
                        <div v-for="hour in hours" :key="hour" class="hour-row" :style="{ top: `${((hour - dayStart) / 60) * HOUR_HEIGHT}px` }" aria-hidden="true">
                            <span class="hour-label">{{ minutesToTime(hour) }}</span>
                            <span class="hour-line" />
                        </div>

                        <div
                            ref="timelineBody"
                            class="timeline-body"
                            :class="{ 'cursor-not-allowed': isVacation }"
                            @pointerdown="onCanvasPointerDown"
                            @pointermove="onCanvasPointerMove"
                            @pointerup="onCanvasPointerUp"
                            @pointercancel="cancelTimelineInteractions"
                        >
                            <div v-if="!sortedLogs.length && !draftEvent && !creationState" class="pointer-events-none absolute inset-x-0 top-[36%] px-8 text-center">
                                <p class="m-0 text-sm font-medium text-muted-foreground">{{ isVacation ? t('home.day.vacationEmpty') : t('home.day.emptyTimeline') }}</p>
                            </div>

                            <article
                                v-for="item in positionedLogs"
                                :key="item.log.id"
                                class="worklog-event"
                                :class="[
                                    `tone-${item.log.task.type.toLowerCase()}`,
                                    {
                                        'is-selected': selectedWorklogId === item.log.id,
                                        'is-moving': moveState?.id === item.log.id,
                                        'is-resizing': resizeState?.id === item.log.id,
                                        'is-compact': item.end - item.start < 30,
                                        'is-short': item.end - item.start >= 30 && item.end - item.start < 45,
                                        'opacity-60': editPendingIds.has(item.log.id)
                                    }
                                ]"
                                :style="eventStyle(item)"
                                :data-worklog-id="item.log.id"
                                role="button"
                                tabindex="0"
                                :aria-label="`${taskLabel(item.log)} · ${positionedInterval(item)} · ${duration(item.end - item.start)}`"
                                @pointerdown.stop="onEventPointerDown($event, item.log)"
                                @pointermove="onEventPointerMove($event, item.log)"
                                @pointerup="onEventPointerUp($event, item.log)"
                                @pointercancel="cancelTimelineInteractions"
                                @keydown.enter.prevent="selectWorklog(item.log)"
                                @keydown.space.prevent="selectWorklog(item.log)"
                                @keydown.up.prevent="moveByKeyboard(item.log, -1)"
                                @keydown.down.prevent="moveByKeyboard(item.log, 1)"
                            >
                                <div class="event-heading" :title="`${taskLabel(item.log)} · ${item.log.task.title}`">
                                    <span class="event-task-key">{{ taskLabel(item.log) }}</span>
                                    <span class="event-task-name">{{ item.log.task.title }}</span>
                                    <CheckCircle2 v-if="item.log.synced && !item.log.modifiedAfterSync" class="event-status" aria-hidden="true" />
                                    <Pencil v-else-if="item.log.modifiedAfterSync" class="event-status" aria-hidden="true" />
                                    <CircleDashed v-else class="event-status" aria-hidden="true" />
                                </div>
                                <div v-if="item.end - item.start >= 45" class="event-time">{{ positionedInterval(item) }}</div>
                                <div class="event-summary" :title="eventDescription(item.log)">{{ eventDescription(item.log) }}</div>
                                <button
                                    type="button"
                                    class="resize-handle"
                                    :aria-label="t('home.day.resizeEvent', { task: taskLabel(item.log) })"
                                    :title="t('home.day.resizeEvent', { task: taskLabel(item.log) })"
                                    @pointerdown.stop="onResizePointerDown($event, item.log)"
                                    @pointermove.stop="onResizePointerMove($event, item.log)"
                                    @pointerup.stop="onResizePointerUp($event, item.log)"
                                    @pointercancel.stop="cancelTimelineInteractions"
                                    @keydown.up.prevent.stop="resizeByKeyboard(item.log, -1)"
                                    @keydown.down.prevent.stop="resizeByKeyboard(item.log, 1)"
                                ><span aria-hidden="true" /></button>
                            </article>

                            <div v-if="previewStyle" class="worklog-event draft-event is-selected" :style="previewStyle" aria-hidden="true">
                                <div class="event-time">{{ creationState ? `${minutesToTime(creationState.start)}–${minutesToTime(creationState.end)}` : `${draftEvent?.startTime} · ${duration(draftEvent?.durationInMinutes ?? 0)}` }}</div>
                                <div v-if="!creationState || creationState.end - creationState.start >= 30" class="event-title">{{ t('home.day.newEvent') }}</div>
                            </div>
                        </div>

                        <div v-if="currentTimeStyle" class="current-time" :style="currentTimeStyle" aria-hidden="true"><span /></div>
                    </div>
                </div>
            </div>

            <WorklogComposer
                :key="dateKey(selectedDate)"
                :date="dateKey(selectedDate)"
                :worklog="selectedWorklog"
                :draft="draftEvent"
                :default-start-time="defaultStartTime"
                :remainder-minutes="remainder"
                :creation-disabled="isVacation"
                :syncing="selectedWorklog ? syncingIds.has(selectedWorklog.id) : false"
                :deleting="selectedWorklog ? deletingIds.has(selectedWorklog.id) : false"
                :sync-error="selectedWorklog ? syncErrors[selectedWorklog.id] : ''"
                @create-worklog="createWorklog"
                @update-worklog="updateWorklog"
                @delete-worklog="deleteWorklog"
                @sync-worklog="syncWorklog"
                @request-create="requestCreate"
                @close="clearSelection"
                @error="setNotice($event, 'error')"
            />
        </div>

        <div v-if="notice" class="pointer-events-none fixed bottom-4 right-4 z-[100] max-w-[min(440px,calc(100vw-32px))]">
            <div :role="notice.kind === 'error' ? 'alert' : 'status'" :class="['pointer-events-auto flex items-center gap-3 rounded-lg border px-3 py-2 text-xs font-medium shadow-xl', notice.kind === 'error' ? 'border-destructive/30 bg-card text-destructive' : 'border-border bg-card text-foreground']">
                <CircleAlert v-if="notice.kind === 'error'" class="size-4 shrink-0" aria-hidden="true" />
                <CheckCircle2 v-else class="size-4 shrink-0 text-primary" aria-hidden="true" />
                <span class="min-w-0 break-words">{{ notice.text }}</span>
                <UiButton v-if="notice.action" variant="outline" size="sm" class="h-7 shrink-0 px-2" @click="runNoticeAction">{{ notice.actionLabel }}</UiButton>
            </div>
        </div>
    </section>
</template>

<style scoped>
.day-workspace {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 460px;
    align-items: stretch;
}

.timeline-column {
    display: flex;
    min-width: 0;
    flex-direction: column;
}

.timeline-scroll {
    display: flex;
    min-height: 560px;
    flex: 1;
    flex-direction: column;
}

.timeline-canvas {
    position: relative;
    min-width: 0;
    flex: 1 0 auto;
}

.hour-row {
    position: absolute;
    left: 0;
    right: 0;
    height: 1px;
    pointer-events: none;
}

.hour-label {
    position: absolute;
    left: 16px;
    top: -9px;
    width: 42px;
    color: oklch(var(--muted-foreground));
    font-family: 'IBM Plex Mono', monospace;
    font-size: 11px;
    line-height: 18px;
}

.hour-line {
    position: absolute;
    left: 68px;
    right: 0;
    top: 0;
    border-top: 1px solid oklch(var(--border) / 0.72);
}

.timeline-body {
    position: absolute;
    top: 0;
    bottom: 0;
    left: 68px;
    right: 12px;
    cursor: crosshair;
    user-select: none;
    touch-action: pan-y;
}

.worklog-event {
    --event-bg: oklch(0.93 0.035 155);
    --event-border: oklch(0.77 0.06 155);
    --event-ink: oklch(0.31 0.065 155);
    position: absolute;
    z-index: 2;
    display: flex;
    min-height: 16px;
    overflow: hidden;
    flex-direction: column;
    cursor: grab;
    border: 1px solid var(--event-border);
    border-radius: 7px;
    background: var(--event-bg);
    color: var(--event-ink);
    padding: 4px 8px 7px;
    outline: none;
    transition: background-color 140ms ease-out, box-shadow 140ms ease-out, opacity 140ms ease-out;
}

.worklog-event:hover {
    box-shadow: 0 2px 8px oklch(var(--foreground) / 0.1);
}

.worklog-event:focus-visible:not(.is-selected) {
    box-shadow: inset 0 0 0 2px var(--event-ink);
}

.worklog-event.is-selected {
    background: color-mix(in oklch, var(--event-bg) 78%, var(--event-ink));
    box-shadow: none;
}

.worklog-event.is-moving,
.worklog-event.is-resizing {
    z-index: 5;
    box-shadow: 0 8px 20px oklch(var(--foreground) / 0.16);
}

.worklog-event.is-moving { cursor: grabbing; }
.worklog-event.is-resizing { cursor: ns-resize; }

.event-heading {
    display: flex;
    min-width: 0;
    align-items: center;
    gap: 5px;
    font-size: 11px;
    font-weight: 700;
    line-height: 14px;
    white-space: nowrap;
}

.event-task-key { flex-shrink: 0; }

.event-task-name {
    min-width: 0;
    overflow: hidden;
    font-weight: 500;
    text-overflow: ellipsis;
}

.event-time {
    margin-top: 1px;
    font-family: 'IBM Plex Mono', monospace;
    font-size: 9px;
    font-weight: 600;
    line-height: 11px;
    white-space: nowrap;
}

.event-status {
    width: 11px;
    height: 11px;
    margin-left: auto;
    flex-shrink: 0;
}

.event-summary {
    overflow: hidden;
    margin-top: auto;
    color: inherit;
    font-size: 10px;
    line-height: 12px;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.worklog-event.is-short {
    padding: 2px 8px 5px;
}

.worklog-event.is-compact {
    padding: 0 6px;
}

.worklog-event.is-compact .event-heading {
    gap: 3px;
    font-size: 9px;
    line-height: 8px;
}

.worklog-event.is-compact .event-summary {
    font-size: 8px;
    line-height: 8px;
}

.worklog-event.is-compact .event-status {
    width: 8px;
    height: 8px;
}

.resize-handle {
    position: absolute;
    right: 4px;
    bottom: 0;
    left: 4px;
    display: flex;
    height: 8px;
    align-items: flex-end;
    justify-content: center;
    cursor: ns-resize;
    border: 0;
    background: transparent;
    color: inherit;
    padding: 0;
    outline: none;
    touch-action: none;
}

.resize-handle span {
    width: 24px;
    height: 2px;
    border-radius: 999px;
    background: currentColor;
    opacity: 0;
    transition: opacity 120ms ease-out;
}

.worklog-event:hover .resize-handle span,
.resize-handle:focus-visible span,
.worklog-event.is-resizing .resize-handle span {
    opacity: 0.72;
}

.draft-event {
    --event-bg: oklch(var(--accent) / 0.8);
    --event-border: oklch(var(--primary) / 0.7);
    --event-ink: oklch(var(--primary));
    left: 3px;
    width: calc(100% - 6px);
    border-style: dashed;
    pointer-events: none;
}

.summary-editor {
    min-height: 48px;
    cursor: text;
    border-radius: 5px;
    color: oklch(var(--foreground));
    font-size: 14px;
    line-height: 1.6;
    outline: none;
    white-space: pre-wrap;
    overflow-wrap: anywhere;
}

.summary-editor.is-empty::before {
    color: oklch(var(--muted-foreground));
    content: attr(data-placeholder);
    pointer-events: none;
}

.summary-editor:focus-visible {
    box-shadow: 0 0 0 2px oklch(var(--ring) / 0.22);
}

.current-time {
    position: absolute;
    z-index: 4;
    left: 64px;
    right: 0;
    height: 1px;
    background: oklch(0.61 0.19 28);
    pointer-events: none;
}

.current-time span {
    position: absolute;
    left: -4px;
    top: -4px;
    width: 9px;
    height: 9px;
    border-radius: 999px;
    background: oklch(0.61 0.19 28);
}

.tone-development { --event-bg: oklch(0.93 0.045 155); --event-border: oklch(0.75 0.075 155); --event-ink: oklch(0.31 0.07 155); }
.tone-process_maintenance { --event-bg: oklch(0.93 0.035 225); --event-border: oklch(0.76 0.06 225); --event-ink: oklch(0.32 0.07 225); }
.tone-training_and_development { --event-bg: oklch(0.94 0.055 80); --event-border: oklch(0.79 0.09 80); --event-ink: oklch(0.35 0.085 65); }
.tone-duty { --event-bg: oklch(0.94 0.035 315); --event-border: oklch(0.78 0.06 315); --event-ink: oklch(0.35 0.075 315); }
.tone-clubs_and_events { --event-bg: oklch(0.94 0.035 15); --event-border: oklch(0.78 0.065 15); --event-ink: oklch(0.36 0.08 15); }
.tone-organizing_activities { --event-bg: oklch(0.94 0.035 100); --event-border: oklch(0.79 0.055 100); --event-ink: oklch(0.34 0.055 90); }
.tone-interviews { --event-bg: oklch(0.93 0.04 185); --event-border: oklch(0.75 0.065 185); --event-ink: oklch(0.31 0.065 185); }
.tone-absences { --event-bg: oklch(0.93 0.015 85); --event-border: oklch(0.77 0.025 85); --event-ink: oklch(0.35 0.025 75); }

[data-bs-theme='dark'] .worklog-event {
    --event-bg: oklch(0.32 0.04 155);
    --event-border: oklch(0.48 0.065 155);
    --event-ink: oklch(0.9 0.04 155);
}
[data-bs-theme='dark'] .tone-development { --event-bg: oklch(0.32 0.04 155); --event-border: oklch(0.48 0.065 155); --event-ink: oklch(0.9 0.04 155); }
[data-bs-theme='dark'] .tone-process_maintenance { --event-bg: oklch(0.32 0.035 225); --event-border: oklch(0.48 0.055 225); --event-ink: oklch(0.9 0.035 225); }
[data-bs-theme='dark'] .tone-training_and_development { --event-bg: oklch(0.34 0.045 75); --event-border: oklch(0.5 0.075 75); --event-ink: oklch(0.91 0.06 80); }
[data-bs-theme='dark'] .tone-duty { --event-bg: oklch(0.33 0.035 315); --event-border: oklch(0.49 0.055 315); --event-ink: oklch(0.91 0.035 315); }
[data-bs-theme='dark'] .tone-clubs_and_events { --event-bg: oklch(0.33 0.04 15); --event-border: oklch(0.5 0.06 15); --event-ink: oklch(0.91 0.04 15); }
[data-bs-theme='dark'] .tone-organizing_activities { --event-bg: oklch(0.33 0.03 100); --event-border: oklch(0.49 0.045 100); --event-ink: oklch(0.9 0.035 100); }
[data-bs-theme='dark'] .tone-interviews { --event-bg: oklch(0.32 0.035 185); --event-border: oklch(0.48 0.06 185); --event-ink: oklch(0.9 0.04 185); }
[data-bs-theme='dark'] .tone-absences { --event-bg: oklch(0.32 0.015 85); --event-border: oklch(0.47 0.025 85); --event-ink: oklch(0.89 0.02 85); }
[data-bs-theme='dark'] .worklog-event.is-selected { background: color-mix(in oklch, var(--event-bg) 78%, oklch(0.12 0.02 250)); }
[data-bs-theme='dark'] .draft-event { --event-bg: oklch(var(--accent) / 0.85); --event-border: oklch(var(--primary) / 0.8); --event-ink: oklch(var(--primary)); }

@media (max-width: 900px) {
    .day-workspace {
        grid-template-columns: minmax(0, 1fr);
    }

    .worklog-inspector {
        border-top: 1px solid oklch(var(--border));
    }
}

@media (min-width: 901px) {
    .worklog-inspector {
        border-left: 1px solid oklch(var(--border));
    }
}

@media (max-width: 480px) {
    .hour-label { left: 10px; width: 38px; }
    .hour-line { left: 56px; }
    .timeline-body { left: 56px; right: 8px; }
    .current-time { left: 52px; }
    .worklog-event { padding-inline: 5px; }
}
</style>
