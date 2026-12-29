<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { FolderClosed, FolderOpen } from '@lucide/vue';
import api, { type Project } from '@/api/backend-api';
import UiButton from '@/components/ui/button/Button.vue';

const projects = ref<Project[]>([]);
const loading = ref(true);
const savingCode = ref('');
const error = ref('');

async function fetchProjects() {
    loading.value = true;
    error.value = '';
    try {
        const response = await api.projects();
        projects.value = response.data;
    } catch (err) {
        console.error(err);
        error.value = 'Не удалось загрузить проекты.';
    } finally {
        loading.value = false;
    }
}

async function openCloseProject(project: Project) {
    savingCode.value = project.code;
    error.value = '';
    try {
        const response = await api.upsertProject({ ...project, active: !project.active });
        const index = projects.value.findIndex((item) => item.code === project.code);
        if (index === -1) projects.value.unshift(response.data);
        else projects.value[index] = response.data;
    } catch (err) {
        console.error(err);
        error.value = 'Не удалось изменить статус проекта.';
    } finally {
        savingCode.value = '';
    }
}

onMounted(fetchProjects);
</script>

<template>
    <div>
        <div v-if="error" role="alert" class="m-5 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-destructive/10 px-4 py-3 text-sm text-destructive sm:mx-6">
            <span>{{ error }}</span>
            <UiButton variant="outline" size="sm" @click="fetchProjects">Обновить</UiButton>
        </div>

        <div v-if="loading" class="py-16 text-center text-muted-foreground">Загружаем проекты…</div>
        <div v-else-if="!projects.length" class="px-5 py-16 text-center">
            <p class="m-0 font-semibold">Проектов пока нет</p>
            <p class="mb-0 mt-1 text-sm text-muted-foreground">Проекты появятся здесь после добавления в систему.</p>
        </div>
        <ul v-else class="m-0 list-none p-0">
            <li v-for="project in projects" :key="project.shortCode" class="flex flex-wrap items-center gap-4 border-t border-border px-5 py-4 first:border-t-0 sm:px-6">
                <div class="flex min-w-0 flex-1 items-center gap-3">
                    <FolderOpen v-if="project.active" class="size-5 shrink-0 text-primary" aria-hidden="true" />
                    <FolderClosed v-else class="size-5 shrink-0 text-muted-foreground" aria-hidden="true" />
                    <div class="min-w-0">
                        <p class="m-0 truncate font-semibold" :class="{ 'text-muted-foreground': !project.active }">{{ project.name }}</p>
                        <p class="mb-0 mt-1 font-mono text-xs text-muted-foreground">{{ project.code }} · {{ project.shortCode }}</p>
                    </div>
                </div>
                <span class="rounded-full px-2.5 py-1 text-xs font-semibold" :class="project.active ? 'bg-[#e3eee5] text-[#315f43] dark:bg-[#293e30] dark:text-[#b8ddc4]' : 'bg-secondary text-muted-foreground'">
                    {{ project.active ? 'Активен' : 'Отключён' }}
                </span>
                <UiButton variant="outline" class="h-11 px-3" :disabled="savingCode === project.code" @click="openCloseProject(project)">
                    {{ savingCode === project.code ? 'Сохраняем…' : project.active ? 'Отключить' : 'Активировать' }}
                </UiButton>
            </li>
        </ul>
    </div>
</template>
