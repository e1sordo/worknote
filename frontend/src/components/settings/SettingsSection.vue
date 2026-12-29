<script setup lang="ts">
defineProps<{ title: string; description?: string; flush?: boolean }>();
</script>

<template>
    <section class="overflow-hidden rounded-2xl border border-border bg-card shadow-xs">
        <header class="flex flex-wrap items-center justify-between gap-3 p-5 sm:px-6">
            <div>
                <h2 class="m-0 text-xl font-bold tracking-[-0.025em]">{{ title }}</h2>
                <p v-if="description" class="mb-0 mt-1 text-sm text-muted-foreground">{{ description }}</p>
            </div>
            <slot name="actions" />
        </header>
        <div class="border-t border-border" :class="flush ? '' : 'p-5 sm:p-6'">
            <slot />
        </div>
    </section>
</template>
