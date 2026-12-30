<template>
  <section class="hero hero--country">
    <div class="hero-flag-bg" aria-hidden="true"><FlagIcon :country="country" /></div>
    <router-link class="back-link" to="/">← Toutes les compétitions</router-link>
    <div class="page-header">
      <FlagIcon :country="country" />
      <h1>{{ country }}</h1>
    </div>
    <div v-if="loaded" class="hero-meta">
      <span v-if="seasons.length < 2" class="hero-chip">📅 Saison {{ season }}</span>
      <span v-else class="season-switch" role="group" aria-label="Saison">
        <button
          v-for="s in seasons"
          :key="s"
          type="button"
          class="hero-chip"
          :class="{ 'hero-chip--active': s === season }"
          @click="selectSeason(s)"
        >📅 Saison {{ s }}</button>
      </span>
      <span v-if="league" class="hero-chip">🏟️ Championnat</span>
      <span v-if="cup" class="hero-chip">🏆 Coupe nationale</span>
      <span v-if="league?.closedAt" class="hero-chip">🔒 Championnat clôturé</span>
      <span v-if="drawPending" class="hero-chip hero-chip--pending" title="Aucun match saisi pour ce championnat">🎲 Calendrier pas encore tiré au sort</span>
      <span v-if="cup?.closedAt" class="hero-chip">🔒 Coupe clôturée</span>
    </div>
  </section>

  <div class="tab-bar">
    <button class="tab-btn" :class="{ active: activeTab === 'classement' }" @click="activeTab = 'classement'">Classement</button>
    <button class="tab-btn" :class="{ active: activeTab === 'championnat' }" @click="activeTab = 'championnat'">Championnat</button>
    <button class="tab-btn" :class="{ active: activeTab === 'avenir' }" @click="activeTab = 'avenir'">À venir</button>
    <button class="tab-btn" :class="{ active: activeTab === 'resultats' }" @click="activeTab = 'resultats'">Résultats</button>
    <button class="tab-btn" :class="{ active: activeTab === 'coupe' }" @click="activeTab = 'coupe'">Coupe</button>
  </div>

  <LoadStatus :loading="loading && !loaded" :error="loadError" @retry="load" />
  <p v-if="projectedError" class="error-text">{{ projectedError }}</p>

  <template v-if="loaded">
    <template v-if="activeTab === 'championnat'">
      <template v-if="league">
        <CompetitionMatches
          :competition-id="league.id"
          :check-calendar="!rankConfig?.resultsGroupSplit && league.code !== 'MALTE'"
        />
      </template>
      <p v-else class="empty-state">Pas de championnat importé pour ce pays.</p>
    </template>

    <template v-else-if="activeTab === 'avenir'">
      <template v-if="league">
        <div class="tab-bar sub-tab-bar">
          <button class="tab-btn" :class="{ active: avenirSubTab === 'championnat' }" @click="avenirSubTab = 'championnat'">Championnat</button>
          <button v-if="cup" class="tab-btn" :class="{ active: avenirSubTab === 'coupe' }" @click="avenirSubTab = 'coupe'">Coupe</button>
          <button class="tab-btn" :class="{ active: avenirSubTab === 'barrage' }" @click="avenirSubTab = 'barrage'">Barrage</button>
        </div>
        <UpcomingMatches v-if="avenirSubTab === 'championnat'" :competition-id="league.id" :round-excludes="['BARRAGE']" />
        <UpcomingMatches v-else-if="avenirSubTab === 'coupe' && cup" :competition-id="cup.id" />
        <UpcomingMatches v-else-if="avenirSubTab === 'barrage'" :competition-id="league.id" :round-includes="['BARRAGE']" />
      </template>
      <p v-else class="empty-state">Pas de championnat importé pour ce pays.</p>
    </template>

    <template v-else-if="activeTab === 'resultats'">
      <template v-if="league">
        <ResultsGrid
          :competition-id="league.id"
          :round-excludes="['BARRAGE']"
          :expect-second-phase="league.code === 'ALBANIE' || league.code === 'SUISSE'"
          :group-split="rankConfig?.resultsGroupSplit"
          :malte-phases="league.code === 'MALTE' ? maltePhasesForGrid : null"
        />
      </template>
      <p v-else class="empty-state">Pas de championnat importé pour ce pays.</p>
    </template>

    <template v-else-if="activeTab === 'coupe'">
      <template v-if="cup">
        <CupBracket :competition-id="cup.id" />
        <ClosurePanel :competition="cup" @changed="load" />
      </template>
      <p v-else class="empty-state">Pas de coupe nationale importée pour ce pays.</p>
    </template>

    <template v-else-if="activeTab === 'classement'">
      <template v-if="league">
        <template v-if="league.code === 'MALTE'">
          <div v-for="(phase, pi) in malteBlocks" :key="`malte-phase-${pi}`" class="standings-group">
            <h2>{{ phase.regular.label }}</h2>
            <StandingsTable
              :forms="standingsForms"
              :rows="phase.regular.rows"
              :team-statuses="teamStatusMap"
              :show-base-legend="false"
              :rank-markers="phase.regular.rankMarkers"
            />

            <h2>{{ phase.top.label }}</h2>
            <StandingsTable
              :forms="standingsForms"
              :rows="phase.top.rows"
              :team-statuses="teamStatusMap"
              :show-base-legend="false"
              :rank-markers="phase.top.rankMarkers"
            />

            <h2>{{ phase.bottom.label }}</h2>
            <StandingsTable
              :forms="standingsForms"
              :rows="phase.bottom.rows"
              :team-statuses="teamStatusMap"
              :show-base-legend="false"
              :barrage-slots="1"
              :relegation-slots="0"
            />
          </div>

          <div class="standings-group">
            <h2>Playoffs</h2>
            <CupBracket
              :competition-id="league.id"
              :round-includes="['DEMI-FINALE', '3E PLACE', 'FINALE']"
              :explicit-rounds="[
                { frag: 'DEMI', label: 'Demi-finales' },
                { frag: '3E PLACE', label: '3e place' },
                { frag: 'FINALE', label: 'Finale' }
              ]"
            />
          </div>

          <ul class="standings-legend">
            <li v-for="(item, ii) in rankConfig.legend" :key="ii">{{ item }}</li>
          </ul>
        </template>

        <template v-else>
          <div v-if="!rankConfig?.resultsGroupSplit" class="tab-bar sub-tab-bar">
            <button class="tab-btn" :class="{ active: !showProjected }" @click="showProjected = false">Classement actuel</button>
            <button class="tab-btn" :class="{ active: showProjected }" @click="showProjected = true">Voir le classement projeté</button>
          </div>
          <p v-if="projectionActive" class="section-intro">
            Projection : chaque équipe garde sa moyenne actuelle de points par match sur ses matchs restants.
            « Places possibles » = fourchette encore mathématiquement atteignable (🔒 = position définitive).
          </p>
          <StandingsTable
            :forms="standingsForms"
            :rows="mainStandingsRows"
            :projected="projectionActive"
            :team-statuses="teamStatusMap"
            :ldc-slots="rankConfig?.resultsGroupSplit ? 0 : league.ldcSlots"
            :el-slots="rankConfig?.resultsGroupSplit ? 0 : league.elSlots"
            :ecl-slots="rankConfig?.resultsGroupSplit ? 0 : league.eclSlots"
            :relegation-slots="rankConfig?.resultsGroupSplit ? 0 : league.relegationSlots"
            :barrage-slots="rankConfig?.resultsGroupSplit ? 0 : league.barrageSlots"
            :rank-markers="mainRankMarkers"
            :locked-team-ids="mainLockedIds"
          />
          <ul v-if="rankConfig?.rankMarkers" class="standings-legend">
            <li v-for="(item, ii) in rankConfig.legend" :key="ii">{{ item }}</li>
          </ul>

          <template v-if="rankConfig?.resultsGroupSplit">
            <div v-for="(grp, gi) in realGroupStandings" :key="`grp-${gi}`" class="standings-group">
              <h2>{{ grp.label }}</h2>
              <StandingsTable
                :forms="standingsForms"
                :rows="grp.rows"
                :team-statuses="teamStatusMap"
                :show-base-legend="false"
                :ldc-slots="grp.slots.ldcSlots"
                :el-slots="grp.slots.elSlots"
                :ecl-slots="grp.slots.eclSlots"
                :barrage-slots="grp.slots.barrageSlots"
                :relegation-slots="grp.slots.relegationSlots"
                :rank-markers="grp.slots.rankMarkers"
                :locked-team-ids="groupLockedIds[gi]"
              />
            </div>
          </template>
        </template>

        <div v-if="hasPlayoffs" class="standings-group">
          <h2>Barrages</h2>
          <CupBracket :competition-id="league.id" playoff />
        </div>

        <ClosurePanel
          :competition="league"
          :proposed-rows="closureProposal"
          :next-season-exists="seasons.includes(league.season + 1)"
          :has-cup="cup != null"
          @changed="load"
          @next-season="c => selectSeason(c.season)"
        />

        <details class="add-form">
          <summary>Configurer les places qualificatives et statuts</summary>
          <p v-if="settingsError" class="error-text">{{ settingsError }}</p>

          <form class="inline" @submit.prevent="saveSlots">
            <label>Places LDC
              <input v-model.number="slots.ldcSlots" class="score-input" type="number" min="0" />
            </label>
            <label>Places Europa League
              <input v-model.number="slots.elSlots" class="score-input" type="number" min="0" />
            </label>
            <label>Places Conference League
              <input v-model.number="slots.eclSlots" class="score-input" type="number" min="0" />
            </label>
            <label>Places barrage de maintien
              <input v-model.number="slots.barrageSlots" class="score-input" type="number" min="0" />
            </label>
            <label>Places de relégation
              <input v-model.number="slots.relegationSlots" class="score-input" type="number" min="0" />
            </label>
            <label>Nombre de journées
              <input v-model.number="slots.totalRounds" class="score-input" type="number" min="1" />
            </label>
            <button type="submit">Enregistrer</button>
          </form>

          <p v-if="rankConfig?.resultsGroupSplit" class="section-intro">
            Groupe de 2e phase : déduit automatiquement des matchs de 2e phase (à défaut, du classement de la
            saison régulière). Si une équipe est dans le mauvais groupe, choisis le bon ci-dessous : la
            répartition de toutes les équipes est alors figée à la main.
            <button v-if="hasManualGroups" type="button" :disabled="savingGroups" @click="resetGroups">
              Revenir à la répartition automatique
            </button>
          </p>
          <p v-else class="section-intro">
            Groupe de 2e phase (ex: "Championnat" / "Relégation") : laisse vide tant que la compétition
            n'est pas scindée en plusieurs mini-championnats. Une fois renseigné pour au moins une équipe,
            le classement se sépare automatiquement par groupe.
          </p>

          <table>
            <thead>
              <tr>
                <th>Équipe</th>
                <th>Statuts</th>
                <th>Groupe (2e phase)</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in standings" :key="row.teamId">
                <td>{{ row.teamName }}</td>
                <td>
                  <StatusDropdown
                    :model-value="statusEdits[row.teamId]"
                    @update:model-value="v => saveStatus(row.teamId, v)"
                  />
                </td>
                <td v-if="rankConfig?.resultsGroupSplit">
                  <select
                    :value="groupOfTeam.get(row.teamId) ?? ''"
                    aria-label="Groupe"
                    class="group-input"
                    :disabled="savingGroups"
                    @change="e => moveToGroup(row.teamId, Number(e.target.value))"
                  >
                    <option v-for="(label, li) in groupLabels" :key="li" :value="li">{{ label }}</option>
                  </select>
                </td>
                <td v-else>
                  <input
                    v-model="statusEdits[row.teamId].groupName" aria-label="Groupe"
                    class="group-input"
                    placeholder="ex: Championnat"
                    @change="saveStatus(row.teamId, statusEdits[row.teamId])"
                  />
                </td>
              </tr>
            </tbody>
          </table>
        </details>

        <details class="add-form">
          <summary>Clubs du championnat (supprimer un club créé par erreur)</summary>
          <p class="section-intro">
            Seul un club qui n'est utilisé nulle part (aucun match, toutes compétitions confondues, ni
            statut, classement UEFA ou palmarès) peut être supprimé. Un doublon d'un club existant se
            fusionne plutôt depuis l'onglet Équipes.
          </p>
          <table>
            <thead>
              <tr>
                <th>Club</th>
                <th>Matchs dans ce championnat</th>
                <th>Suppression</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="team in countryTeams" :key="team.id">
                <td>{{ team.name }}</td>
                <td>{{ leagueMatchCount.get(team.id) ?? 0 }}</td>
                <td>
                  <button
                    type="button"
                    class="delete-btn"
                    :disabled="leagueMatchCount.has(team.id)"
                    :title="leagueMatchCount.has(team.id) ? 'Utilisé dans des matchs de ce championnat' : 'Supprimer ce club'"
                    :aria-label="`Supprimer ${team.name}`"
                    @click="deleteTeam(team)"
                  >🗑</button>
                </td>
              </tr>
            </tbody>
          </table>
          <p v-if="teamError" class="error-text">{{ teamError }}</p>
        </details>
      </template>
      <p v-else class="empty-state">Le classement n'a de sens que pour un championnat.</p>
    </template>
  </template>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { apiErrorMessage } from '../utils/apiError'
import { useRoute, useRouter } from 'vue-router'
import api from '../services/api'
import FlagIcon from '../components/FlagIcon.vue'
import LoadStatus from '../components/LoadStatus.vue'
import { useLoader } from '../composables/useLoader'
import { useTeamForms } from '../composables/useTeamForms.js'
import StandingsTable from '../components/StandingsTable.vue'
import CompetitionMatches from '../components/CompetitionMatches.vue'
import UpcomingMatches from '../components/UpcomingMatches.vue'
import ResultsGrid from '../components/ResultsGrid.vue'
import CupBracket from '../components/CupBracket.vue'
import StatusDropdown from '../components/StatusDropdown.vue'
import ClosurePanel from '../components/ClosurePanel.vue'
import { groupAssignment, groupRankMarkers, twoPoolSplit, withManualGroups } from '../utils/groupSplit.js'
import { compareByRoundThenDate, roundNumber } from '../utils/rounds.js'
import { lockedTeamIds, remainingByTeam } from '../utils/lockedRanks.js'
import { isPlayoffMatch } from '../utils/playoffRounds.js'
import { isDecided } from '../utils/matchEdit.js'
import { proposedRanking } from '../utils/closure.js'
import { countryCompetitions, countrySeasons } from '../utils/seasons.js'

const props = defineProps({
  country: { type: String, required: true }
})

const league = ref(null)
const cup = ref(null)
const standings = ref([])
const teamStatusMap = ref({})
// Colonne Forme du classement, sauf championnat cloture (cf. StandingsTable).
const { forms, loadForms } = useTeamForms()
const standingsForms = computed(() => (league.value?.closedAt ? null : forms.value))
const { loading, error: loadError, loaded, run } = useLoader('Impossible de charger les compétitions de ce pays.')
// Echec d'enregistrement des places / statuts / groupes, et du classement projete.
const settingsError = ref('')
const projectedError = ref('')
// Onglet ouvert directement depuis un lien (?onglet=coupe, ex: calendrier), Classement sinon.
const TABS = ['classement', 'championnat', 'avenir', 'resultats', 'coupe']
const route = useRoute()
const initialTab = () => (TABS.includes(route.query.onglet) ? route.query.onglet : 'classement')
const activeTab = ref(initialTab())
watch(() => route.query.onglet, () => { activeTab.value = initialTab() })
const avenirSubTab = ref('championnat')
const showProjected = ref(false)
const projectedStandings = ref([])
const slots = reactive({ ldcSlots: 0, elSlots: 0, eclSlots: 0, relegationSlots: 0, barrageSlots: 0, totalRounds: null })
const statusEdits = reactive({})

// Saisons du pays (saison suivante preparee, cf. NextSeasonPanel), la plus recente par defaut ou
// celle de l'URL (?saison=2027).
const seasons = ref([])
const season = computed(() => league.value?.season ?? cup.value?.season ?? '')
const router = useRouter()

function selectSeason(s) {
  router.replace({ query: { ...route.query, saison: s } })
}

// Particularites de format propres a un championnat precis, qui ne se deduisent pas des
// places qualificatives/barrage/relegation generiques (ex: mini-championnat final entre
// les 4 meilleures equipes de l'Albanie, unique a ce championnat).
// Meme icone et meme info-bulle pour une plage de rangs consecutifs (ex: places 1 a 6).
function rankRange(from, to, icon, tooltip) {
  return Array.from({ length: to - from + 1 }, (_, i) => ({ rank: from + i, icon, tooltip }))
}

// Scission la plus courante apres la saison reguliere : 12 equipes, groupe du haut (1-6) et
// groupe du bas (7-12).
const TOP_BOTTOM_6_MARKERS = [
  ...rankRange(1, 6, '🅰️', 'Groupe du haut (places 1 à 6)'),
  ...rankRange(7, 12, '🅱️', 'Groupe du bas (places 7 à 12)')
]
const TOP_BOTTOM_LEGEND = ['🅰️ Groupe du haut', '🅱️ Groupe du bas']
const TOP_BOTTOM_LABELS = ['Groupe du haut', 'Groupe du bas']

// 14 equipes puis 3 mini-championnats : titre (1-4), Conference League (5-8), maintien (9-14).
const MINI_LEAGUES_4_4_6 = {
  rankMarkers: [
    ...rankRange(1, 4, '🥇', 'Mini-championnat du futur champion (places 1 à 4)'),
    ...rankRange(5, 8, '🥈', 'Mini-championnat Conference League (places 5 à 8)'),
    ...rankRange(9, 14, '🔻', 'Championnat de relégation (places 9 à 14)')
  ],
  legend: ['🥇 Mini-championnat du futur champion', '🥈 Mini-championnat Conference League', '🔻 Championnat de relégation'],
  labels: ['Mini-championnat du futur champion', 'Mini-championnat Conference League', 'Championnat de relégation']
}

const LEAGUE_RANK_CONFIG = {
  ALBANIE: {
    rankMarkers: [
      ...rankRange(1, 4, '🏅', 'Qualifié pour le mini-championnat (top 4)')
    ],
    legend: ['🏅 Qualifié pour le mini-championnat (top 4)']
  },
  AUTRICHE: {
    // Apres les 22 journees (aller-retour x2), le championnat se scinde en 2 groupes de 6 :
    // Meistergruppe (haut de tableau, 1-6) et Qualifikationsgruppe (bas de tableau, 7-12),
    // qui rejouent un tour l'un entre eux. Le grand classement ne sert qu'a repartir les
    // groupes (icones 🅰️/🅱️) : LDC/EL/ECL, barrage et relegation se jouent au classement
    // FINAL de chaque mini-championnat, donc ces icones sont portees par les tableaux de
    // groupe (groupSlots), pas par le grand classement.
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Meistergruppe (groupe du haut, places 1 à 6)'),
      ...rankRange(7, 12, '🅱️', 'Qualifikationsgruppe (groupe du bas, places 7 à 12)')
    ],
    legend: ['🅰️ Meistergruppe (groupe du haut)', '🅱️ Qualifikationsgruppe (groupe du bas)'],
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: ['Meistergruppe', 'Qualifikationsgruppe'],
      groupSlots: [
        // Meistergruppe : 1er champion (LDC), 2e LDC, 3e EL, 4e ECL, 5e barrage Conference
        // (rang isole, non contigu -> rankMarker dedie plutot que barrageSlots generique).
        {
          ldcSlots: 2, elSlots: 1, eclSlots: 1, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: [{ rank: 5, icon: '🎟️', tooltip: 'Barrage pour une place en Conference League' }]
        },
        // Qualifikationsgruppe : 1er (=7e general) et 2e (=8e general) en barrage
        // Conference, dernier (=12e general) relegue.
        {
          ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 1,
          rankMarkers: [
            ...rankRange(1, 2, '🎟️', 'Barrage pour une place en Conference League')
          ]
        }
      ]
    }
  },
  BULGARIE: {
    // Apres la saison reguliere (14 equipes), 3 mini-championnats : top 4 pour le titre,
    // 5e-8e pour une place Conference League, 9e-14e pour le maintien. Le grand classement
    // ne sert qu'a repartir les groupes (icones 🥇/🥈/🔻) : champion/Conference/barrage/
    // relegation se jouent au classement FINAL de chaque mini-championnat (groupSlots).
    rankMarkers: MINI_LEAGUES_4_4_6.rankMarkers,
    legend: MINI_LEAGUES_4_4_6.legend,
    resultsGroupSplit: {
      sizes: [4, 4, 6],
      labels: MINI_LEAGUES_4_4_6.labels,
      groupSlots: [
        // Top 4 : 1er champion (LDC), 2e-3e Conference.
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // 5e-8e : le 1er de ce mini-championnat (=5e general) prend la place Conference.
        {
          ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: [{ rank: 1, icon: '🌍', tooltip: 'Qualifié Conference League' }]
        },
        // 9e-14e : avant-dernier en barrage, dernier relegue.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 1, relegationSlots: 1, rankMarkers: null }
      ]
    }
  },
  CHYPRE: {
    // Meme principe qu'Autriche/Bulgarie, mais groupes asymetriques : Championship group
    // (6 premiers) pour le titre et l'Europe, play-out group (8 derniers) pour le maintien.
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Championship group (6 premiers)'),
      ...rankRange(7, 14, '🅱️', 'Play-out group (8 derniers)')
    ],
    legend: ['🅰️ Championship group (haut de tableau)', '🅱️ Play-out group (bas de tableau)'],
    resultsGroupSplit: {
      sizes: [6, 8],
      labels: ['Championship group', 'Play-out group'],
      groupSlots: [
        // Championship group : 1er champion (LDC), 2e-3e Conference.
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // Play-out group (8 equipes) : 3 derniers relegues.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 3, rankMarkers: null }
      ]
    }
  },
  DANEMARK: {
    // Format a 2 groupes de 6 (comme l'Autriche). Particularite : pas de barrage generique
    // (bas de tableau) - le seul barrage europeen oppose le 3e du groupe du haut au 7e
    // general (= 1er du groupe du bas), d'ou un rankMarker dedie de chaque cote plutot que
    // barrageSlots. Le 3e du haut n'est PAS qualifie automatiquement : il doit gagner ce
    // barrage, d'ou eclSlots=0 sur ce groupe.
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: TOP_BOTTOM_LABELS,
      groupSlots: [
        // Groupe du haut : 1er champion (LDC), 2e Europa League, 3e en barrage europeen
        // (pas de qualification directe).
        {
          ldcSlots: 1, elSlots: 1, eclSlots: 0, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: [{ rank: 3, icon: '🎟️', tooltip: 'Barrage Conference League face au 7e (1er du groupe du bas)' }]
        },
        // Groupe du bas : 1er (=7e general) en barrage europeen face au 3e du haut,
        // 5e et 6e (=11e/12e general) relegues.
        {
          ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 2,
          rankMarkers: [{ rank: 1, icon: '🎟️', tooltip: 'Barrage Conference League face au 3e du groupe du haut' }]
        }
      ]
    }
  },
  ECOSSE: {
    // Les 12 equipes se rencontrent 3 fois avant la scission (regularSeasonCycles: 2, car
    // le decompte par paire ordonnee ne produit que 2 "cycles" reels malgre les 3 vraies
    // confrontations - la 3e rencontre alterne le sens aller/retour). Puis top 6 / bottom 6
    // (comme l'Autriche), reprenant les places qualificatives/barrage/relegation deja en
    // place, simplement reparties par groupe au lieu du grand classement.
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      regularSeasonCycles: 2,
      labels: TOP_BOTTOM_LABELS,
      groupSlots: [
        // Groupe du haut : 1er et 2e LDC, 3e EL, 4e ECL.
        { ldcSlots: 2, elSlots: 1, eclSlots: 1, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // Groupe du bas : avant-dernier (5e) en barrage, dernier (6e) relegue.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 1, relegationSlots: 1, rankMarkers: null }
      ]
    }
  },
  FINLANDE: {
    // Meme format que l'Autriche : top 6 / bottom 6 a l'issue de la saison reguliere (un
    // seul tour aller-retour, regularSeasonCycles par defaut = 1), classement fige a ce
    // moment-la (rankMarkers ci-dessous, calcules sur frozenStandings). Chaque mini-
    // championnat repart ensuite des points deja acquis en phase 1 et y ajoute les matchs
    // de phase 2 entre membres du meme groupe (realGroupStandings, cumulatif comme le
    // classement general standard) : champion/conference pour le groupe du haut, barrage/
    // relegation pour le groupe du bas.
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: TOP_BOTTOM_LABELS,
      groupSlots: [
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 1, relegationSlots: 1, rankMarkers: null }
      ]
    }
  },
  GIBRALTAR: {
    // Particularite : pas de relegation ni de barrage. A l'issue de la saison reguliere
    // (double aller-retour entre les 11 equipes), seuls les 6 premiers continuent dans un
    // unique mini-championnat (pas de groupe du bas, contrairement a l'Autriche/la
    // Finlande) : LDC/EL/ECL s'y jouent, les 5 derniers du classement fige n'ont plus de
    // matchs a jouer.
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Qualifié pour le mini-championnat (top 6)')
    ],
    legend: ['🅰️ Qualifié pour le mini-championnat (top 6)'],
    resultsGroupSplit: {
      sizes: [6],
      labels: ['Mini-championnat (top 6)'],
      groupSlots: [
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null }
      ]
    }
  },
  GRECE: {
    // Apres la saison reguliere (14 equipes), 3 mini-championnats comme en Bulgarie : top 4
    // pour le titre/l'Europe, 5e-8e pour une place Conference, 9e-14e pour le maintien (pas
    // de barrage).
    rankMarkers: MINI_LEAGUES_4_4_6.rankMarkers,
    legend: MINI_LEAGUES_4_4_6.legend,
    resultsGroupSplit: {
      sizes: [4, 4, 6],
      labels: MINI_LEAGUES_4_4_6.labels,
      groupSlots: [
        // Top 4 : 1er champion (LDC), 2e LDC, 3e Europa, 4e Conference.
        { ldcSlots: 2, elSlots: 1, eclSlots: 1, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // 5e-8e : le 1er de ce mini-championnat (=5e general) prend aussi la place Conference.
        {
          ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: [{ rank: 1, icon: '🌍', tooltip: 'Qualifié Conference League' }]
        },
        // 9e-14e : les 2 derniers (13e et 14e) relegues, pas de barrage.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 2, rankMarkers: null }
      ]
    }
  },
  'IRLANDE NORD': {
    // Apres un triple aller-retour entre les 12 equipes (regularSeasonCycles: 2, car la
    // repartition domicile/exterieur asymetrique du triple tour fait apparaitre 2 cycles
    // d'occurrence de paire ordonnee, pas 3), le championnat se scinde en top 6 / bottom 6.
    // Le "Barrage Europe" (4e-5e-6e-7e, deja present en base sous forme de playoff en
    // cascade 6e-7e puis 5e puis 4e) est une place europeenne supplementaire, distincte du
    // barrage de maintien (11e) - icone dediee pour ne pas les confondre.
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: TOP_BOTTOM_LABELS,
      regularSeasonCycles: 2,
      groupSlots: [
        // Groupe du haut : 1er champion (LDC), 2e-3e Conference, 4e-5e-6e barrage europeen.
        {
          ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: [
            ...rankRange(4, 6, '🌐', 'Barrage pour une place européenne (Conference League)')
          ]
        },
        // Groupe du bas : le 1er (=7e general) complete le barrage europeen, avant-dernier
        // (11e) en barrage de maintien, dernier (12e) relegue.
        {
          ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 1, relegationSlots: 1,
          rankMarkers: [{ rank: 1, icon: '🌐', tooltip: 'Barrage pour une place européenne (Conference League)' }]
        }
      ]
    }
  },
  ISLANDE: {
    // Apres la saison reguliere (12 equipes, un aller-retour), split top 6 / bottom 6 comme
    // en Autriche/Finlande.
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: TOP_BOTTOM_LABELS,
      groupSlots: [
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 2, rankMarkers: null }
      ]
    }
  },
  ISRAEL: {
    // Apres la saison reguliere (14 equipes, un aller-retour), split top 6 / bottom 8.
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Groupe du haut (places 1 à 6)'),
      ...rankRange(7, 14, '🅱️', 'Groupe du bas (places 7 à 14)')
    ],
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 8],
      labels: TOP_BOTTOM_LABELS,
      groupSlots: [
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 2, rankMarkers: null }
      ]
    }
  },
  MALTE: {
    // Format unique (pas de resultsGroupSplit ici, incompatible - voir plus bas) : 2
    // "championnats" successifs dans la MEME saison, avec les MEMES 12 equipes, qui
    // rejouent chacun exactement la meme mecanique : saison reguliere (11 journees, aller
    // simple) puis scission en 2 mini-championnats de 6 (aller simple chacun) - Groupe
    // Championnat (haut, icone 🅰️) et Groupe Maintien (bas, icone 🅱️). A l'issue des 2
    // championnats : playoffs (demi-finales aller simple entre les 2 premiers de chaque
    // Groupe Championnat, 3e place entre les perdants, finale entre les gagnants) + barrage
    // de relegation entre le DERNIER de chaque Groupe Maintien (= 12e general de chaque
    // championnat ; les 10e/11e generaux n'ont ni icone ni consequence particuliere, le
    // barrage ne concerne que le tout dernier de chaque championnat). Pas de classement
    // general unique : ce sont 2 tournois distincts, sommer leurs points n'aurait pas de
    // sens.
    // resultsGroupSplit (detection par cycle = Nieme confrontation d'une paire d'equipes)
    // est incompatible : le Championnat 2 refait s'affronter TOUTES les paires depuis le
    // debut, ce qui decale le numero de cycle differemment pour les paires qui restent
    // groupees et celles qui changent de groupe. Le rendu (voir malteBlocks/template) se
    // base donc sur des PLAGES DE JOURNEES fixes plutot que sur les cycles :
    //   Championnat 1 saison reguliere = J1-J11 (deja importe), poules = J12-J16
    //   Championnat 2 saison reguliere = J17-J27, poules = J28-J32
    //   playoffs = round_label 'DEMI-FINALE' / '3E PLACE' / 'FINALE'
    //   barrage = round_label 'BARRAGE' (tab "A venir > Barrage", deja generique)
    legend: [
      '🅰️ Groupe Championnat (haut de tableau, places 1 à 6)',
      '🅱️ Groupe Maintien (bas de tableau, places 7 à 12)',
      '🎟️ Qualifié pour les playoffs (2 premiers du Groupe Championnat)',
      '⚔️ Barragiste (dernier du Groupe Maintien, barrage de relégation contre l\'autre championnat)'
    ]
  },
  MOLDAVIE: {
    // 8 equipes, saison reguliere en triple confrontation (21 journees - chaque paire se
    // rencontre 3 fois, 3 cycles au sens allCycles). A l'issue : format asymetrique façon
    // Gibraltar (un seul groupe qualificatif, PAS de groupe du bas) - seuls les 6 premiers
    // continuent dans un mini-championnat aller-retour (titre + Europe), les 2 derniers
    // (7e-8e) partent en barrage de promotion-relegation contre la Division 2 (pas de
    // bracket a afficher ici, juste l'icone sur le classement fige).
    rankMarkers: [
      ...rankRange(7, 8, '⚔️', 'Barragiste (barrage promotion-relégation)')
    ],
    legend: ['⚔️ Barragiste (barrage promotion-relégation)'],
    resultsGroupSplit: {
      sizes: [6],
      labels: ['Mini-championnat (top 6)'],
      regularSeasonCycles: 3,
      groupSlots: [
        {
          ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: null
        }
      ]
    }
  },
  'PAYS-BAS': {
    // Classement plat (pas de resultsGroupSplit). Barrage Europe (5e-8e, cf. V90) : place
    // Conference supplementaire, distincte de l'Europa League directe (4e) - pas d'icone
    // generique pour ce cas (eclSlots reste a 0), rankMarker dedie ici. Barrage
    // promotion-relegation (16e contre le vainqueur d'un bracket a 6 equipes de Division 2,
    // cf. V90) deja couvert par barrageSlots (generique).
    rankMarkers: [
      ...rankRange(5, 8, '🌐', 'Barrage pour une place européenne (Conference League)')
    ],
    legend: ['🌐 Barrage pour une place européenne (Conference League)']
  },
  ROUMANIE: {
    // 16 equipes, 2 phases aller-retour (30 journees, regularSeasonCycles: 2) puis scission
    // asymetrique : top 6 dans un mini-championnat (titre + Europe), 10 derniers dans un
    // 2e mini-championnat (maintien). Barrage europeen (7e-8e puis le vainqueur contre le
    // 4e, comme en Irlande du Nord) : place europeenne supplementaire pour le 1er du mini-
    // championnat du bas (=7e general), gardee ici en marqueur pre-scission (frozen
    // standings) en plus du marqueur du groupe.
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Mini-championnat du haut (places 1 à 6)'),
      { rank: 7, icon: '🅱️', tooltip: 'Mini-championnat du bas (places 7 à 16)' },
      { rank: 7, icon: '🌐', tooltip: 'Barrage pour une place européenne (Conference League)' },
      { rank: 8, icon: '🅱️', tooltip: 'Mini-championnat du bas (places 7 à 16)' },
      { rank: 8, icon: '🌐', tooltip: 'Barrage pour une place européenne (Conference League)' },
      ...rankRange(9, 16, '🅱️', 'Mini-championnat du bas (places 7 à 16)')
    ],
    legend: [
      '🅰️ Mini-championnat du haut (places 1 à 6)',
      '🅱️ Mini-championnat du bas (places 7 à 16)',
      '🌐 Barrage pour une place européenne (Conference League)'
    ],
    resultsGroupSplit: {
      sizes: [6, 10],
      labels: ['Mini-championnat (top 6)', 'Mini-championnat (10 derniers)'],
      regularSeasonCycles: 2,
      groupSlots: [
        // 1er champion, 2e-3e Conference League.
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // 1er de ce groupe (=7e general) Conference League (barrage europeen ci-dessus),
        // 7e-8e de ce groupe (=13e-14e general) barragistes, 9e-10e (=15e-16e) relegues.
        { ldcSlots: 0, elSlots: 0, eclSlots: 1, barrageSlots: 2, relegationSlots: 2, rankMarkers: null }
      ]
    }
  },
  SERBIE: {
    // 14 equipes, 2 phases aller-retour (26 journees, regularSeasonCycles: 2) puis scission
    // top 6 / 8 derniers.
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Mini-championnat du haut (places 1 à 6)'),
      ...rankRange(7, 14, '🅱️', 'Mini-championnat du bas (places 7 à 14)')
    ],
    legend: [
      '🅰️ Mini-championnat du haut (places 1 à 6)',
      '🅱️ Mini-championnat du bas (places 7 à 14)'
    ],
    resultsGroupSplit: {
      sizes: [6, 8],
      labels: ['Mini-championnat (top 6)', 'Mini-championnat (8 derniers)'],
      regularSeasonCycles: 2,
      groupSlots: [
        // 1er champion, 2e Europa League, 3e-4e Conference League.
        { ldcSlots: 1, elSlots: 1, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // 7e-8e de ce groupe (=13e-14e general) relegues, pas de barrage.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 2, rankMarkers: null }
      ]
    }
  },
  SLOVAQUIE: {
    // 12 equipes, 2 phases aller-retour (22 journees, regularSeasonCycles: 2) puis scission
    // top 6 / bottom 6 (comme l'Autriche/l'Islande).
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: TOP_BOTTOM_LABELS,
      regularSeasonCycles: 2,
      groupSlots: [
        // 1er champion, 2e-3e Conference League.
        { ldcSlots: 1, elSlots: 0, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // 5e de ce groupe (=11e general) barragiste, 6e (=12e general) relegue.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 1, relegationSlots: 1, rankMarkers: null }
      ]
    }
  },
  SUISSE: {
    // 12 equipes, 2 phases aller-retour AVEC TOUTES LES EQUIPES (regularSeasonCycles: 2,
    // comme la Slovaquie) puis une 3e phase : scission top 6 / bottom 6.
    rankMarkers: TOP_BOTTOM_6_MARKERS,
    legend: TOP_BOTTOM_LEGEND,
    resultsGroupSplit: {
      sizes: [6, 6],
      labels: TOP_BOTTOM_LABELS,
      regularSeasonCycles: 2,
      groupSlots: [
        // 1er champion, 2e Europa League, 3e-4e Conference League.
        { ldcSlots: 1, elSlots: 1, eclSlots: 2, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // 5e de ce groupe (=11e general) barragiste, 6e (=12e general) relegue.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 1, relegationSlots: 1, rankMarkers: null }
      ]
    }
  },
  'SAN MARIN': {
    // Championnat sans classement continental direct au-dela du champion : l'unique place
    // europeenne restante se joue dans un tournoi a elimination directe entre le 2e et le
    // 11e (eclSlots remis a 0, ce n'est pas une attribution par rang). Les mieux classes
    // (2e-7e) demarrent directement en quarts, les moins bien classes (8e-11e) doivent
    // passer par un tour preliminaire (huitiemes) avant de les rejoindre.
    rankMarkers: [
      ...rankRange(2, 7, '🔶', 'Qualifié pour les quarts de finale (tournoi Europe)'),
      ...rankRange(8, 11, '🔹', 'Qualifié pour les huitièmes de finale (tournoi Europe)')
    ],
    legend: [
      '🔶 Qualifié pour les quarts de finale (tournoi Europe)',
      '🔹 Qualifié pour les huitièmes de finale (tournoi Europe)'
    ]
  },
  TCHEQUIE: {
    // 2 phases (30 journees aller-retour x2, regularSeasonCycles: 2) puis scission en 3
    // groupes : haut (1-6, mini-championnat aller-retour), milieu (7-10, PAS un mini-
    // championnat - ce sont les 4 barragistes europeens deja inscrits au calendrier des
    // barrages sous forme de playoff cascade : demies 7e-10e et 8e-9e, puis finale entre les
    // 2 vainqueurs pour une place de Conference League - cf. V16__pending_draw_matches.sql),
    // bas (11-16, mini-championnat aller-retour, 16e relegue direct, 14e-15e barragistes de
    // maintien aller-retour contre la Division 2).
    rankMarkers: [
      ...rankRange(1, 6, '🅰️', 'Mini-championnat du haut (places 1 à 6)'),
      ...rankRange(7, 10, '🅱️', 'Groupe barrage européen (places 7 à 10)'),
      ...rankRange(11, 16, '🅲️', 'Mini-championnat du bas (places 11 à 16)')
    ],
    legend: [
      '🅰️ Mini-championnat du haut (places 1 à 6)',
      '🅱️ Groupe barrage européen (places 7 à 10)',
      '🅲️ Mini-championnat du bas (places 11 à 16)'
    ],
    resultsGroupSplit: {
      sizes: [6, 4, 6],
      labels: ['Mini-championnat (top 6)', 'Barrage européen (7e à 10e)', 'Mini-championnat (6 derniers)'],
      regularSeasonCycles: 2,
      groupSlots: [
        // 1er champion + LDC, 2e LDC, 3e Europa League, 4e Conference League.
        { ldcSlots: 2, elSlots: 1, eclSlots: 1, barrageSlots: 0, relegationSlots: 0, rankMarkers: null },
        // Pas de mini-championnat ici : playoff cascade deja au calendrier (demies puis
        // finale), classement du groupe garde a titre indicatif, la vraie qualification se
        // joue sur les confrontations directes, pas sur ce classement.
        {
          ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 0,
          rankMarkers: [
            { rank: 1, icon: '🌐', tooltip: 'Barrage européen : demi-finale contre le 10e (place de Conference League en jeu)' },
            { rank: 2, icon: '🌐', tooltip: 'Barrage européen : demi-finale contre le 9e (place de Conference League en jeu)' },
            { rank: 3, icon: '🌐', tooltip: 'Barrage européen : demi-finale contre le 8e (place de Conference League en jeu)' },
            { rank: 4, icon: '🌐', tooltip: 'Barrage européen : demi-finale contre le 7e (place de Conference League en jeu)' }
          ]
        },
        // 4e-5e de ce groupe (=14e-15e general) barragistes de maintien, 6e (=16e general) relegue.
        { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 2, relegationSlots: 1, rankMarkers: null }
      ]
    }
  }
}

const rankConfig = computed(() => league.value ? LEAGUE_RANK_CONFIG[league.value.code] ?? null : null)

// Matchs du championnat hors barrages (classes a part, cf. playoffRounds) : les barrages
// opposent parfois des clubs d'une autre division et ne comptent pas au classement.
const rawMatches = ref([])
const hasPlayoffs = ref(false)
// Saison preparee mais calendrier pas encore tire au sort : aucun match saisi.
const drawPending = ref(false)
// Clubs du pays (suppression d'un club cree par erreur) et nombre de matchs de chacun dans ce
// championnat, barrages compris : un club utilise ne peut pas etre supprime.
const countryTeams = ref([])
const leagueMatchCount = ref(new Map())
const teamError = ref('')

// Detecte les "cycles" de confrontations (1ere fois qu'une paire ordonnee d'equipes se
// rencontre = cycle 1, 2e fois = cycle 2...), exactement comme ResultsGrid.vue - sert ici a
// isoler les matchs de la saison reguliere (avant scission en mini-championnats) de ceux de
// la 2e phase (entre membres du meme groupe final).
const allCycles = computed(() => {
  const sorted = rawMatches.value.toSorted(compareByRoundThenDate)
  const seenCount = new Map()
  const byCycle = new Map()
  for (const m of sorted) {
    const key = `${m.team1Id}-${m.team2Id}`
    const n = (seenCount.get(key) ?? 0) + 1
    seenCount.set(key, n)
    if (!byCycle.has(n)) byCycle.set(n, [])
    byCycle.get(n).push(m)
  }
  return [...byCycle.entries()].sort((a, b) => a[0] - b[0]).map(([cycle, list]) => ({ cycle, list }))
})

const regularSeasonCycles = computed(() => rankConfig.value?.resultsGroupSplit?.regularSeasonCycles ?? 1)

function standingsFromMatches(matchList) {
  const byTeam = new Map()
  for (const m of matchList) {
    if (!isDecided(m)) continue
    if (!byTeam.has(m.team1Id)) byTeam.set(m.team1Id, { teamId: m.team1Id, teamName: m.team1Name, teamLogoPath: m.team1LogoPath, teamCountry: m.team1Country, played: 0, won: 0, drawn: 0, lost: 0, goalsFor: 0, goalsAgainst: 0 })
    if (!byTeam.has(m.team2Id)) byTeam.set(m.team2Id, { teamId: m.team2Id, teamName: m.team2Name, teamLogoPath: m.team2LogoPath, teamCountry: m.team2Country, played: 0, won: 0, drawn: 0, lost: 0, goalsFor: 0, goalsAgainst: 0 })
    const t1 = byTeam.get(m.team1Id), t2 = byTeam.get(m.team2Id)
    t1.played++; t2.played++
    t1.goalsFor += m.score1; t1.goalsAgainst += m.score2
    t2.goalsFor += m.score2; t2.goalsAgainst += m.score1
    if (m.score1 > m.score2) { t1.won++; t2.lost++ }
    else if (m.score1 === m.score2) { t1.drawn++; t2.drawn++ }
    else { t2.won++; t1.lost++ }
  }
  const rows = [...byTeam.values()].map(t => ({ ...t, goalDifference: t.goalsFor - t.goalsAgainst, points: t.won * 3 + t.drawn }))
  rows.sort((a, b) => b.points - a.points || b.goalDifference - a.goalDifference || b.goalsFor - a.goalsFor)
  return rows
}

// Classement fige a l'issue de la saison reguliere, avant la scission en mini-
// championnats : ne bouge plus une fois les mini-championnats lances (sert uniquement a
// repartir les groupes, cf. rankMarkers du pays). Contrairement au classement general
// standard (cumulatif sur toute la saison), il ne compte que les matchs de la/des cycle(s)
// reguliers.
const frozenStandings = computed(() => {
  if (!rankConfig.value?.resultsGroupSplit) return standings.value
  const regularMatches = allCycles.value.filter(c => c.cycle <= regularSeasonCycles.value).flatMap(c => c.list)
  return standingsFromMatches(regularMatches)
})

// Composition reelle des groupes, deduite des matchs de 2e phase deja joues (2 equipes qui
// se rencontrent en 2e phase appartiennent forcement au meme groupe) : le classement de
// phase 1 sert seulement de repli quand un groupe n'a encore aucun match saisi (composants
// connexes incomplets), pas de reference absolue - confirme sur la Finlande ou le decoupage
// reel (LAHTI en bas, VPS en haut) contredisait l'ordre du classement de phase 1.
function groupAssignmentFromMatches(sizes) {
  const phase2Matches = allCycles.value.filter(c => c.cycle > regularSeasonCycles.value).flatMap(c => c.list)
  return groupAssignment(phase2Matches, frozenStandings.value.map(r => r.teamId), sizes)
}

// Classements des mini-championnats : la composition de chaque groupe est reelle (voir
// groupAssignmentFromMatches), les points/stats affiches sont cumulatifs (saison reguliere +
// matchs de la 2e phase entre membres du groupe), donc identiques au classement general
// standard tant qu'aucun match de 2e phase n'a ete joue, et evoluent ensuite au fil des
// resultats - comme demande pour l'Autriche/la Finlande.
const groupLabels = computed(() => {
  const split = rankConfig.value?.resultsGroupSplit
  return split ? split.sizes.map((_, i) => split.labels?.[i] ?? `Groupe ${i + 1}`) : []
})

// Groupe de chaque equipe : deduit des matchs de 2e phase (a defaut, decoupage du classement de
// phase 1), puis corrige par le groupe choisi a la main dans l'IHM (cf. moveToGroup).
const groupOfTeam = computed(() => {
  const split = rankConfig.value?.resultsGroupSplit
  if (!split) return new Map()
  let auto = groupAssignmentFromMatches(split.sizes)
  if (!auto) {
    auto = new Map()
    let start = 0
    split.sizes.forEach((size, i) => {
      for (const row of frozenStandings.value.slice(start, start + size)) auto.set(row.teamId, i)
      start += size
    })
  }
  return withManualGroups(auto, teamStatusMap.value, groupLabels.value)
})

const hasManualGroups = computed(() =>
  Object.values(teamStatusMap.value).some(s => groupLabels.value.includes(s?.groupName)))

// Icones de groupe du classement de phase 1 : par rang, sauf repartition corrigee a la main
// (une equipe peut alors porter l'icone d'un groupe qui ne correspond pas a son rang).
const mainRankMarkers = computed(() => {
  const split = rankConfig.value?.resultsGroupSplit
  if (!split || !hasManualGroups.value || !rankConfig.value.rankMarkers) return rankConfig.value?.rankMarkers
  return groupRankMarkers(frozenStandings.value.map(r => r.teamId), groupOfTeam.value, split.sizes, rankConfig.value.rankMarkers)
})

const realGroupStandings = computed(() => {
  const split = rankConfig.value?.resultsGroupSplit
  if (!split) return []
  const { groupSlots } = split
  const defaultSlots = { ldcSlots: 0, elSlots: 0, eclSlots: 0, barrageSlots: 0, relegationSlots: 0, rankMarkers: null }
  const cumulativeByTeam = new Map(standings.value.map(r => [r.teamId, r]))
  const blocks = groupLabels.value.map((label, i) => ({ label, rows: [], slots: groupSlots?.[i] ?? defaultSlots }))

  for (const row of frozenStandings.value) {
    const gi = groupOfTeam.value.get(row.teamId)
    if (gi != null && blocks[gi]) blocks[gi].rows.push(cumulativeByTeam.get(row.teamId) ?? row)
  }

  for (const block of blocks) {
    block.rows.sort((a, b) => b.points - a.points || b.goalDifference - a.goalDifference || b.goalsFor - a.goalsFor)
  }
  return blocks
})

// Classement final propose a la cloture : mini-championnats dans l'ordre pour un championnat scinde.
const closureProposal = computed(() =>
  proposedRanking(standings.value, rankConfig.value?.resultsGroupSplit ? realGroupStandings.value : []))

// Malte (cf. commentaire LEAGUE_RANK_CONFIG.MALTE) : 2 championnats successifs, chacun
// identifie par une plage de journees fixe plutot que par cycle.
const MALTE_PHASES = [
  { label: 'Championnat 1', regularRange: [1, 11], poolRange: [12, 16] },
  { label: 'Championnat 2', regularRange: [17, 27], poolRange: [28, 32] }
]

function malteMatchesInRange(list, [lo, hi]) {
  return list.filter(m => { const n = roundNumber(m); return n != null && n >= lo && n <= hi })
}

// Composition reelle des 2 poules (Groupe Championnat / Groupe Maintien) d'une phase,
// deduite des matchs de poule deja joues (memes composantes connexes que
// groupAssignmentFromMatches) ; a defaut (poule pas encore commencee), repli sur le
// classement de la saison reguliere de CETTE phase (pas le classement general, qui n'a pas
// de sens ici vu que ce sont 2 tournois distincts).
function malteGroupSplit(regularMatches, poolMatches) {
  return twoPoolSplit(standingsFromMatches(regularMatches).map(r => r.teamId), poolMatches)
}

const MALTE_REGULAR_RANK_MARKERS = [
  ...rankRange(1, 6, '🅰️', 'Groupe Championnat (places 1 à 6)'),
  ...rankRange(7, 12, '🅱️', 'Groupe Maintien (places 7 à 12)')
]

const malteBlocks = computed(() => {
  if (league.value?.code !== 'MALTE') return []
  return MALTE_PHASES.map(phase => {
    const regularMatches = malteMatchesInRange(rawMatches.value, phase.regularRange)
    const poolMatches = malteMatchesInRange(rawMatches.value, phase.poolRange)
    const { top, bottom } = malteGroupSplit(regularMatches, poolMatches)
    const cumulative = [...regularMatches, ...poolMatches]
    const inGroup = ids => cumulative.filter(m => ids.includes(m.team1Id) && ids.includes(m.team2Id))
    const topLabel = `${phase.label} - Groupe Championnat`
    const bottomLabel = `${phase.label} - Groupe Maintien`
    return {
      label: phase.label,
      regularRange: phase.regularRange,
      poolRange: phase.poolRange,
      topIds: top,
      bottomIds: bottom,
      topLabel,
      bottomLabel,
      regular: {
        label: `${phase.label} - Saison régulière`,
        rows: standingsFromMatches(regularMatches),
        rankMarkers: MALTE_REGULAR_RANK_MARKERS
      },
      top: {
        label: topLabel,
        rows: standingsFromMatches(inGroup(top)),
        rankMarkers: [
          ...rankRange(1, 2, '🎟️', 'Qualifié pour les playoffs')
        ]
      },
      bottom: {
        label: bottomLabel,
        rows: standingsFromMatches(inGroup(bottom))
      }
    }
  })
})

// Meme decoupage que malteBlocks, mis en forme pour ResultsGrid (grilles matricielles de
// resultats plutot que classements) : evite de recalculer la composition des poules 2 fois.
const maltePhasesForGrid = computed(() =>
  malteBlocks.value.map(b => ({
    label: b.label,
    regularRange: b.regularRange,
    poolRange: b.poolRange,
    topIds: b.topIds,
    bottomIds: b.bottomIds,
    topLabel: b.topLabel,
    bottomLabel: b.bottomLabel
  }))
)

function load() {
  return run(fetchCountry)
}

async function fetchCountry() {
  // Contenu masque pendant le rechargement (changement de pays ou de saison), comme avant.
  loaded.value = false
  const competitions = await api.getCompetitions()
  seasons.value = countrySeasons(competitions, props.country)
  const requested = Number(route.query.saison)
  const selected = countryCompetitions(competitions, props.country, seasons.value.includes(requested) ? requested : null)
  league.value = selected.league
  cup.value = selected.cup

  if (activeTab.value === 'classement' && !league.value && cup.value) activeTab.value = 'coupe'

  if (league.value) {
    slots.ldcSlots = league.value.ldcSlots
    slots.elSlots = league.value.elSlots
    slots.eclSlots = league.value.eclSlots
    slots.relegationSlots = league.value.relegationSlots
    slots.barrageSlots = league.value.barrageSlots
    slots.totalRounds = league.value.totalRounds

    // Matchs bruts : 2e phase reconstruite cote client (resultsGroupSplit, Malte) et matchs
    // restants des places definitives (mainLockedIds).
    const [standingsList, statuses, matchList, teamList] = await Promise.all([
      api.getStandings(league.value.id),
      api.getTeamStatuses(league.value.id),
      api.getMatchesByCompetition(league.value.id),
      api.getTeams({ competitionId: league.value.id })
    ])
    countryTeams.value = teamList
    const counts = new Map()
    for (const m of matchList) {
      for (const id of [m.team1Id, m.team2Id]) counts.set(id, (counts.get(id) ?? 0) + 1)
    }
    leagueMatchCount.value = counts
    standings.value = standingsList
    void loadForms(league.value.closedAt ? [] : standingsList.map(r => r.teamId))
    rawMatches.value = matchList.filter(m => !isPlayoffMatch(m))
    hasPlayoffs.value = matchList.some(isPlayoffMatch)
    drawPending.value = matchList.length === 0

    const map = {}
    for (const s of statuses) map[s.teamId] = s
    teamStatusMap.value = map

    for (const key of Object.keys(statusEdits)) delete statusEdits[key]
    for (const row of standingsList) {
      const existing = map[row.teamId]
      statusEdits[row.teamId] = {
        defendingChampion: existing?.defendingChampion ?? false,
        promoted: existing?.promoted ?? false,
        previousCupWinner: existing?.previousCupWinner ?? false,
        previousEuropeCompetition: existing?.previousEuropeCompetition ?? null,
        groupName: existing?.groupName ?? ''
      }
    }
  } else {
    standings.value = []
    teamStatusMap.value = {}
    rawMatches.value = []
    hasPlayoffs.value = false
    drawPending.value = false
    countryTeams.value = []
    leagueMatchCount.value = new Map()
  }
  await loadProjected()
}

// Le classement projete n'existe que pour un classement calcule cote backend (pas pour les
// championnats dont la 2e phase est reconstruite cote client, cf. resultsGroupSplit).
const projectionActive = computed(() => showProjected.value && !rankConfig.value?.resultsGroupSplit)

const mainStandingsRows = computed(() => {
  if (rankConfig.value?.resultsGroupSplit) return frozenStandings.value
  return showProjected.value ? projectedStandings.value : standings.value
})

const regularSeasonMatches = computed(() =>
  allCycles.value.filter(c => c.cycle <= regularSeasonCycles.value).flatMap(c => c.list))
const secondPhaseMatches = computed(() =>
  allCycles.value.filter(c => c.cycle > regularSeasonCycles.value).flatMap(c => c.list))

// Places definitives du classement principal (le classement projete a sa propre colonne). Pour un
// championnat scinde, c'est le classement fige de la saison reguliere : seuls ses matchs comptent,
// plus les journees pas encore saisies tant que la 2e phase n'a pas commence.
const mainLockedIds = computed(() => {
  if (!league.value || projectionActive.value) return null
  if (!rankConfig.value?.resultsGroupSplit) {
    return lockedTeamIds(standings.value, remainingByTeam(rawMatches.value, standings.value.map(r => r.teamId), league.value.totalRounds))
  }
  const rows = frozenStandings.value
  const missingRounds = secondPhaseMatches.value.length ? 0 : league.value.totalRounds
  return lockedTeamIds(rows, remainingByTeam(regularSeasonMatches.value, rows.map(r => r.teamId), missingRounds))
})

// Mini-championnats : tant qu'aucun match de 2e phase d'une equipe n'est saisi, ses matchs
// restants sont inconnus (aucune place definitive dans son groupe).
const groupLockedIds = computed(() => realGroupStandings.value.map(grp => {
  const ids = grp.rows.map(r => r.teamId)
  const remaining = remainingByTeam(rawMatches.value, ids, 0)
  for (const id of ids) {
    if (!secondPhaseMatches.value.some(m => m.team1Id === id || m.team2Id === id)) remaining.delete(id)
  }
  return lockedTeamIds(grp.rows, remaining)
}))

async function loadProjected() {
  projectedError.value = ''
  try {
    projectedStandings.value = showProjected.value && league.value ? await api.getProjectedStandings(league.value.id) : []
  } catch (e) {
    projectedStandings.value = []
    projectedError.value = apiErrorMessage(e, 'Impossible de calculer le classement projeté.')
  }
}

async function saveSlots() {
  settingsError.value = ''
  try {
    const updated = await api.updateQualificationSlots(league.value.id, { ...slots, totalRounds: slots.totalRounds || null })
    league.value = { ...league.value, ...updated }
  } catch (e) {
    settingsError.value = apiErrorMessage(e, "Erreur lors de l'enregistrement des places qualificatives.")
  }
}

// true si le statut est enregistre ; sinon la saisie revient a l'ancienne valeur et l'erreur s'affiche.
async function saveStatus(teamId, value) {
  const previous = statusEdits[teamId]
  statusEdits[teamId] = value
  settingsError.value = ''
  const payload = { ...value, groupName: value.groupName || null }
  try {
    const updated = await api.setTeamStatus(league.value.id, teamId, payload)
    teamStatusMap.value = { ...teamStatusMap.value, [teamId]: updated }
    return true
  } catch (e) {
    statusEdits[teamId] = previous
    settingsError.value = apiErrorMessage(e, "Erreur lors de l'enregistrement du statut.")
    return false
  }
}

// Le serveur refuse si le club est encore utilise ailleurs (coupe, coupe d'Europe, palmares...)
// et en donne le detail.
async function deleteTeam(team) {
  if (!window.confirm(`Supprimer définitivement le club ${team.name} ?`)) return
  teamError.value = ''
  try {
    await api.deleteTeam(team.id)
    countryTeams.value = countryTeams.value.filter(t => t.id !== team.id)
  } catch (e) {
    teamError.value = apiErrorMessage(e, 'Erreur lors de la suppression du club.')
  }
}

const savingGroups = ref(false)

// Deplace une equipe dans un autre groupe : la repartition de TOUTES les equipes est enregistree
// (statut groupName), pour que le classement du serveur se scinde lui aussi de facon complete.
async function moveToGroup(teamId, groupIndex) {
  const assignment = new Map(groupOfTeam.value).set(teamId, groupIndex)
  await saveGroups([...assignment].map(([id, gi]) => [id, groupLabels.value[gi]]))
}

async function resetGroups() {
  const manual = Object.values(teamStatusMap.value).filter(s => groupLabels.value.includes(s?.groupName))
  await saveGroups(manual.map(s => [s.teamId, null]))
}

async function saveGroups(groupByTeam) {
  savingGroups.value = true
  try {
    for (const [teamId, groupName] of groupByTeam) {
      if ((teamStatusMap.value[teamId]?.groupName ?? null) === groupName) continue
      // Arret au premier echec, sans recharger : le panneau reste ouvert avec le message.
      if (!(await saveStatus(teamId, { ...statusEdits[teamId], groupName }))) return
    }
    await load()
  } finally {
    savingGroups.value = false
  }
}

watch(showProjected, loadProjected)
watch(() => props.country, load)
watch(() => route.query.saison, load)
onMounted(load)
</script>
