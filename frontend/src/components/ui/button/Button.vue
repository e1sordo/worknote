<script setup lang="ts">
import { cva } from 'class-variance-authority';
import { cn } from '@/lib/utils';

defineOptions({ name: 'UiButton' });

const buttonVariants = cva(
    'inline-flex shrink-0 cursor-pointer items-center justify-center gap-2 whitespace-nowrap rounded-md text-sm font-semibold outline-none transition-[background-color,color,border-color,box-shadow,transform] duration-200 hover:-translate-y-px focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 active:translate-y-0 disabled:pointer-events-none disabled:opacity-50',
    {
        variants: {
            variant: {
                default: 'border border-primary bg-primary text-primary-foreground hover:bg-primary/90',
                outline: 'border border-input bg-card text-foreground hover:bg-accent',
                secondary: 'border border-secondary bg-secondary text-secondary-foreground hover:bg-secondary/80',
                ghost: 'border border-transparent bg-transparent text-foreground hover:bg-accent'
            },
            size: {
                default: 'h-11 px-4 py-2',
                sm: 'h-9 px-3 text-xs',
                icon: 'size-11'
            }
        },
        defaultVariants: {
            variant: 'default',
            size: 'default'
        }
    }
);

const props = withDefaults(
    defineProps<{
        variant?: 'default' | 'outline' | 'secondary' | 'ghost';
        size?: 'default' | 'sm' | 'icon';
        type?: 'button' | 'submit' | 'reset';
        class?: string;
    }>(),
    { variant: 'default', size: 'default', type: 'button', class: '' }
);
</script>

<template>
    <button :type="props.type" :class="cn(buttonVariants({ variant: props.variant, size: props.size }), props.class)">
        <slot />
    </button>
</template>
