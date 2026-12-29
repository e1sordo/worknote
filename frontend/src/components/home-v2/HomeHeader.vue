<script setup lang="ts">
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { BarChart3, CalendarDays, CheckCircle2, CircleDashed, History, ListChecks, NotebookTabs, Settings } from '@lucide/vue';
import UiButton from '@/components/ui/button/Button.vue';

defineProps<{ unsyncedCount?: number }>();

const { t } = useI18n();
const navigation = computed(() => [
    { to: '/', label: t('navbar.home'), icon: CalendarDays, exact: true },
    { to: '/weekly', label: t('home.header.week'), icon: ListChecks, exact: false },
    { to: '/overview', label: t('navbar.overview'), icon: BarChart3, exact: false },
    { to: '/settings', label: t('navbar.settings'), icon: Settings, exact: false }
]);
</script>

<template>
    <header class="border-b border-border bg-background/95">
        <div class="mx-auto flex min-h-[72px] max-w-[1600px] flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3 sm:px-6 lg:flex-nowrap lg:px-8">
            <router-link to="/" class="flex shrink-0 items-center gap-3 rounded-lg text-foreground no-underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring">
                <span class="flex size-10 items-center justify-center rounded-xl bg-primary text-primary-foreground">
                    <NotebookTabs class="size-5" aria-hidden="true" />
                </span>
                <span class="text-xl font-bold tracking-[-0.04em]">worknote</span>
            </router-link>

            <nav :aria-label="t('home.header.navigation')" class="home-nav flex w-full gap-1 overflow-x-auto lg:ml-5 lg:w-auto">
                <router-link
                    v-for="item in navigation"
                    :key="item.to"
                    :to="item.to"
                    :exact="item.exact"
                    class="flex h-11 shrink-0 items-center gap-2 rounded-md px-3 text-sm font-semibold text-muted-foreground no-underline transition-colors hover:bg-accent hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                    :class="{ 'bg-secondary text-foreground': item.exact ? $route.path === '/' : $route.path.startsWith(item.to) }"
                >
                    <component :is="item.icon" class="size-4" aria-hidden="true" />
                    {{ item.label }}
                </router-link>
            </nav>

            <div class="ml-auto flex items-center gap-2">
                <span
                    v-if="unsyncedCount !== undefined"
                    class="hidden items-center gap-2 text-sm text-muted-foreground md:flex"
                    :title="unsyncedCount ? t('home.header.syncPending') : t('home.header.noDrafts')"
                >
                    <CheckCircle2 v-if="!unsyncedCount" class="size-4 text-primary" aria-hidden="true" />
                    <CircleDashed v-else class="size-4 text-[#9a762f] dark:text-[#dec485]" aria-hidden="true" />
                    {{ unsyncedCount ? t('home.header.drafts', { count: unsyncedCount }) : t('home.header.allSynced') }}
                </span>
                <router-link to="/legacy" custom v-slot="{ navigate }">
                    <UiButton variant="outline" class="h-11 px-3" @click="navigate">
                        <History class="size-4" aria-hidden="true" />
                        <span class="hidden sm:inline">{{ t('home.header.oldVersion') }}</span>
                        <span class="sm:hidden">{{ t('home.header.oldVersionShort') }}</span>
                    </UiButton>
                </router-link>
                <div class="flex size-10 items-center justify-center rounded-full border border-border bg-secondary text-sm font-bold" :aria-label="t('home.header.profile')">
                    В
                </div>
            </div>
        </div>
    </header>
</template>
