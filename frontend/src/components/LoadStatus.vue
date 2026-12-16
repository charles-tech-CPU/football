<template>
  <p v-if="loading" class="loading-state" role="status">{{ label }}</p>
  <div v-else-if="error" class="load-error" role="alert">
    <p>{{ error }}</p>
    <button type="button" @click="emit('retry')">Réessayer</button>
  </div>
</template>

<script setup>
// Etat de chargement / d'erreur d'un ecran (cf. useLoader) ; l'etat vide reste propre a chaque
// ecran, affiche seulement une fois les donnees chargees sans erreur.
defineProps({
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  label: { type: String, default: 'Chargement…' }
})
const emit = defineEmits(['retry'])
</script>
