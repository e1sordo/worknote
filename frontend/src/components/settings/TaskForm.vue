<script setup lang="ts">
import { computed, reactive, watch } from 'vue';
import { Plus, Save, X } from '@lucide/vue';
import { type Task } from '@/api/backend-api';
import UiButton from '@/components/ui/button/Button.vue';
import { taskTypeMeta } from '@/constants';

const props = defineProps<{ task?: Task }>();
const emit = defineEmits<{
    (event: 'on-submit', task: Task): void;
    (event: 'on-cancel'): void;
}>();

const emptyForm = () => ({ code: '', id: 0, type: '', title: '', defaultValue: '', examples: '' });
const form = reactive(emptyForm());
const editing = computed(() => props.task?.entityId !== undefined);

watch(
    () => props.task,
    (task) => {
        if (task?.entityId !== undefined) {
            Object.assign(form, {
                code: task.code,
                id: task.id,
                type: task.type,
                title: task.title,
                defaultValue: task.defaultValue,
                examples: task.examples
            });
        } else {
            Object.assign(form, emptyForm());
        }
    },
    { immediate: true }
);

function submit() {
    emit('on-submit', { ...form } as Task);
}
</script>

<template>
    <form class="border-b border-border bg-muted/30 p-5 sm:p-6" @submit.prevent="submit">
        <div class="mb-5">
            <h3 class="m-0 text-base font-bold">{{ editing ? 'Редактирование задачи' : 'Новая задача' }}</h3>
            <p class="mb-0 mt-1 text-sm text-muted-foreground">Заполните реквизиты и комментарий, который будет использоваться по умолчанию.</p>
        </div>

        <div class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <div>
                <label for="task-type" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.tasks.form.type.label') }}</label>
                <select id="task-type" v-model="form.type" required class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20">
                    <option value="" disabled>{{ $t('settings.tasks.form.type.placeholder') }}</option>
                    <option v-for="(metaItem, key) in taskTypeMeta" :key="key" :value="key">{{ $t('taskTypes.' + key) }}</option>
                </select>
            </div>
            <div>
                <label for="task-code" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.tasks.form.projectCode.label') }}</label>
                <input id="task-code" v-model="form.code" type="text" required :placeholder="$t('settings.tasks.form.projectCode.placeholder')" class="h-11 w-full rounded-md border border-input bg-background px-3 font-mono text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
            </div>
            <div>
                <label for="task-id" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.tasks.form.id.label') }}</label>
                <input id="task-id" v-model="form.id" type="number" min="0" required class="h-11 w-full rounded-md border border-input bg-background px-3 font-mono text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
            </div>
            <div>
                <label for="task-default-value" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.tasks.form.defaultValue.label') }}</label>
                <input id="task-default-value" v-model="form.defaultValue" type="text" required :placeholder="$t('settings.tasks.form.defaultValue.placeholder')" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
            </div>
        </div>

        <div class="mt-4">
            <label for="task-title" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.tasks.form.title.label') }}</label>
            <input id="task-title" v-model="form.title" type="text" required :placeholder="$t('settings.tasks.form.title.placeholder')" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
        </div>

        <div class="mt-4">
            <label for="task-examples" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.tasks.form.examples.label') }}</label>
            <textarea id="task-examples" v-model="form.examples" rows="3" :placeholder="$t('settings.tasks.form.examples.placeholder')" class="w-full resize-y rounded-md border border-input bg-background px-3 py-2.5 text-sm leading-relaxed outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
        </div>

        <div class="mt-5 flex flex-wrap gap-2">
            <UiButton type="submit">
                <Save v-if="editing" class="size-4" aria-hidden="true" />
                <Plus v-else class="size-4" aria-hidden="true" />
                {{ editing ? $t('settings.tasks.updateButton') : $t('settings.tasks.createButton') }}
            </UiButton>
            <UiButton v-if="editing" variant="ghost" @click="emit('on-cancel')">
                <X class="size-4" aria-hidden="true" /> Отмена
            </UiButton>
        </div>
    </form>
</template>
