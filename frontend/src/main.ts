import App from '@/App.vue';
import '@fontsource-variable/manrope';
import '@fontsource/ibm-plex-mono/400.css';
import '@fontsource/ibm-plex-mono/500.css';
import '@fontsource/ibm-plex-mono/600.css';
import '@/assets/tailwind.css';
import i18n from '@/i18n';
import '@/logout-scheduler';
import router from '@/router';
import { listenForThemeChanges } from '@/theme';
import 'bootstrap-icons/font/bootstrap-icons.css';
import 'bootstrap/dist/css/bootstrap.min.css';
import { createApp } from 'vue';
import VueApexCharts from 'vue3-apexcharts';

listenForThemeChanges();

createApp(App)
    .use(router)
    .use(i18n as any)
    .use(VueApexCharts)
    .mount('#app');

import 'bootstrap/dist/js/bootstrap.js';
