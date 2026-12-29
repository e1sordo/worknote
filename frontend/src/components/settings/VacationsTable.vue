<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { CalendarPlus, Pencil, Plus, Trash2, X } from '@lucide/vue';
import {
    DialogClose,
    DialogContent,
    DialogDescription,
    DialogOverlay,
    DialogPortal,
    DialogRoot,
    DialogTitle
} from 'reka-ui';
import moment from 'moment';
import { useI18n } from 'vue-i18n';
import api, { type Vacation } from '@/api/backend-api';
import UiButton from '@/components/ui/button/Button.vue';

const { t, locale } = useI18n();
const vacations = ref<Vacation[]>([]);
const isOpen = ref(false);
const editingVacation = ref<Vacation | null>(null);
const loading = ref(true);
const saving = ref(false);
const error = ref('');
const formError = ref('');
const dateDelta = ref(0);
const form = ref<Vacation>({ id: 0, startDate: '', endDate: '', totalDays: 0, confirmed: false, synced: false });

async function fetchVacations() {
    loading.value = true;
    error.value = '';
    try {
        const response = await api.vacations();
        vacations.value = response.data;
    } catch (err) {
        console.error(err);
        error.value = 'Не удалось загрузить отпуска.';
    } finally {
        loading.value = false;
    }
}

function openModal(vacation?: Vacation) {
    formError.value = '';
    if (vacation) {
        editingVacation.value = { ...vacation };
        form.value = { ...vacation };
        dateDelta.value = calcDays(form.value.startDate, form.value.endDate);
    } else {
        const today = moment().format('YYYY-MM-DD');
        editingVacation.value = null;
        form.value = {
            id: 0,
            startDate: today,
            endDate: moment(today).add(4, 'days').format('YYYY-MM-DD'),
            totalDays: 5,
            confirmed: false,
            synced: false
        };
        dateDelta.value = 5;
    }
    isOpen.value = true;
}

async function saveVacation() {
    saving.value = true;
    formError.value = '';
    try {
        form.value.totalDays = calcDays(form.value.startDate, form.value.endDate);
        await api.upsertVacation(form.value);
        await fetchVacations();
        isOpen.value = false;
    } catch (err) {
        console.error(err);
        formError.value = 'Не удалось сохранить отпуск. Проверьте даты и попробуйте ещё раз.';
    } finally {
        saving.value = false;
    }
}

async function deleteVacation(vacation: Vacation) {
    if (!window.confirm(t('settings.vacations.deleteConfirm') as string)) return;
    error.value = '';
    try {
        await api.deleteVacation(vacation.id);
        await fetchVacations();
    } catch (err) {
        console.error(err);
        error.value = 'Не удалось удалить отпуск.';
    }
}

function calcDays(start: string, end: string) {
    if (!start || !end) return 0;
    return moment(end).diff(moment(start), 'days') + 1;
}

function syncEndDate(changed: 'start' | 'end') {
    if (changed === 'start' && form.value.startDate) {
        form.value.endDate = moment(form.value.startDate).add(dateDelta.value - 1, 'days').format('YYYY-MM-DD');
    }
    dateDelta.value = calcDays(form.value.startDate, form.value.endDate);
}

function formatDate(date: string) {
    return moment(date).locale(locale.value).format('D MMMM YYYY');
}

function relativeTime(start: string, end: string) {
    const now = moment();
    if (now.isBefore(start)) return t('settings.vacations.startsIn', { time: moment(start).fromNow(true) });
    if (now.isAfter(end)) return t('settings.vacations.endedAgo', { time: moment(end).fromNow(true) });
    return t('settings.vacations.nowOnVacation');
}

onMounted(fetchVacations);
</script>

<template>
    <div>
        <div class="flex flex-wrap items-center justify-between gap-3 p-5 sm:px-6">
            <span class="text-sm text-muted-foreground">{{ vacations.length ? `Всего отпусков: ${vacations.length}` : 'История и планы отпусков' }}</span>
            <UiButton @click="openModal()">
                <Plus class="size-4" aria-hidden="true" /> {{ $t('settings.vacations.create') }}
            </UiButton>
        </div>

        <div v-if="error" role="alert" class="mx-5 mb-5 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-destructive/10 px-4 py-3 text-sm text-destructive sm:mx-6">
            <span>{{ error }}</span>
            <UiButton variant="outline" size="sm" @click="fetchVacations">Обновить</UiButton>
        </div>

        <div v-if="loading" class="border-t border-border py-16 text-center text-muted-foreground">Загружаем отпуска…</div>
        <div v-else-if="!vacations.length" class="flex flex-col items-center border-t border-border px-5 py-16 text-center">
            <CalendarPlus class="mb-3 size-8 text-muted-foreground" aria-hidden="true" />
            <p class="m-0 font-semibold">Отпусков пока нет</p>
            <p class="mb-0 mt-1 text-sm text-muted-foreground">Добавьте планируемые даты, чтобы они появились в календаре.</p>
        </div>
        <div v-else class="overflow-x-auto border-t border-border">
            <table class="w-full border-collapse text-left text-sm">
                <thead class="bg-muted/60 text-xs text-muted-foreground">
                    <tr>
                        <th class="min-w-40 px-5 py-3 font-semibold">{{ $t('settings.vacations.startDate') }}</th>
                        <th class="min-w-40 px-4 py-3 font-semibold">{{ $t('settings.vacations.endDate') }}</th>
                        <th class="min-w-24 px-4 py-3 text-center font-semibold">{{ $t('settings.vacations.totalDays') }}</th>
                        <th class="min-w-44 px-4 py-3 font-semibold">{{ $t('settings.vacations.relativeTime') }}</th>
                        <th class="min-w-36 px-4 py-3 font-semibold">Статус</th>
                        <th class="min-w-32 px-5 py-3 text-right font-semibold">Действия</th>
                    </tr>
                </thead>
                <tbody>
                    <tr v-for="vacation in vacations" :key="vacation.id" class="border-t border-border transition-colors hover:bg-muted/35">
                        <td class="px-5 py-4 font-medium">{{ formatDate(vacation.startDate) }}</td>
                        <td class="px-4 py-4">{{ formatDate(vacation.endDate) }}</td>
                        <td class="px-4 py-4 text-center font-mono font-semibold">{{ calcDays(vacation.startDate, vacation.endDate) }}</td>
                        <td class="px-4 py-4 text-muted-foreground">{{ relativeTime(vacation.startDate, vacation.endDate) }}</td>
                        <td class="px-4 py-4">
                            <div class="flex flex-wrap gap-1.5">
                                <span class="rounded-full px-2.5 py-1 text-xs font-semibold" :class="vacation.confirmed ? 'bg-[#e3eee5] text-[#315f43] dark:bg-[#293e30] dark:text-[#b8ddc4]' : 'bg-[#f5ecd7] text-[#71551f] dark:bg-[#403722] dark:text-[#ead49c]'">
                                    {{ vacation.confirmed ? $t('settings.vacations.confirmed') : $t('settings.vacations.notConfirmed') }}
                                </span>
                                <span class="rounded-full bg-secondary px-2.5 py-1 text-xs font-semibold text-muted-foreground">
                                    {{ vacation.synced ? $t('settings.vacations.synced') : $t('settings.vacations.notSynced') }}
                                </span>
                            </div>
                        </td>
                        <td class="px-5 py-3">
                            <div class="flex justify-end gap-1">
                                <UiButton variant="ghost" size="icon" :aria-label="`Редактировать отпуск с ${formatDate(vacation.startDate)}`" @click="openModal(vacation)">
                                    <Pencil class="size-4" aria-hidden="true" />
                                </UiButton>
                                <UiButton v-if="!vacation.synced" variant="ghost" size="icon" class="text-destructive hover:bg-destructive/10" aria-label="Удалить отпуск" @click="deleteVacation(vacation)">
                                    <Trash2 class="size-4" aria-hidden="true" />
                                </UiButton>
                            </div>
                        </td>
                    </tr>
                </tbody>
            </table>
        </div>

        <DialogRoot v-model:open="isOpen">
            <DialogPortal>
                <DialogOverlay class="fixed inset-0 z-40 bg-[#14231a]/55 backdrop-blur-[2px]" />
                <DialogContent class="new-home-portal fixed left-1/2 top-1/2 z-50 max-h-[90dvh] w-[calc(100%-2rem)] max-w-lg -translate-x-1/2 -translate-y-1/2 overflow-y-auto rounded-2xl border border-border bg-card text-card-foreground shadow-2xl outline-none">
                    <div class="flex items-start justify-between gap-4 border-b border-border p-5 sm:p-6">
                        <div>
                            <DialogTitle class="m-0 text-xl font-bold tracking-[-0.025em]">
                                {{ editingVacation?.id ? $t('settings.vacations.editVacation') : $t('settings.vacations.createVacation') }}
                            </DialogTitle>
                            <DialogDescription class="mb-0 mt-1 text-sm text-muted-foreground">Укажите даты и статус планируемого отпуска.</DialogDescription>
                        </div>
                        <DialogClose as-child>
                            <UiButton variant="ghost" size="icon" aria-label="Закрыть окно"><X class="size-4" aria-hidden="true" /></UiButton>
                        </DialogClose>
                    </div>

                    <form @submit.prevent="saveVacation">
                        <div class="p-5 sm:p-6">
                            <div v-if="formError" role="alert" class="mb-4 rounded-lg bg-destructive/10 px-4 py-3 text-sm text-destructive">{{ formError }}</div>
                            <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
                                <div>
                                    <label for="vacation-start" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.vacations.startDate') }}</label>
                                    <input id="vacation-start" v-model="form.startDate" type="date" required class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none focus:border-ring focus:ring-2 focus:ring-ring/20" @change="syncEndDate('start')" />
                                </div>
                                <div>
                                    <label for="vacation-end" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.vacations.endDate') }}</label>
                                    <input id="vacation-end" v-model="form.endDate" type="date" required class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none focus:border-ring focus:ring-2 focus:ring-ring/20" @change="syncEndDate('end')" />
                                </div>
                            </div>
                            <div class="mt-4 rounded-lg bg-secondary px-4 py-3 text-sm">
                                {{ $t('settings.vacations.totalDays') }}: <span class="font-mono font-semibold">{{ calcDays(form.startDate, form.endDate) }}</span>
                            </div>
                            <div class="mt-5 space-y-3">
                                <label class="flex min-h-11 cursor-pointer items-center gap-3 text-sm font-medium">
                                    <input v-model="form.confirmed" type="checkbox" class="size-4 accent-primary" /> {{ $t('settings.vacations.confirmed') }}
                                </label>
                                <label class="flex min-h-11 cursor-pointer items-center gap-3 text-sm font-medium">
                                    <input v-model="form.synced" type="checkbox" class="size-4 accent-primary" /> {{ $t('settings.vacations.synced') }}
                                </label>
                            </div>
                        </div>
                        <div class="flex flex-wrap justify-end gap-2 border-t border-border p-5 sm:px-6">
                            <DialogClose as-child><UiButton variant="outline">{{ $t('settings.vacations.cancel') }}</UiButton></DialogClose>
                            <UiButton type="submit" :disabled="saving">{{ saving ? 'Сохраняем…' : $t('settings.vacations.save') }}</UiButton>
                        </div>
                    </form>
                </DialogContent>
            </DialogPortal>
        </DialogRoot>
    </div>
</template>
