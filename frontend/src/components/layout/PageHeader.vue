<script setup lang="ts">
defineProps<{ title: string; description?: string }>();
</script>

<template>
    <div class="mb-6 flex flex-wrap items-end justify-between gap-4 sm:mb-8">
        <div class="min-w-0">
            <h1 class="m-0 text-3xl font-bold tracking-[-0.04em] text-foreground sm:text-4xl">{{ title }}</h1>
            <p v-if="description" class="mb-0 mt-2 max-w-[68ch] text-base leading-relaxed text-muted-foreground">
                {{ description }}
            </p>
        </div>
        <div v-if="$slots.actions" class="flex flex-wrap items-center gap-2">
            <slot name="actions" />
        </div>
    </div>
</template>
