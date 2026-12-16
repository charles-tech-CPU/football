<template>
  <section class="hero">
    <span class="hero-eyebrow">Clubs</span>
    <h1>Reportés / Suspendus</h1>
    <p class="section-intro">Tous les matchs reportés ou suspendus, toutes compétitions confondues.</p>
  </section>

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />

  <div v-if="matches.length" class="table-scroll">
  <table>
    <thead>
      <tr>
        <th>Date</th>
        <th>Heure</th>
        <th>Compétition</th>
        <th>Journée</th>
        <th>Équipe 1</th>
        <th></th>
        <th></th>
        <th>Équipe 2</th>
        <th>Statut</th>
        <th></th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="m in matches" :key="m.id" :class="rowClass(m)">
        <MatchDateTimeCells v-model:date="edits[m.id].date" v-model:time="edits[m.id].time" />
        <td>
          <router-link :to="competitionLink(m)" class="team-cell competition-link" :class="competitionBadgeClass(m)" title="Voir le classement">
            <FlagIcon v-if="m.competitionCountry" :country="m.competitionCountry" />
            {{ m.competitionName }}
          </router-link>
        </td>
        <td>{{ m.roundLabel }}</td>
        <td>
          <TeamSelect v-model="edits[m.id].team1Id" :teams="teamOptionsFor(m, edits[m.id].team1Id)" aria-label="Équipe domicile" />
        </td>
        <MatchScoreCells v-model:score1="edits[m.id].score1" v-model:score2="edits[m.id].score2" />
        <td>
          <TeamSelect v-model="edits[m.id].team2Id" :teams="teamOptionsFor(m, edits[m.id].team2Id)" aria-label="Équipe extérieur" />
        </td>
        <td>
          <MatchStatusSelect
            v-model="edits[m.id].status"
            v-model:score1="edits[m.id].score1"
            v-model:score2="edits[m.id].score2"
            :team1-name="m.team1Name"
            :team2-name="m.team2Name"
/>
        </td>
        <td>
          <button @click="saveMatch(m)">Enregistrer</button>
          <button type="button" class="delete-btn" title="Supprimer ce match" aria-label="Supprimer ce match" @click="deleteMatch(m)">🗑</button>
        </td>
      </tr>
    </tbody>
  </table>
  </div>
  <p v-else-if="loaded && !loadError" class="empty-state">Aucun match reporté ou suspendu pour l'instant.</p>
  <p v-if="error" class="error-text">{{ error }}</p>
  <StandingsImpact :impact="impact" @close="dismissImpact" />
</template>

<script setup>
import { onMounted, ref } from 'vue'
import api from '../services/api'
import FlagIcon from '../components/FlagIcon.vue'
import LoadStatus from '../components/LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import MatchDateTimeCells from '../components/MatchDateTimeCells.vue'
import MatchScoreCells from '../components/MatchScoreCells.vue'
import MatchStatusSelect from '../components/MatchStatusSelect.vue'
import { competitionBadgeClass, competitionLink } from '../utils/competitionBadge'
import { teamOptionsFor as teamOptionsAmong } from '../utils/matchEdit'
import { useMatchEdits } from '../composables/useMatchEdits'
import TeamSelect from '../components/TeamSelect.vue'
import StandingsImpact from '../components/StandingsImpact.vue'

const matches = ref([])
const teams = ref([])
const { loading, error: loadError, loaded, run } = useLoader('Impossible de charger les matchs reportés ou suspendus.')
const { edits, error, resetEdits, rowClass, saveMatch, deleteMatch, impact, dismissImpact } = useMatchEdits({ teams, reload: load })

// Clubs du pays de la competition du match (tous pour une coupe d'Europe), cf. utils/matchEdit.
function teamOptionsFor(m, currentId) {
  return teamOptionsAmong(teams.value, m.competitionCountry, currentId)
}

function load() {
  return run(async () => {
    const [matchList, teamList] = await Promise.all([
      api.getPostponedMatches(),
      api.getTeams()
    ])
    matches.value = matchList
    teams.value = teamList
    resetEdits(matches.value)
  })
}

onMounted(load)
</script>
