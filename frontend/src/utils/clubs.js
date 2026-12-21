// Vrai club, administrable depuis l'ecran Equipes : ni selection nationale (reconnue par le backend
// a son nom, celui de son pays), ni place "A DETERMINER" d'un tirage a venir.
export function isClub(team) {
  return team.name !== team.country && !team.name.toUpperCase().startsWith('A DETERMINER')
}

// Nom de club tel qu'enregistre : en majuscules, sans espaces superflus.
export function clubName(text) {
  return text.trim().replaceAll(/\s+/g, ' ').toUpperCase()
}
