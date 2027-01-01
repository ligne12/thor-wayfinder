# La ligne « Managed by » et la feuille Performance — conception

Date : 2026-12-20. Fork `ligne12/thor-wayfinder`, branche `perf-sheet` (partie de `power-menu`). Maquettes approuvées :
t5 (toucher, Pulse, ClusterTune sombre et clair, Wayfinder, erreur), 37/40 à la critique impeccable. Contrat : DESIGN.md,
section « Performance sheet ».

## Pourquoi

Sur le panneau, « Managed by » ne fait rien d'utile : le toucher n'ouvre pas l'appli qui gère, et on ne peut pas changer
de gestionnaire. Aujourd'hui Pulse et ClusterTune tournent **tous les deux** et changent chacun les fréquences par jeu :
ils peuvent se contredire. Thomas veut choisir qui gère, d'un toucher, et voir les profils d'un appui long.

## Objectifs

1. Un seul gestionnaire actif à la fois parmi Pulse, ClusterTune (ceux qui sont installés) et Wayfinder (les modes AYN).
2. **Toucher** la ligne : retour au gestionnaire précédent (la première fois : le suivant dans l'ordre Pulse → ClusterTune
   → Wayfinder). La ligne dit ce que fera le prochain toucher ; une pastille confirme.
3. **Appui long** (0,4 s, A tenu 0,5 s) : la feuille des maquettes t5. Trois tuiles et leur état ; selon l'actif : « Open
   Pulse », les profils de ClusterTune en tuiles (un appui applique), ou les modes AYN (Performance, Fan) ; L1/R1 changent
   de gestionnaire.

## Non-objectifs

Régler les profils de Pulse (rien n'est accessible), créer ou modifier les profils de ClusterTune, choisir un
gestionnaire par jeu.

## Anti-objectifs (échec même si ça marche)

- Wayfinder écrit lui-même des fréquences ou le GPU (règle d'origine du projet, Tuners.kt) : il passe toujours par l'API
  de ClusterTune ou par le service d'AYN.
- Désinstaller, désactiver ou suspendre une appli ; toucher à ses réglages.
- Appeler l'API de ClusterTune avant un premier appui de Thomas (règle de sécurité existante de ClusterTune.kt).
- Laisser des limites d'un gestionnaire en pause sans le savoir : vérifié sur la Thor, sinon signalé.
- Deviner dans l'état mixte (les deux tournent, comme aujourd'hui) : le toucher ouvre alors la feuille.

## Approches

- **A. Arrêter l'appli et remettre les fréquences d'origine (choisie par Thomas).** Pause = ClusterTune : on lit son
  profil (`state.get`), on applique « stock » par son API, puis `am force-stop` ; Pulse : `am force-stop`, puis Wayfinder
  vérifie qu'aucun maximum plus bas ne reste (voir « Vérifié sur la Thor »). Android garde l'appli arrêtée (même après un
  redémarrage) tant qu'on ne la relance pas. Reprise = diffusion explicite de `BOOT_COMPLETED` à son récepteur de
  démarrage (par le service système, comme les autres commandes root de Wayfinder), plus le démarrage du service de
  ClusterTune, puis pour ClusterTune son profil d'avant est réappliqué. Revers : ouvrir soi-même l'appli en pause la relance ; Wayfinder le voit (état mixte).
- B. Désactiver leurs services (`pm disable`) : tient même si on ouvre l'appli, mais l'appli peut planter et l'état reste
  inscrit dans Android.
- C. Suspendre l'appli (`pm suspend`) : très lisible, mais on ne peut plus l'ouvrir et ses notifications sont masquées.

## Décisions de fonctionnement

- **Actif** = installé, activé et non arrêté (`ApplicationInfo.FLAG_STOPPED` faux). `Tuners.all()` ne compte que les
  actifs : tout ce qui s'efface aujourd'hui devant un gestionnaire installé (performance par jeu, tuile Performance,
  ventilateur et rafraîchissement avec Pulse) revient donc quand Wayfinder gère. Une nouvelle fonction liste les
  installés, en pause compris, pour les tuiles.
- Le gestionnaire précédent est gardé dans les préférences de Wayfinder.
- Feuille : `GlassSheet` (comme la fenêtre précise des jauges), contenu selon DESIGN.md ; les profils viennent du client
  ClusterTune existant (`profile.list`, `profile.apply`) ; ClusterTune pas encore autorisé : l'appui sur sa tuile pose sa
  question comme aujourd'hui ; refus ou pas de réponse : la ligne « ClusterTune doesn't answer », qui ouvre ClusterTune.
- En-tête : la température du processeur, prise où le panneau la prend déjà.

## Vérifié sur la Thor (2026-12-20, avec l'accord de Thomas)

1. `am force-stop` (par le service système de Wayfinder) : l'appli passe `stopped=true`, son service par jeu s'arrête.
2. Pulse : `BOOT_COMPLETED` explicite à `.boot.BootCompletedReceiver` (`-f 32`) relance son service
   (`.appwatch.ForegroundAppMonitorService`). ClusterTune : la même diffusion relance son processus mais pas son service ;
   `am start-foreground-service` de `.apps.AppDetectionService` le relance. Ces noms sont internes aux applis : après une
   reprise, Wayfinder vérifie qu'un service de l'appli tourne, sinon il ouvre l'appli (son lanceur) et le dit.
3. Les modes AYN ne règlent que les **minimums** (Standard : 902 / 1651 MHz, Medium : 1229 / 2054 MHz), jamais les
   maximums, et repasser de Medium à Standard remet le ventilateur sur Quiet. Décision : à la pause de Pulse, Wayfinder ne
   touche pas aux modes AYN ; il compare les maximums en vigueur (`Tuners.cpuLimitsNow`) à ceux du matériel et le dit dans
   la pastille s'il en reste un plus bas. Le service système de Wayfinder ne peut pas écrire les fréquences (refusé), ce qui
   va avec la règle du projet.

## Laissé au constructeur

Noms des fichiers et des fonctions, découpage des règles pures (testées en JVM) et des appels, textes des pastilles dans
l'esprit des maquettes.
