// Messages d'erreur des appels a l'API, communs a tous les ecrans : le message precis du backend
// ({ error: "..." }) quand il y en a un, sinon une explication selon la panne (delai depasse,
// serveur injoignable, erreur serveur) plutot qu'un message generique trompeur.

// Delai par defaut d'un appel (lecture ou saisie simple), et celui des traitements lourds
// (cloture, nouvelle saison, places europeennes, fusion de clubs, envoi de blason).
export const DEFAULT_TIMEOUT_MS = 20000
export const LONG_TIMEOUT_MS = 60000

function isTimeout(e) {
  return e?.code === 'ECONNABORTED' || e?.code === 'ETIMEDOUT'
}

/**
 * Message a afficher pour l'echec d'un appel : `fallback` decrit ce qui a echoue
 * ("Impossible de charger les équipes.") et sert quand le backend ne donne pas de message.
 */
export function apiErrorMessage(e, fallback = 'Erreur inattendue.') {
  if (isTimeout(e)) {
    const seconds = Math.round((e.config?.timeout ?? DEFAULT_TIMEOUT_MS) / 1000)
    return `${fallback} Le serveur n'a pas répondu en ${seconds} s : réessaie dans un instant.`
  }
  if (e?.isAxiosError && !e.response) {
    return `${fallback} Serveur injoignable : vérifie la connexion réseau et que le backend est démarré.`
  }
  const status = e?.response?.status
  const serverMessage = e?.response?.data?.error
  if (typeof serverMessage === 'string' && serverMessage.trim()) return serverMessage
  if (status >= 500) return `${fallback} (erreur serveur ${status})`
  if (status) return `${fallback} (HTTP ${status})`
  return fallback
}

/** Contexte d'un appel en echec pour la console : methode, URL, parametres, statut, message. */
export function describeFailedCall(e) {
  const config = e?.config ?? {}
  return {
    method: (config.method ?? '?').toUpperCase(),
    url: `${config.baseURL ?? ''}${config.url ?? ''}`,
    params: config.params,
    status: e?.response?.status ?? (isTimeout(e) ? 'timeout' : 'network'),
    message: e?.response?.data?.error ?? e?.message
  }
}
