<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import {
    ArrowUpRight,
    CheckCircle2,
    CircleAlert,
    CircleDashed,
    Clock3,
    CloudUpload,
    History,
    LoaderCircle,
    MousePointer2,
    Pencil,
    Plus,
    Save,
    TimerReset,
    Trash2,
    X
} from '@lucide/vue';
import {
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuPortal,
    DropdownMenuRoot,
    DropdownMenuTrigger
} from 'reka-ui';
import UiButton from '@/components/ui/button/Button.vue';
import api, { type Task, type TaskWithUsage, type Worklog } from '@/api/backend-api';
import clientApi from '@/api/client-api';
import { convertTimeToMinutes } from '@/utils/convertTimeToMinutes';
import { formatDuration, taskLabel } from '@/utils/home';

interface WorklogDraft {
    startTime: string;
    durationInMinutes: number;
}

const props = withDefaults(defineProps<{
    date: string;
    worklog?: Worklog | null;
    draft?: WorklogDraft | null;
    defaultStartTime: string;
    remainderMinutes: number;
    syncing?: boolean;
    deleting?: boolean;
    syncError?: string;
    creationDisabled?: boolean;
}>(), {
    worklog: null,
    draft: null,
    syncing: false,
    deleting: false,
    syncError: '',
    creationDisabled: false
});
const emit = defineEmits<{
    createWorklog: [worklog: Worklog];
    updateWorklog: [worklog: Worklog];
    deleteWorklog: [worklog: Worklog];
    syncWorklog: [worklog: Worklog];
    requestCreate: [];
    close: [];
    error: [message: string];
}>();
const { t } = useI18n();

const taskInput = ref('');
const summary = ref('');
const durationValue = ref('30m');
const startTime = ref(props.defaultStartTime);
const selectedTask = ref<Task | null>(null);
const suggestions = ref<Task[]>([]);
const showSuggestions = ref(false);
const highlightedIndex = ref(-1);
const submitting = ref(false);
const recentTasks = ref<TaskWithUsage[]>([]);
const dailyTask = ref<Task | null>(null);
const taskInputElement = ref<HTMLInputElement>();
let searchTimer: ReturnType<typeof setTimeout> | undefined;
let searchSequence = 0;

const isEditing = computed(() => Boolean(props.worklog));
const hasSelection = computed(() => Boolean(props.worklog || props.draft));
const issueUrl = computed(() => props.worklog ? clientApi.getIssueUrl(taskLabel(props.worklog)) : '');
const durationLabel = computed(() => {
    try {
        const minutes = convertTimeToMinutes(durationValue.value);
        return formatDuration(minutes, t('time.shortHour'), t('time.shortMinute'));
    } catch {
        return durationValue.value;
    }
});
const endTime = computed(() => {
    try {
        const [hours, minutes] = startTime.value.split(':').map(Number);
        const end = hours * 60 + minutes + convertTimeToMinutes(durationValue.value);
        return `${String(Math.floor(end / 60) % 24).padStart(2, '0')}:${String(end % 60).padStart(2, '0')}`;
    } catch {
        return '—';
    }
});

function cleanText(value: string) {
    return value?.replace(/<[^>]*>/g, '') ?? '';
}

function taskKey(task: Task) {
    return `${task.code}-${task.id}`;
}

function taskDisplay(task: Task) {
    return `(${taskKey(task)}) ${cleanText(task.title)}`;
}

function focusTask() {
    void nextTick(() => taskInputElement.value?.focus());
}

function selectTask(task: Task) {
    if (isEditing.value) return;
    selectedTask.value = task;
    taskInput.value = taskDisplay(task);
    summary.value = cleanText(task.defaultValue);
    showSuggestions.value = false;
    highlightedIndex.value = -1;
}

async function findJiraTask(key: string): Promise<Task | null> {
    try {
        const response = await clientApi.getIssue(key);
        if (!response.data) return null;
        const [code, rawId] = key.split('-');
        return {
            entityId: 0,
            id: Number(rawId),
            code: code.toUpperCase(),
            shortCode: code.toUpperCase(),
            type: 'DEVELOPMENT',
            title: response.data.fields.summary,
            defaultValue: t('taskTypes.DEVELOPMENT'),
            examples: '',
            closed: false
        };
    } catch {
        return null;
    }
}

async function searchTasks(query: string) {
    const sequence = ++searchSequence;
    try {
        const response = await api.searchTasks(query);
        let results = response.data.map((task) => ({
            ...task,
            title: cleanText(task.title),
            examples: cleanText(task.examples)
        }));
        const exactKey = query.trim().match(/^\(?([\w]+-\d+)\)?$/i)?.[1];
        if (!results.length && exactKey) {
            const jiraTask = await findJiraTask(exactKey);
            if (jiraTask) results = [jiraTask];
        }
        if (sequence !== searchSequence) return;
        suggestions.value = results;
        showSuggestions.value = results.length > 0;
        highlightedIndex.value = results.length ? 0 : -1;
    } catch (error) {
        if (sequence !== searchSequence) return;
        console.error(error);
        suggestions.value = [];
        showSuggestions.value = false;
    }
}

watch(taskInput, (value) => {
    if (isEditing.value || (selectedTask.value && value === taskDisplay(selectedTask.value))) return;
    selectedTask.value = null;
    if (searchTimer) clearTimeout(searchTimer);
    if (value.trim().length < 2) {
        suggestions.value = [];
        showSuggestions.value = false;
        return;
    }
    searchTimer = setTimeout(() => void searchTasks(value), 250);
});

function resetForm() {
    showSuggestions.value = false;
    suggestions.value = [];
    highlightedIndex.value = -1;
    if (props.worklog) {
        selectedTask.value = props.worklog.task;
        taskInput.value = taskDisplay(props.worklog.task);
        summary.value = props.worklog.summary;
        startTime.value = props.worklog.startTime.slice(0, 5);
        durationValue.value = formatDuration(props.worklog.durationInMinutes, t('time.shortHour'), t('time.shortMinute'));
    } else if (props.draft) {
        selectedTask.value = null;
        taskInput.value = '';
        summary.value = '';
        startTime.value = props.draft.startTime;
        durationValue.value = formatDuration(props.draft.durationInMinutes, t('time.shortHour'), t('time.shortMinute'));
        focusTask();
    } else {
        selectedTask.value = null;
        taskInput.value = '';
        summary.value = '';
        startTime.value = props.defaultStartTime;
        durationValue.value = '30m';
    }
}

watch(() => [
    props.date,
    props.worklog?.id,
    props.worklog?.startTime,
    props.worklog?.durationInMinutes,
    props.worklog?.summary,
    props.draft?.startTime,
    props.draft?.durationInMinutes
], resetForm, { immediate: true });

function onTaskKeydown(event: KeyboardEvent) {
    if (event.key === 'ArrowDown' && suggestions.value.length) {
        event.preventDefault();
        showSuggestions.value = true;
        highlightedIndex.value = (highlightedIndex.value + 1) % suggestions.value.length;
    } else if (event.key === 'ArrowUp' && suggestions.value.length) {
        event.preventDefault();
        highlightedIndex.value = (highlightedIndex.value - 1 + suggestions.value.length) % suggestions.value.length;
    } else if (event.key === 'Escape') {
        showSuggestions.value = false;
    } else if (event.key === 'Enter') {
        event.preventDefault();
        if (showSuggestions.value && suggestions.value[highlightedIndex.value]) {
            selectTask(suggestions.value[highlightedIndex.value]);
        } else {
            void submit();
        }
    }
}

async function resolveSelectedTask(): Promise<Task | null> {
    if (selectedTask.value) return selectedTask.value;
    const exactKey = taskInput.value.trim().match(/^\(?([\w]+-\d+)\)?$/i)?.[1];
    if (!exactKey) return null;
    const response = await api.searchTasks(exactKey);
    const existing = response.data[0];
    if (existing) return { ...existing, title: cleanText(existing.title) };
    return findJiraTask(exactKey);
}

async function submit() {
    if (submitting.value || !hasSelection.value) return;
    submitting.value = true;
    try {
        const minutes = convertTimeToMinutes(durationValue.value);
        const [hours, startMinutes] = startTime.value.split(':').map(Number);
        if (minutes <= 0 || minutes % 15 !== 0 || !startTime.value || (hours * 60 + startMinutes) % 15 !== 0) {
            emit('error', t('home.day.composer.quarterHour'));
            return;
        }
        if (props.worklog) {
            const response = await api.updateWorklog(props.worklog.id, startTime.value, minutes, summary.value.trim());
            emit('updateWorklog', response.data);
        } else {
            const task = await resolveSelectedTask();
            if (!task) {
                emit('error', t('home.day.composer.selectTask'));
                focusTask();
                return;
            }
            const response = await api.createWorklog(
                props.date,
                startTime.value,
                minutes,
                summary.value.trim(),
                taskDisplay(task)
            );
            emit('createWorklog', response.data);
        }
    } catch (error) {
        console.error(error);
        emit('error', t(props.worklog ? 'home.day.editError' : 'home.day.composer.createError', { reason: error instanceof Error ? error.message : String(error) }));
    } finally {
        submitting.value = false;
    }
}

function useRemainder() {
    const minutes = Math.floor(props.remainderMinutes / 15) * 15;
    if (minutes <= 0) return;
    durationValue.value = formatDuration(minutes, t('time.shortHour'), t('time.shortMinute'));
}

function useDaily() {
    if (!dailyTask.value) {
        emit('error', t('home.day.composer.dailyNotFound'));
        return;
    }
    selectTask(dailyTask.value);
}

onMounted(async () => {
    try {
        const [tasksResponse, dailyResponse] = await Promise.all([
            api.activeTasks(),
            api.searchTasks('Daily')
        ]);
        recentTasks.value = [...tasksResponse.data]
            .sort((a, b) => (b.latestWorklogDateTime ?? '').localeCompare(a.latestWorklogDateTime ?? ''))
            .slice(0, 8);
        dailyTask.value = dailyResponse.data.find((task) => cleanText(task.title).toLowerCase() === 'daily')
            ?? recentTasks.value.find((task) => cleanText(task.title).toLowerCase() === 'daily')
            ?? null;
    } catch (error) {
        console.error(error);
    }
});

onBeforeUnmount(() => {
    if (searchTimer) clearTimeout(searchTimer);
});
</script>

<template>
    <aside class="worklog-inspector" :aria-label="t('home.day.details')">
        <header class="flex h-14 shrink-0 items-center gap-2 border-b border-border px-6">
            <Pencil class="size-4 text-muted-foreground" aria-hidden="true" />
            <h3 class="m-0 text-sm font-semibold">{{ isEditing ? t('home.day.edit') : t('home.day.details') }}</h3>
            <UiButton v-if="hasSelection" variant="ghost" size="sm" class="ml-auto size-8 px-0" :aria-label="t('home.day.close')" @click="emit('close')">
                <X class="size-4" aria-hidden="true" />
            </UiButton>
        </header>

        <div v-if="!hasSelection" class="flex flex-1 flex-col items-center justify-center px-7 py-10 text-center">
            <div class="mb-5 flex size-12 items-center justify-center rounded-full border border-border bg-secondary/60">
                <MousePointer2 class="size-5 text-primary" aria-hidden="true" />
            </div>
            <h3 class="m-0 text-base font-semibold tracking-[-0.02em]">{{ t('home.day.selectPromptTitle') }}</h3>
            <p class="mb-6 mt-2 max-w-60 text-sm leading-relaxed text-muted-foreground">{{ t('home.day.selectPromptText') }}</p>
            <UiButton variant="outline" class="h-10" :disabled="creationDisabled" @click="emit('requestCreate')">
                <Plus class="size-4" aria-hidden="true" />
                {{ t('home.day.quickAdd') }}
            </UiButton>
            <span class="mt-5 font-mono text-[11px] text-muted-foreground">{{ t('home.day.quarterHourHint') }}</span>
        </div>

        <form v-else class="flex flex-1 flex-col" @submit.prevent="submit">
            <div class="space-y-5 p-6">
                <div>
                    <div class="mb-2 flex items-center gap-2 text-xs font-medium text-muted-foreground">
                        <span v-if="worklog" class="size-2 rounded-full" :class="`tone-dot-${worklog.task.type.toLowerCase()}`" aria-hidden="true" />
                        <span>{{ worklog ? t('home.day.selectedEvent') : t('home.day.newEvent') }}</span>
                    </div>
                    <div v-if="worklog && issueUrl" class="flex items-start gap-1.5">
                        <a :href="issueUrl" target="_blank" rel="noopener noreferrer" class="font-mono text-lg font-semibold tracking-[-0.03em] text-foreground no-underline hover:underline focus-visible:rounded-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring">
                            {{ taskLabel(worklog) }}
                        </a>
                        <ArrowUpRight class="mt-1 size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                    </div>
                    <div v-else-if="worklog" class="font-mono text-lg font-semibold tracking-[-0.03em]">{{ taskLabel(worklog) }}</div>
                </div>

                <div class="relative">
                    <label :for="isEditing ? undefined : `task-${date}`" class="mb-1.5 block text-xs font-semibold">{{ t('home.day.composer.task') }}</label>
                    <p v-if="isEditing && worklog" class="m-0 min-h-11 text-sm font-medium leading-relaxed text-foreground">{{ cleanText(worklog.task.title) }}</p>
                    <input
                        v-else
                        :id="`task-${date}`"
                        ref="taskInputElement"
                        v-model="taskInput"
                        type="text"
                        role="combobox"
                        autocomplete="off"
                        aria-autocomplete="list"
                        :aria-expanded="!isEditing && showSuggestions"
                        :aria-controls="`task-suggestions-${date}`"
                        :aria-activedescendant="highlightedIndex >= 0 ? `task-option-${date}-${highlightedIndex}` : undefined"
                        :placeholder="t('home.day.composer.taskPlaceholder')"
                        class="h-11 w-full min-w-0 rounded-lg border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20"
                        @keydown="onTaskKeydown"
                    />
                    <div
                        v-if="showSuggestions && !isEditing"
                        :id="`task-suggestions-${date}`"
                        role="listbox"
                        class="absolute left-0 right-0 top-full z-40 mt-1 max-h-56 overflow-auto rounded-lg border border-border bg-card p-1 shadow-xl"
                    >
                        <button
                            v-for="(task, index) in suggestions"
                            :id="`task-option-${date}-${index}`"
                            :key="`${task.code}-${task.id}`"
                            type="button"
                            role="option"
                            :aria-selected="index === highlightedIndex"
                            :class="['block w-full rounded-md px-2.5 py-2 text-left text-xs outline-none hover:bg-accent focus-visible:bg-accent', index === highlightedIndex && 'bg-accent']"
                            @mousedown.prevent
                            @click="selectTask(task)"
                            @mouseenter="highlightedIndex = index"
                        >
                            <span class="mr-2 font-mono font-semibold">{{ taskKey(task) }}</span>
                            <span>{{ cleanText(task.title) }}</span>
                        </button>
                    </div>
                </div>

                <div v-if="!isEditing" class="flex flex-wrap gap-1.5">
                    <DropdownMenuRoot>
                        <DropdownMenuTrigger as-child>
                            <UiButton variant="ghost" size="sm" class="h-8 px-2 text-xs" :aria-label="t('home.day.composer.recent')">
                                <History class="size-3.5" aria-hidden="true" />
                                {{ t('home.day.composer.recent') }}
                            </UiButton>
                        </DropdownMenuTrigger>
                        <DropdownMenuPortal>
                            <DropdownMenuContent align="start" :side-offset="5" class="z-50 max-h-72 w-80 overflow-auto rounded-lg border border-border bg-card p-1 text-foreground shadow-xl outline-none">
                                <DropdownMenuItem
                                    v-for="task in recentTasks"
                                    :key="task.entityId"
                                    class="cursor-pointer rounded-md px-2 py-2 text-xs outline-none hover:bg-accent focus:bg-accent"
                                    @select="selectTask(task)"
                                >
                                    <span class="mr-2 font-mono font-semibold">{{ taskKey(task) }}</span>{{ cleanText(task.title) }}
                                </DropdownMenuItem>
                                <div v-if="!recentTasks.length" class="px-2 py-2 text-xs text-muted-foreground">{{ t('home.day.composer.noRecent') }}</div>
                            </DropdownMenuContent>
                        </DropdownMenuPortal>
                    </DropdownMenuRoot>
                    <UiButton variant="ghost" size="sm" class="h-8 px-2 text-xs" @click="useDaily">
                        <Clock3 class="size-3.5" aria-hidden="true" />Daily
                    </UiButton>
                    <UiButton variant="ghost" size="sm" class="h-8 px-2 text-xs" :disabled="remainderMinutes < 15" @click="useRemainder">
                        <TimerReset class="size-3.5" aria-hidden="true" />
                        {{ t('home.day.composer.remainder') }}
                    </UiButton>
                </div>

                <div class="grid grid-cols-2 gap-3">
                    <div>
                        <label :for="`start-${date}`" class="mb-1.5 block text-xs font-semibold">{{ t('home.day.composer.start') }}</label>
                        <input
                            :id="`start-${date}`"
                            v-model="startTime"
                            type="time"
                            step="900"
                            required
                            class="h-11 w-full rounded-lg border border-input bg-background px-2.5 font-mono text-sm outline-none focus:border-ring focus:ring-2 focus:ring-ring/20"
                        />
                    </div>
                    <div>
                        <label :for="`duration-${date}`" class="mb-1.5 block text-xs font-semibold">{{ t('home.day.composer.duration') }}</label>
                        <input
                            :id="`duration-${date}`"
                            v-model="durationValue"
                            type="text"
                            inputmode="numeric"
                            required
                            class="h-11 w-full rounded-lg border border-input bg-background px-2.5 text-center font-mono text-sm outline-none focus:border-ring focus:ring-2 focus:ring-ring/20"
                        />
                    </div>
                </div>
                <div class="-mt-3 flex items-center justify-between text-xs text-muted-foreground">
                    <span>{{ t('home.day.endsAt', { time: endTime }) }}</span>
                    <span class="font-mono">{{ durationLabel }}</span>
                </div>

                <div>
                    <label :for="`summary-${date}`" class="mb-1.5 block text-xs font-semibold">{{ t('home.day.composer.summary') }}</label>
                    <textarea
                        :id="`summary-${date}`"
                        v-model="summary"
                        rows="4"
                        :placeholder="t('home.day.composer.summaryPlaceholder')"
                        class="min-h-28 w-full resize-y rounded-lg border border-input bg-background px-3 py-2.5 text-sm leading-relaxed outline-none focus:border-ring focus:ring-2 focus:ring-ring/20"
                    />
                </div>

                <div v-if="worklog" class="border-t border-border pt-4 text-xs">
                    <button
                        v-if="syncError"
                        type="button"
                        class="flex items-center gap-2 rounded-sm text-left font-medium text-destructive outline-none hover:underline focus-visible:ring-2 focus-visible:ring-ring"
                        @click="emit('syncWorklog', worklog)"
                    ><CircleAlert class="size-4 shrink-0" aria-hidden="true" />{{ syncError }}</button>
                    <span v-else-if="syncing" class="flex items-center gap-2 text-muted-foreground"><LoaderCircle class="size-4 animate-spin" aria-hidden="true" />{{ t('home.day.statusSending') }}</span>
                    <span v-else-if="!worklog.synced" class="flex items-center gap-2 text-[#8a6727] dark:text-[#dec485]"><CircleDashed class="size-4" aria-hidden="true" />{{ t('home.day.draft') }}</span>
                    <span v-else-if="worklog.modifiedAfterSync" class="flex items-center gap-2 text-[#8a6727] dark:text-[#dec485]"><Pencil class="size-4" aria-hidden="true" />{{ t('home.day.changedTitle') }}</span>
                    <span v-else class="flex items-center gap-2 text-primary"><CheckCircle2 class="size-4" aria-hidden="true" />{{ t('home.day.syncedTitle') }}</span>
                </div>
            </div>

            <div class="mt-5 flex items-center gap-2 border-t border-border px-6 py-4">
                <UiButton type="submit" class="h-10 flex-1" :disabled="submitting || deleting">
                    <LoaderCircle v-if="submitting" class="size-4 animate-spin" aria-hidden="true" />
                    <Save v-else class="size-4" aria-hidden="true" />
                    {{ isEditing ? t('home.day.save') : t('home.day.add') }}
                </UiButton>
                <UiButton v-if="worklog" variant="outline" class="size-10 px-0" :disabled="syncing || deleting" :aria-label="worklog.synced ? t('home.day.resend') : t('home.day.send')" @click="emit('syncWorklog', worklog)">
                    <LoaderCircle v-if="syncing" class="size-4 animate-spin" aria-hidden="true" />
                    <CloudUpload v-else class="size-4" aria-hidden="true" />
                </UiButton>
                <UiButton v-if="worklog" variant="ghost" class="size-10 px-0 text-destructive hover:bg-destructive/10 hover:text-destructive" :disabled="deleting || syncing" :aria-label="t('home.day.delete')" @click="emit('deleteWorklog', worklog)">
                    <LoaderCircle v-if="deleting" class="size-4 animate-spin" aria-hidden="true" />
                    <Trash2 v-else class="size-4" aria-hidden="true" />
                </UiButton>
            </div>
        </form>
    </aside>
</template>

<style scoped>
.worklog-inspector {
    display: flex;
    min-width: 0;
    min-height: 600px;
    flex-direction: column;
    background: oklch(var(--card));
}

.tone-dot-development { background: oklch(0.56 0.1 155); }
.tone-dot-process_maintenance { background: oklch(0.58 0.075 225); }
.tone-dot-training_and_development { background: oklch(0.63 0.12 75); }
.tone-dot-duty { background: oklch(0.56 0.09 310); }
.tone-dot-clubs_and_events { background: oklch(0.58 0.1 15); }
.tone-dot-organizing_activities { background: oklch(0.56 0.075 95); }
.tone-dot-interviews { background: oklch(0.56 0.09 185); }
.tone-dot-absences { background: oklch(0.57 0.025 80); }
</style>
