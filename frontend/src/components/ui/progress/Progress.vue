<script setup lang="ts">
import { ProgressIndicator, ProgressRoot } from 'reka-ui';
import { cn } from '@/lib/utils';

defineOptions({ name: 'UiProgress' });

const props = withDefaults(defineProps<{ value?: number; class?: string }>(), {
    value: 0,
    class: ''
});
</script>

<template>
    <ProgressRoot
        :model-value="Math.max(0, Math.min(100, props.value))"
        :class="cn('relative h-2 w-full overflow-hidden rounded-full bg-secondary', props.class)"
    >
        <ProgressIndicator
            class="h-full w-full flex-1 bg-primary transition-transform duration-300"
            :style="{ transform: `translateX(-${100 - Math.max(0, Math.min(100, props.value))}%)` }"
        />
    </ProgressRoot>
</template>
