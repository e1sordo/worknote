<script lang="ts">
import { defineComponent } from 'vue';
import { CheckCircle2, Save } from '@lucide/vue';
import PageHeader from '@/components/layout/PageHeader.vue';
import UiButton from '@/components/ui/button/Button.vue';
import SettingsSection from '@/components/settings/SettingsSection.vue';
import VacationsTable from '@/components/settings/VacationsTable.vue';
import ProjectsTable from '@/components/settings/ProjectsTable.vue';
import TaskTable from '@/components/settings/TaskTable.vue';
import LocaleSwitcher from '@/components/settings/LocaleSwitcher.vue';

const jiraSettingsKey = 'settings:jira';

export default defineComponent({
    name: 'SettingsView',
    components: {
        PageHeader,
        UiButton,
        SettingsSection,
        VacationsTable,
        ProjectsTable,
        TaskTable,
        LocaleSwitcher,
        CheckCircle2,
        Save
    },
    data() {
        return {
            proxyUrl: '',
            serverUrl: '',
            username: '',
            password: '',
            saved: false
        };
    },
    created() {
        this.loadJiraSettings();
    },
    methods: {
        loadJiraSettings() {
            const savedSettings = localStorage.getItem(jiraSettingsKey);
            if (savedSettings) {
                const { proxyUrl, serverUrl, username, password } = JSON.parse(savedSettings);
                this.proxyUrl = proxyUrl;
                this.serverUrl = serverUrl;
                this.username = username;
                this.password = password;
            }
        },
        saveJiraSettings() {
            localStorage.setItem(jiraSettingsKey, JSON.stringify({
                proxyUrl: this.proxyUrl,
                serverUrl: this.serverUrl,
                username: this.username,
                password: this.password
            }));
            this.saved = true;
        }
    }
});
</script>

<template>
    <main class="mx-auto max-w-[1200px] px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
        <PageHeader title="Настройки" description="Управление отпусками, проектами, задачами и интеграцией с Jira." />

        <div class="space-y-6">
            <SettingsSection
                :title="$t('settings.vacations.title')"
                description="Планируйте отпуска и следите за их подтверждением и синхронизацией."
                flush
            >
                <VacationsTable />
            </SettingsSection>

            <SettingsSection
                :title="$t('settings.projects.title')"
                description="Активные проекты доступны при добавлении и поиске рабочих записей."
                flush
            >
                <ProjectsTable />
            </SettingsSection>

            <SettingsSection
                :title="$t('settings.tasks.title')"
                description="Создавайте задачи, меняйте значения по умолчанию и скрывайте завершённые."
                flush
            >
                <TaskTable />
            </SettingsSection>

            <div class="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(240px,0.65fr)_minmax(0,1.35fr)]">
                <SettingsSection :title="$t('settings.language.title')" description="Язык интерфейса Worknote.">
                    <LocaleSwitcher />
                </SettingsSection>

                <SettingsSection :title="$t('settings.jira.title')" description="Параметры подключения сохраняются локально в этом браузере.">
                    <form @submit.prevent="saveJiraSettings" @input="saved = false">
                        <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
                            <div>
                                <label for="proxyUrlInput" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.jira.form.proxyUrl.label') }}</label>
                                <input id="proxyUrlInput" v-model="proxyUrl" type="url" autocomplete="url" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
                            </div>
                            <div>
                                <label for="serverUrlInput" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.jira.form.serverUrl.label') }}</label>
                                <input id="serverUrlInput" v-model="serverUrl" type="url" autocomplete="url" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
                            </div>
                            <div>
                                <label for="usernameInput" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.jira.form.login.label') }}</label>
                                <input id="usernameInput" v-model="username" type="text" autocomplete="username" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
                            </div>
                            <div>
                                <label for="passwordInput" class="mb-1.5 block text-sm font-semibold">{{ $t('settings.jira.form.password.label') }}</label>
                                <input id="passwordInput" v-model="password" type="password" autocomplete="current-password" class="h-11 w-full rounded-md border border-input bg-background px-3 text-sm outline-none transition-colors focus:border-ring focus:ring-2 focus:ring-ring/20" />
                            </div>
                        </div>
                        <div class="mt-5 flex flex-wrap items-center gap-3">
                            <UiButton type="submit">
                                <Save class="size-4" aria-hidden="true" />
                                {{ $t('settings.jira.submitButton') }}
                            </UiButton>
                            <span v-if="saved" role="status" class="flex items-center gap-1.5 text-sm font-medium text-primary">
                                <CheckCircle2 class="size-4" aria-hidden="true" /> Настройки сохранены
                            </span>
                        </div>
                    </form>
                </SettingsSection>
            </div>
        </div>
    </main>
</template>
