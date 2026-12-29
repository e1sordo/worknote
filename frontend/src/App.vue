<script setup lang="ts">
import HomeHeader from '@/components/home-v2/HomeHeader.vue';
</script>

<template>
  <router-view v-if="$route.meta.newHome" />

  <div v-else-if="$route.meta.legacy" class="legacy-app">
    <div spellcheck="false" class="brand" contenteditable="true">&lt;WorkNote&gt;</div>
    <nav class="legacy-nav">
      <router-link to="/legacy">{{ $t("navbar.home") }}</router-link> |
      <router-link to="/overview">{{ $t("navbar.overview") }}</router-link> |
      <router-link to="/weekly">{{ $t("navbar.weekly") }}</router-link> |
      <router-link to="/settings">{{ $t("navbar.settings") }}</router-link> |
      <a href="/logout" class="link-secondary">{{ $t("navbar.logout") }}</a>
      <router-link to="/" class="new-version-link">{{ $t("home.header.newVersion") }}</router-link>
    </nav>
    <router-view />
  </div>

  <div v-else class="new-home min-h-screen bg-background text-foreground">
    <HomeHeader />
    <router-view />
  </div>
</template>

<style>
#app {
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
}

@media (prefers-color-scheme: light) {
  body {
    background-color: rgba(30, 32, 32, 0.03) !important;
  }
}

.legacy-app {
  text-align: center;
}

.brand {
  margin-top: 20px;
  font-size: 54px;
  font-weight: 800;
  outline: none;
  text-transform: uppercase;
  background: linear-gradient(135deg, #cf3566 0%, #de005d 25%, #a11dba 50%, #de005d 75%, #cf3566 100%);
  background-size: 400%;
  background-clip: text;
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  animation: animate 20s linear infinite;
}

@keyframes animate {
  to {
    background-position: 400%;
  }
}

.legacy-nav {
  padding: 30px;
}

.legacy-nav a {
  font-weight: bold;
  color: #777;
}

.legacy-nav a.router-link-exact-active {
  color: #b94242;
}

.legacy-nav .new-version-link {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  margin-left: 18px;
  padding: 6px 12px;
  border-radius: 8px;
  background: #315f43;
  color: #f4f8f4;
  text-decoration: none;
}

.legacy-nav .new-version-link:hover,
.legacy-nav .new-version-link:focus-visible {
  background: #264c35;
  color: #fff;
}
</style>
