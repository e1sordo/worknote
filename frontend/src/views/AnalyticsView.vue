<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { BarChart3, CircleAlert, Clock3, Layers3, RefreshCw, TrendingUp } from '@lucide/vue';
import api, { type TimeDistributionDto } from '@/api/backend-api';
import PageHeader from '@/components/layout/PageHeader.vue';
import UiButton from '@/components/ui/button/Button.vue';
import { formatDuration } from '@/utils/home';

interface OutputData {
    name: string;
    data: number[];
}

const loading = ref(true);
const error = ref('');
const sourceData = ref<TimeDistributionDto[]>([]);
const chartSeries = ref<OutputData[]>([]);
const chartOptions = ref<Record<string, unknown>>({});

const typeLabels: Record<string, string> = {
    DEVELOPMENT: 'Разработка',
    PROCESS_MAINTENANCE: 'Командные процессы',
    TRAINING_AND_DEVELOPMENT: 'Обучение',
    DUTY: 'Дежурство'
};

const typeColors = ['#527b60', '#65899a', '#b28a3e', '#8c739b', '#a56656', '#75864f'];
const typeOrder = computed(() => Array.from(new Set(sourceData.value.flatMap((item) => Object.keys(item.byTypes))))
    .filter((name) => sourceData.value.some((period) => (period.byTypes[name] ?? 0) > 0)));

const distribution = computed(() => {
    const totals = new Map<string, number>();
    sourceData.value.forEach((period) => {
        Object.entries(period.byTypes).forEach(([name, minutes]) => {
            totals.set(name, (totals.get(name) ?? 0) + minutes);
        });
    });
    return Array.from(totals, ([name, minutes]) => ({ name, minutes }))
        .filter((item) => item.minutes > 0)
        .sort((a, b) => b.minutes - a.minutes);
});

const totalMinutes = computed(() => distribution.value.reduce((sum, item) => sum + item.minutes, 0));
const averageMinutes = computed(() => sourceData.value.length ? Math.round(totalMinutes.value / sourceData.value.length) : 0);
const maxTypeMinutes = computed(() => Math.max(...distribution.value.map((item) => item.minutes), 1));
const leadingType = computed(() => distribution.value[0]);
const leadingShare = computed(() => leadingType.value && totalMinutes.value ? Math.round((leadingType.value.minutes / totalMinutes.value) * 100) : 0);

function typeLabel(type: string) {
    return typeLabels[type] ?? type.replaceAll('_', ' ').toLowerCase();
}

function typeColor(type: string) {
    const index = Math.max(0, typeOrder.value.indexOf(type));
    return typeColors[index % typeColors.length];
}

function formatPeriod(date: string) {
    return new Date(`${date}T12:00:00`).toLocaleDateString('ru-RU', { day: 'numeric', month: 'short' });
}

function transformData(input: TimeDistributionDto[]): [OutputData[], string[]] {
    const output = typeOrder.value.map((name) => ({
        name: typeLabel(name),
        data: input.map((item) => (item.byTypes[name] ?? 0) / 60)
    }));
    return [output, input.map((item) => formatPeriod(item.periodEnd))];
}

function renderChart(data: TimeDistributionDto[]) {
    const [outputData, periods] = transformData(data);
    chartSeries.value = outputData;
    const totals = periods.map((_, index) => outputData.reduce((sum, item) => sum + item.data[index], 0));
    const maxY = Math.max(...totals, 0);

    chartOptions.value = {
        chart: {
            type: 'bar',
            stacked: true,
            toolbar: { show: false },
            fontFamily: 'Manrope Variable, sans-serif',
            parentHeightOffset: 0
        },
        colors: typeColors,
        plotOptions: {
            bar: { borderRadius: 3, columnWidth: '58%' }
        },
        stroke: { width: 1, colors: ['#f4f5f0'] },
        xaxis: {
            categories: periods,
            axisBorder: { show: false },
            axisTicks: { show: false },
            labels: { style: { colors: '#65736b', fontSize: '12px' } }
        },
        yaxis: {
            max: Math.max(maxY, 40),
            decimalsInFloat: 0,
            title: { text: 'Часы', style: { color: '#65736b', fontWeight: 500 } },
            labels: { style: { colors: '#65736b', fontSize: '12px' } }
        },
        grid: { borderColor: '#e2e5df', strokeDashArray: 4, padding: { left: 12, right: 12 } },
        legend: { position: 'bottom', horizontalAlign: 'left', fontSize: '13px', markers: { size: 6 } },
        dataLabels: {
            enabled: true,
            formatter: (value: number) => value >= 1 ? `${value.toFixed(value % 1 ? 1 : 0)} ч` : ''
        },
        tooltip: {
            y: { formatter: (value: number) => `${value.toFixed(1)} ч` }
        },
        responsive: [{
            breakpoint: 640,
            options: {
                dataLabels: { enabled: false },
                plotOptions: { bar: { columnWidth: '72%' } }
            }
        }]
    };
}

async function fetchData() {
    loading.value = true;
    error.value = '';
    try {
        const response = await api.getTimeDistributionByTypeOfTasksPerWeeks();
        sourceData.value = response.data.data;
        renderChart(sourceData.value);
    } catch (err) {
        console.error('Ошибка при загрузке аналитики:', err);
        error.value = 'Не удалось загрузить аналитику. Проверьте соединение и попробуйте ещё раз.';
    } finally {
        loading.value = false;
    }
}

onMounted(fetchData);
</script>

<template>
    <main class="mx-auto max-w-[1600px] px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
        <PageHeader title="Аналитика" description="Как распределяется ваше время между типами работ от недели к неделе.">
            <template #actions>
                <UiButton variant="outline" :disabled="loading" @click="fetchData">
                    <RefreshCw class="size-4" :class="{ 'animate-spin': loading }" aria-hidden="true" />
                    Обновить
                </UiButton>
            </template>
        </PageHeader>

        <div v-if="error" role="alert" class="mb-6 flex items-center gap-3 rounded-xl border border-destructive/30 bg-destructive/10 p-4">
            <CircleAlert class="size-5 shrink-0 text-destructive" aria-hidden="true" />
            <span>{{ error }}</span>
        </div>

        <div class="mb-6 grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div class="rounded-xl border border-border bg-card p-4 shadow-xs">
                <div class="flex items-center gap-2 text-sm text-muted-foreground"><Clock3 class="size-4 text-primary" aria-hidden="true" /> Всего за период</div>
                <p class="mb-0 mt-2 font-mono text-2xl font-semibold tracking-[-0.04em]">{{ formatDuration(totalMinutes) }}</p>
            </div>
            <div class="rounded-xl border border-border bg-card p-4 shadow-xs">
                <div class="flex items-center gap-2 text-sm text-muted-foreground"><TrendingUp class="size-4 text-primary" aria-hidden="true" /> В среднем за неделю</div>
                <p class="mb-0 mt-2 font-mono text-2xl font-semibold tracking-[-0.04em]">{{ formatDuration(averageMinutes) }}</p>
            </div>
            <div class="rounded-xl border border-border bg-card p-4 shadow-xs">
                <div class="flex items-center gap-2 text-sm text-muted-foreground"><Layers3 class="size-4 text-primary" aria-hidden="true" /> Основной тип работ</div>
                <p class="mb-0 mt-2 truncate text-xl font-semibold tracking-[-0.03em]">{{ leadingType ? typeLabel(leadingType.name) : 'Нет данных' }}</p>
                <p v-if="leadingType" class="mb-0 mt-1 text-xs text-muted-foreground">{{ leadingShare }}% всего времени</p>
            </div>
        </div>

        <div class="grid grid-cols-1 items-start gap-6 xl:grid-cols-[minmax(0,1.6fr)_minmax(280px,0.8fr)]">
            <section class="min-w-0 overflow-hidden rounded-2xl border border-border bg-card shadow-xs" aria-labelledby="allocation-heading">
                <header class="p-5 sm:px-6">
                    <h2 id="allocation-heading" class="m-0 text-xl font-bold tracking-[-0.025em]">Распределение времени</h2>
                    <p class="mb-0 mt-1 text-sm text-muted-foreground">Суммарная длительность записей по неделям, в часах.</p>
                </header>
                <div class="border-t border-border p-3 sm:p-5">
                    <div v-if="loading" class="flex h-[400px] items-center justify-center text-muted-foreground">Загружаем аналитику…</div>
                    <div v-else-if="!chartSeries.length" class="flex h-[400px] flex-col items-center justify-center text-center">
                        <BarChart3 class="mb-3 size-8 text-muted-foreground" aria-hidden="true" />
                        <p class="m-0 font-semibold">Пока недостаточно данных</p>
                        <p class="mb-0 mt-1 text-sm text-muted-foreground">Добавьте рабочие записи, чтобы увидеть распределение.</p>
                    </div>
                    <apexchart v-else width="100%" height="400" type="bar" :options="chartOptions" :series="chartSeries" />
                </div>
            </section>

            <section class="overflow-hidden rounded-2xl border border-border bg-card shadow-xs" aria-labelledby="types-heading">
                <header class="p-5 sm:px-6">
                    <h2 id="types-heading" class="m-0 text-xl font-bold tracking-[-0.025em]">По типам работ</h2>
                    <p class="mb-0 mt-1 text-sm text-muted-foreground">Доля каждого направления за весь период.</p>
                </header>
                <div class="border-t border-border px-5 py-2 sm:px-6">
                    <div v-if="!loading && !distribution.length" class="py-10 text-center text-sm text-muted-foreground">Данных пока нет</div>
                    <div v-for="item in distribution" :key="item.name" class="border-b border-border py-5 last:border-b-0">
                        <div class="flex items-start justify-between gap-4">
                            <div class="min-w-0">
                                <p class="m-0 truncate font-semibold">{{ typeLabel(item.name) }}</p>
                                <p class="mb-0 mt-1 text-xs text-muted-foreground">{{ totalMinutes ? Math.round((item.minutes / totalMinutes) * 100) : 0 }}% периода</p>
                            </div>
                            <span class="shrink-0 font-mono text-sm font-semibold">{{ formatDuration(item.minutes) }}</span>
                        </div>
                        <div class="mt-3 h-2 overflow-hidden rounded-full bg-secondary">
                            <div class="h-full rounded-full" :style="{ width: `${(item.minutes / maxTypeMinutes) * 100}%`, backgroundColor: typeColor(item.name) }" aria-hidden="true" />
                        </div>
                    </div>
                </div>
            </section>
        </div>
    </main>
</template>
