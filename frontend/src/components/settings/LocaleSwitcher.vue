<script setup lang="ts">
import { useI18n } from 'vue-i18n';

const { locale } = useI18n();
const locales = [
    { value: 'ru', label: 'Русский' },
    { value: 'en', label: 'English' },
    { value: 'es', label: 'Español' }
];

function updateLocale() {
    localStorage.setItem('locale', locale.value);
}
</script>

<template>
    <label class="block">
        <span class="sr-only">Язык интерфейса</span>
        <select v-model="locale" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm font-medium outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" @change="updateLocale">
            <option v-for="item in locales" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
    </label>
</template>
