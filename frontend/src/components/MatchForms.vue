<template>
  <div v-if="forms[match.team1Id] && forms[match.team2Id]" class="match-forms">
    <FormChips :form="forms[match.team1Id]" :team-name="match.team1Name" small />
    <span class="match-forms-sep" aria-hidden="true">|</span>
    <FormChips :form="forms[match.team2Id]" :team-name="match.team2Name" small />
  </div>
</template>

<script setup>
import FormChips from './FormChips.vue'

// Formes des deux equipes d'un match a venir, cote a cote (domicile | exterieur).
defineProps({
  match: { type: Object, required: true },
  // Formes par id d'equipe (cf. useTeamForms) ; rien n'est affiche tant qu'elles ne sont pas chargees.
  forms: { type: Object, required: true }
})
</script>

<style scoped>
.match-forms {
  display: flex;
  align-items: center;
  gap: 8px;
}

.match-forms-sep {
  color: var(--text-muted);
}
</style>
