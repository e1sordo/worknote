<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { Archive, ChevronLeft, ChevronRight, Code2, GraduationCap, Pencil, RotateCcw, Search, ShieldCheck, Users } from '@lucide/vue';
import api, { type Task, type TaskWithUsage } from '@/api/backend-api';
import TaskForm from '@/components/settings/TaskForm.vue';
import UiButton from '@/components/ui/button/Button.vue';

const tasks = ref<TaskWithUsage[]>([]);
const filter = ref('');
const editedTask = ref<Task>();
const loading = ref(true);
const saving = ref(false);
const error = ref('');
const currentPage = ref(1);
const pageSize = 15;

const typeIcons: Record<string, unknown> = {
    DEVELOPMENT: Code2,
    PROCESS_MAINTENANCE: Users,
    TRAINING_AND_DEVELOPMENT: GraduationCap,
    DUTY: ShieldCheck
};

const filteredTasks = computed(() => {
    const query = filter.value.trim().toLocaleLowerCase();
    if (!query) return tasks.value;
    return tasks.value.filter((task) => `${task.title} ${task.code} ${task.id} ${task.type}`.toLocaleLowerCase().includes(query));
});

const totalPages = computed(() => Math.max(1, Math.ceil(filteredTasks.value.length / pageSize)));
const paginatedTasks = computed(() => {
    const start = (currentPage.value - 1) * pageSize;
    return filteredTasks.value.slice(start, start + pageSize);
});

watch(filter, () => { currentPage.value = 1; });
watch(totalPages, (pages) => { currentPage.value = Math.min(currentPage.value, pages); });

function previousPage() {
    currentPage.value = Math.max(1, currentPage.value - 1);
}

function nextPage() {
    currentPage.value = Math.min(totalPages.value, currentPage.value + 1);
}

function typeIcon(type: string) {
    return typeIcons[type] ?? Code2;
}

async function fetchTasks() {
    loading.value = true;
    error.value = '';
    try {
        const response = await api.activeTasks();
        tasks.value = response.data;
    } catch (err) {
        console.error(err);
        error.value = 'Не удалось загрузить задачи.';
    } finally {
        loading.value = false;
    }
}

function editTask(task: Task) {
    editedTask.value = { ...task };
}

async function openCloseTask(task: Task) {
    await upsertTask({ ...task, closed: !task.closed });
}

async function upsertTask(taskForm: Task) {
    saving.value = true;
    error.value = '';
    try {
        const response = await api.upsertTask(taskForm);
        const task = response.data;
        const index = tasks.value.findIndex((item) => item.entityId === task.entityId);
        if (index === -1) {
            tasks.value = [{ ...task } as TaskWithUsage, ...tasks.value];
        } else {
            tasks.value[index] = { ...tasks.value[index], ...task };
        }
        editedTask.value = undefined;
    } catch (err) {
        console.error(err);
        error.value = 'Не удалось сохранить задачу. Попробуйте ещё раз.';
    } finally {
        saving.value = false;
    }
}

function humanDateTime(dateTime: string) {
    if (!dateTime || Number.isNaN(new Date(dateTime).getTime())) return 'Ещё не использовалась';
    return new Intl.DateTimeFormat('ru-RU', {
        hour: 'numeric',
        minute: 'numeric',
        year: 'numeric',
        month: 'short',
        day: 'numeric'
    }).format(new Date(dateTime));
}

onMounted(fetchTasks);
</script>

<template>
    <div>
        <TaskForm :task="editedTask" @on-submit="upsertTask" @on-cancel="editedTask = undefined" />

        <div class="flex flex-wrap items-center justify-between gap-3 p-5 sm:px-6">
            <label class="relative block w-full max-w-md">
                <span class="sr-only">Поиск задач</span>
                <Search class="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
                <input v-model="filter" type="search" placeholder="Найти по названию, коду или типу" class="h-11 w-full rounded-md border border-input bg-background pl-10 pr-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
            </label>
            <span class="text-sm text-muted-foreground">{{ filteredTasks.length }} из {{ tasks.length }} задач</span>
        </div>

        <div v-if="error" role="alert" class="mx-5 mb-5 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-destructive/10 px-4 py-3 text-sm text-destructive sm:mx-6">
            <span>{{ error }}</span>
            <UiButton variant="outline" size="sm" @click="fetchTasks">Обновить</UiButton>
        </div>

        <div v-if="saving" role="status" class="mx-5 mb-5 rounded-lg bg-secondary px-4 py-3 text-sm sm:mx-6">Сохраняем изменения…</div>

        <div v-if="loading" class="border-t border-border py-16 text-center text-muted-foreground">Загружаем задачи…</div>
        <div v-else-if="!filteredTasks.length" class="border-t border-border px-5 py-16 text-center">
            <p class="m-0 font-semibold">{{ filter ? 'Ничего не найдено' : 'Список задач пуст' }}</p>
            <p class="mb-0 mt-1 text-sm text-muted-foreground">{{ filter ? 'Измените поисковый запрос.' : 'Создайте первую задачу в форме выше.' }}</p>
        </div>
        <div v-else class="overflow-x-auto border-t border-border">
            <table class="w-full border-collapse text-left text-sm">
                <thead class="bg-muted/60 text-xs text-muted-foreground">
                    <tr>
                        <th class="min-w-32 px-5 py-3 font-semibold">Задача</th>
                        <th class="min-w-64 px-4 py-3 font-semibold">Название</th>
                        <th class="min-w-48 px-4 py-3 font-semibold">По умолчанию</th>
                        <th class="min-w-44 px-4 py-3 font-semibold">Последнее использование</th>
                        <th class="min-w-28 px-5 py-3 text-right font-semibold">Действия</th>
                    </tr>
                </thead>
                <tbody>
                    <tr v-for="task in paginatedTasks" :key="task.entityId" class="border-t border-border transition-colors hover:bg-muted/35">
                        <td class="px-5 py-4">
                            <span class="font-mono text-xs font-semibold text-primary">{{ task.code }}-{{ task.id }}</span>
                        </td>
                        <td class="px-4 py-4">
                            <div class="flex items-center gap-3">
                                <component :is="typeIcon(task.type)" class="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                                <span class="font-medium" :class="{ 'text-muted-foreground line-through': task.closed }">{{ task.title }}</span>
                            </div>
                        </td>
                        <td class="max-w-64 truncate px-4 py-4 text-muted-foreground" :title="task.defaultValue">{{ task.defaultValue }}</td>
                        <td class="px-4 py-4 text-xs text-muted-foreground">{{ humanDateTime(task.latestWorklogDateTime) }}</td>
                        <td class="px-5 py-3">
                            <div class="flex justify-end gap-1">
                                <UiButton variant="ghost" size="icon" :aria-label="`Редактировать ${task.title}`" :title="task.closed ? 'Закрытую задачу можно редактировать' : 'Редактировать'" @click="editTask(task)">
                                    <Pencil class="size-4" aria-hidden="true" />
                                </UiButton>
                                <UiButton variant="ghost" size="icon" :aria-label="task.closed ? `Открыть ${task.title}` : `Закрыть ${task.title}`" :title="task.closed ? 'Открыть задачу' : 'Закрыть задачу'" :disabled="saving" @click="openCloseTask(task)">
                                    <RotateCcw v-if="task.closed" class="size-4" aria-hidden="true" />
                                    <Archive v-else class="size-4" aria-hidden="true" />
                                </UiButton>
                            </div>
                        </td>
                    </tr>
                </tbody>
            </table>
        </div>

        <div v-if="!loading && totalPages > 1" class="flex flex-wrap items-center justify-between gap-3 border-t border-border px-5 py-4 sm:px-6">
            <span class="text-sm text-muted-foreground">Страница {{ currentPage }} из {{ totalPages }}</span>
            <div class="flex items-center gap-2">
                <UiButton variant="outline" :disabled="currentPage === 1" @click="previousPage">
                    <ChevronLeft class="size-4" aria-hidden="true" /> Назад
                </UiButton>
                <UiButton variant="outline" :disabled="currentPage === totalPages" @click="nextPage">
                    Вперёд <ChevronRight class="size-4" aria-hidden="true" />
                </UiButton>
            </div>
        </div>
    </div>
</template>
