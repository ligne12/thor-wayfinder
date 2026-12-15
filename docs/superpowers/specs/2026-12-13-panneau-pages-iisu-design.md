# Panneau rapide en pages, au style iiSU — conception (morceau 7)

Date : 2026-12-13. Fork privé `ligne12/thor-wayfinder`, branche `merge-v1.5` (Wayfinder 1.5 fusionné, commit 6b8f09a et suivants). Un seul Thor Max (Android 13). Rien n'est publié.

## But

Thomas veut que le panneau rapide (bouton AYN) soit son centre de contrôle : plusieurs pages qui se voient au premier coup d'œil, où il ajoute, retire et remet librement widgets et raccourcis, avec le style iiSU de sa partie 5 (titres de section, trois tuiles basses pour les écrans, boutons ronds en haut).

Pourquoi : sur la version installée le 13/12 (panneau 1.5 habillé iiSU), il a retiré 8 raccourcis et n'a pas trouvé comment les remettre ni comment ajouter un widget ; les pages ne se repèrent pas. Son ancien centre de contrôle (partie 5) avait le bon style mais ne savait gérer que six cartes fixes, les raccourcis se choisissant dans le Hub.

## Ce qui existe (vu sur la console le 13/12)

- Le panneau 1.5 (`PanelPages.ON = true`) : une grille de 4 × 5 cases par page, 4 pages au plus, widgets de plusieurs tailles et raccourcis d'une case. Moteur : `PanelGrid.kt` (`PagedPanel`, `PanelPageRow`, `PageNamesRow`, `pageSwipe`), `PanelPages.kt` (`PanelLayout`, `WidgetCatalog`, `PanelGridRules.addable`, `PanelMigration`), `PanelArrangeInPlace.kt` (mode Arrange, `FreeCellLayer`, liste « Add here »).
- La configuration de Thomas a été convertie en deux pages : « Widgets » (Détails en haut, 4 cases libres, Modes d'écran, Luminosité + Volume, Réglages de l'appli) et « Shortcuts » (4 raccourcis restants, 16 cases libres).
- L'ajout marche, mais caché : en Arrange, toucher une case « + » ouvre « Add here » avec tous les widgets et raccourcis absents du panneau, y compris les retirés.
- Hors Arrange, les pages ne sont signalées que par un petit pavé « •• » entre L1 et R1 (`PageNamesRow` montre les noms seulement s'ils tiennent, sinon le nom et des points ; dans l'en-tête normal, la place manque). En Arrange, toucher le nom « Widgets » n'a pas changé de page (L1 oui) : à confirmer.
- Le look iiSU est déjà là par le thème (cartes, curseurs iiSU, dégradé de sélection, tuiles `IisuToggleTile` avec options à l'appui long).
- Bug vu : avec ClusterTune et PULSE tous deux installés et actifs, `Tuners.installed()` rend le premier trouvé (ClusterTune) : la tuile Performance dit « ClusterTune manages the CPU » et le ventilateur reste réglable (« Smart ») alors que PULSE le gère.

## Objectifs

1. **Des pages qui se voient** : les noms des pages toujours affichés en onglets qu'on touche, dans l'en-tête normal comme en Arrange, avec la page en vue soulignée ; le glissement horizontal change de page partout sur la grille, tuiles comprises ; L1 / R1 inchangés.
2. **Un ajout évident** : un bouton rond (+) toujours présent dans l'en-tête ouvre la liste d'ajout pour la page en vue, sans passer par Arrange. Les cases « + » d'Arrange restent.
3. **Le style de la partie 5** sur les éléments du panneau 1.5 :
   - en-tête : boutons ronds iiSU (`IisuRoundButton`) pour (+), Arrange, Wayfinder (boussole) et Fermer ;
   - widget « Modes d'écran » : les trois tuiles basses iiSU de la partie 5 (icônes Les deux / Haut / Bas, `IisuToggleTile` basse) à la place du contrôle segmenté ;
   - widgets larges : un titre de section iiSU (icône + nom, `IisuSectionTitle`) en tête de carte, comme les sections de la partie 5 ;
   - raccourcis : tuiles iiSU (déjà fait) ;
   - Luminosité, Volume, Niveaux : lignes iiSU avec chevron Haut / Bas (déjà proches, à vérifier).
4. **Les gestionnaires de performance, quels qu'ils soient** : PULSE seul, ClusterTune seul ou les deux, Wayfinder s'adapte sans qu'on désactive rien.
   - PULSE présent : ventilateur et taux de rafraîchissement lui reviennent (tuiles et widget en retrait, comme la 1.5 le fait pour PULSE seul).
   - ClusterTune présent : la tuile et le widget ClusterTune de la 1.5 fonctionnent.
   - L'un ou l'autre ou les deux : la Performance AYN reste en retrait et nomme ceux qui sont installés.
5. **Les A / B / X / Y en une couleur** : fait (commit 35ee081), à garder.

## Non-objectifs

- Changer les règles du moteur : taille de la grille, nombre de pages, tailles des widgets, déplacement, redimensionnement, sauvegarde.
- De nouveaux widgets ; refaire la page « Quick panel » du Hub.
- Revenir au panneau en liste (option écartée par Thomas).
- Pousser quoi que ce soit vers l'amont.

## Anti-objectifs (raté même si ça marche)

- Perdre la configuration actuelle (les deux pages, les raccourcis restants).
- Casser la manette : L1 / R1, A sur une case libre, Y retirer, B Terminé, le focus à l'ouverture.
- Un en-tête si chargé que les onglets redeviennent des points.
- Remettre des boutons de couleur.
- Toucher au moteur au point de rendre les prochaines fusions de l'amont pénibles : les changements restent dans les faces, l'en-tête et de petits points d'accroche.
- Désactiver ClusterTune ou PULSE à la place de l'utilisateur.

## Contraintes

- Écran du bas 1240 × 1080 ; sur l'écran du haut, le panneau prend sa forme de volet latéral (`QuickPanelWindow.SHEET_DP`) : les deux formes doivent tenir.
- Le thème vient d'iiSU (`IisuLook`, `IisuLookSource`) ; composants iiSU existants : `IisuRoundButton`, `IisuToggleTile`, `IisuSectionTitle` (`ui/IisuPanel.kt`).
- Kotlin + Compose ; APK release signée par la clé de `~/.wayfinder/release.properties`.
- Essais sur la console : vérifier `mCurrentFocus` des deux écrans avant chaque action, une action puis une capture ; la Thor reste éveillée pendant les essais (`stay_on_while_plugged_in` passé à 7) et revient à 2 à la fin.

## Approches

- **A. La grille de la 1.5, habillée iiSU** — choisie par Thomas. Le moteur des pages et de l'ajout existe et sera maintenu par l'amont ; on change les faces, l'en-tête et l'accès à l'ajout. Contre : l'allure est une grille de cartes plutôt qu'une liste de réglages.
- **B. Les sections de la partie 5 empilées, une liste par page.** Exactement l'allure de la partie 5, mais les pages, l'ajout et la sauvegarde seraient à écrire dans le fork et à reporter à chaque version de l'amont.
- **C. Le panneau en liste de la partie 5 (`PanelPages.ON = false`).** Écartée : ni pages ni ajout de widgets, c'est ce qui manquait.

## Décisions de Thomas

- Approche A.
- Pages « détectables », ajout et retrait de widgets et de raccourcis.
- Les éléments de la partie 5 sur ce panneau.
- Le (+) toujours visible et le reste de la proposition du 13/12 : « oui ».
- Boutons A / B / X / Y en une couleur.
- Gérer PULSE et ClusterTune, l'un, l'autre ou les deux.

## Mes choix (à corriger par Thomas)

- **En-tête** : une seule ligne (une deuxième prendrait de la hauteur aux cases) : `[L1] [onglets des pages] [R1]   (+) (✎) (◎) (✕)`. Le (+) reste aussi en Arrange, où ✎ devient Terminé. Quand la place manque, ce qui cède, dans l'ordre :
  1. les relevés (batterie, ventilateur, heure) ;
  2. en Arrange, la ligne des touches (lever / taille / retirer), qui ne s'affiche que s'il reste de la place, les touches restant annoncées par les bulles habituelles ;
  3. enfin les onglets défilent horizontalement, la page en vue toujours visible, plutôt que de redevenir des points.

  L1 / R1 ne s'affichent qu'avec la manette, comme dans la 1.5. Cela doit tenir sur l'écran du bas et sur le volet de 540 dp de l'écran du haut.
- **Ce que liste le (+)** : tous les widgets et raccourcis absents du panneau.
  - Ceux qui tiennent sur la page en vue sont posés à la première place libre qui les accueille (sens de lecture), à leur taille par défaut, sinon à la plus grande qui tient.
  - Ceux qui ne tiennent pas apparaissent quand même, marqués « sur une nouvelle page ». Les choisir crée une page et les y pose directement, tant qu'il y a moins de 4 pages.
  - À 4 pages, ils sont grisés avec « plus de place ».

  Ainsi, un widget n'est jamais absent de la liste. Les cases « + » d'Arrange gardent leur liste propre à la case.
- **Le guide du panneau** (`PanelTour`) reste tel quel : il a déjà été vu, et son étape d'ajout par Arrange reste juste puisque les cases « + » restent.
- **Titres de section** : seulement sur les widgets pleine largeur (taille F et L) ; pas sur les petits, faute de place.
- **Les deux gestionnaires** : le ventilateur et le taux de rafraîchissement reviennent à PULSE dès qu'il est installé ; la tuile Performance affiche « Pulse + ClusterTune » et sa bulle cite les deux.

## Laissé au constructeur

- Les mesures exactes (hauteur de l'en-tête, des tuiles basses, des titres) dans le cadre des mesures iiSU déjà relevées (parties 5 et 6).
- Comment étendre `addable` pour le (+) sans toucher à la liste des cases « + ».
- Les libellés TalkBack, les tests unitaires des règles pures (gestionnaires, choix des places), l'ordre des étapes.
- Le diagnostic du toucher des onglets en Arrange et du glissement au-dessus des tuiles, puis leur correction.
