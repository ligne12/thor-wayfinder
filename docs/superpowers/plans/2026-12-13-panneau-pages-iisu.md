# Panneau rapide en pages au style iiSU — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Faire du panneau 1.5 le centre de contrôle de Thomas : des pages visibles, un bouton (+) qui ajoute widgets et raccourcis depuis n'importe où, ses éléments iiSU de la partie 5, et des gestionnaires de performance gérés qu'il y ait PULSE, ClusterTune ou les deux.

**Architecture:** On garde le moteur de la 1.5 (`PanelGrid.kt`, `PanelPages.kt`, `PanelArrangeInPlace.kt`) et on n'ajoute que des règles pures testées (gestionnaires, ajout « n'importe où », place dans l'en-tête, titres) et des changements de faces (en-tête, Modes d'écran, titres de section). Chaque règle pure vit dans le fichier de la partie qu'elle sert.

**Tech Stack:** Kotlin, Jetpack Compose, JUnit 4 (`app/src/test/java/app/wayfinder`), Gradle (`./gradlew :app:testDebugUnitTest`, `:app:assembleRelease`).

**Spec:** `docs/superpowers/specs/2026-12-13-panneau-pages-iisu-design.md`

## Global Constraints

- Branche `merge-v1.5` du dépôt `C:\Users\Thomas\Projects\thor-wayfinder` ; on ne pousse rien.
- Code, commentaires et messages de commit en anglais ; chaque commit finit par `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Textes de l'interface en anglais, comme le reste de Wayfinder (ils passent par `app.wayfinder.ui.tr`).
- Ne pas toucher aux règles du moteur : grille 4 × 5 (`PanelGridRules.COLS`, `ROWS`), 4 pages au plus (`PanelGridRules.MAX_PAGES`), tailles des widgets, déplacement, redimensionnement, sauvegarde (`PanelPages.set`).
- En-tête sur une seule ligne, hauteur `PanelDims.PAGE_ROW_DP` (36 dp) ; boutons ronds `IisuRoundButton` de 36 dp.
- Ce qui cède dans l'en-tête, dans l'ordre : les relevés, puis en Arrange la ligne des touches, puis les onglets défilent ; les onglets ne redeviennent jamais des points.
- Le (+) liste tous les widgets et raccourcis absents du panneau : posés sur la page en vue s'ils y tiennent, sinon « On a new page » tant qu'il y a moins de 4 pages, sinon grisés « No room ».
- Titres de section seulement sur les widgets pleine largeur (`CellSize.S4x1`, `CellSize.S4x2`).
- PULSE présent : ventilateur et taux de rafraîchissement lui reviennent. Les deux présents : la tuile Performance dit « Pulse + ClusterTune ».
- Le guide du panneau (`PanelTour`) ne change pas ; les cases « + » d'Arrange gardent leur liste.
- Essais sur la Thor : vérifier `mCurrentFocus` des deux écrans avant chaque action, une action puis une capture. La Thor reste éveillée (`stay_on_while_plugged_in` = 7) pendant les essais et revient à 2 à la fin.

## Review Focus

1. Le panneau sur l'écran du haut (volet de 540 dp) : les boutons ronds restent visibles et les onglets défilent au lieu de déborder → test `PanelHeaderFitTest.sideSheet_*` (Task 4).
2. Un (+) touché pendant qu'une autre feuille est ouverte ou qu'un widget est levé : une seule feuille à la fois → chaque endroit qui remet `ui.addAt` à null remet aussi `ui.addAnywhere` à false (Task 3, étape dédiée).
3. « On a new page » avec Détails épinglé sur toutes les pages (cases bloquées) : l'élément va à la première place libre de la nouvelle page, pas en (0,0) → test `PanelAddAnywhereTest.newPage_respectsPinnedDetails` (Task 2).
4. Après un ajout, le focus va sur l'élément posé, et sur sa page s'il en a créé une ; A, B et le D-pad continuent de marcher → vérification sur la console (Task 7).
5. Aucun gestionnaire installé : tout se comporte comme avant (`installed` vaut null) → test `TunerRulesTest.none_isNull` (Task 1).

---

### Task 1: Gestionnaires de performance, l'un, l'autre ou les deux

**Files:**
- Modify: `app/src/main/java/app/wayfinder/Tuners.kt`
- Modify: `app/src/main/java/app/wayfinder/PanelWidgetsMore.kt:578-581` (`PerfWords.tunerPill`)
- Test: `app/src/test/java/app/wayfinder/TunerRulesTest.kt`

**Interfaces:**
- Produces: `object TunerRules { fun label(names: List<String>): String?; fun pulse(names: List<String>): Boolean; fun clusterTune(names: List<String>): Boolean; fun manages(label: String): String }` dans `Tuners.kt` ; `Tuners.all(ctx: Context): List<String>` (noms de `KNOWN` installés et actifs, cache de 5 s comme aujourd'hui). `Tuners.installed`, `clusterTune`, `ownsFanAndHz` gardent leurs signatures et passent par `TunerRules`.

- [ ] **Step 1: Write the failing test** `TunerRulesTest` :
```kotlin
@Test fun none_isNull() = assertNull(TunerRules.label(emptyList()))
@Test fun one_isItsName() { assertEquals("Pulse", TunerRules.label(listOf("Pulse"))); assertEquals("ClusterTune", TunerRules.label(listOf("ClusterTune"))) }
@Test fun both_pulseFirst() = assertEquals("Pulse + ClusterTune", TunerRules.label(listOf("ClusterTune", "Pulse")))
@Test fun pulse_ownsFanAndHz_whateverElse() { assertTrue(TunerRules.pulse(listOf("ClusterTune", "Pulse"))); assertFalse(TunerRules.pulse(listOf("ClusterTune"))) }
@Test fun clusterTune_withPulseToo() { assertTrue(TunerRules.clusterTune(listOf("ClusterTune", "Pulse"))); assertFalse(TunerRules.clusterTune(listOf("Pulse"))) }
@Test fun manages_agreesWithTheLabel() {
    assertEquals("Pulse manages the CPU: Wayfinder leaves performance to it", TunerRules.manages("Pulse"))
    assertEquals("Pulse + ClusterTune manage the CPU: Wayfinder leaves performance to them", TunerRules.manages("Pulse + ClusterTune"))
}
```
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests app.wayfinder.TunerRulesTest` → FAIL (`TunerRules` inconnu).
- [ ] **Step 3: Implement** `TunerRules` et `Tuners.all`. `installed` = `TunerRules.label(all(ctx))`, `clusterTune` = `TunerRules.clusterTune(all(ctx))`, `ownsFanAndHz` = `TunerRules.pulse(all(ctx))`. `note(name)` : la branche PULSE dès que `"Pulse" in name` (texte au pluriel quand il y a les deux). `PerfWords.tunerPillBase(tuner)` = `TunerRules.manages(tuner)` ; le renvoi vers la tuile ClusterTune quand `"ClusterTune" in tuner`.
- [ ] **Step 4: Run** le test → PASS, puis `./gradlew :app:testDebugUnitTest` → tout passe.
- [ ] **Step 5: Commit** `Tuners: Pulse, ClusterTune or both`.

### Task 2: Règles de l'ajout « n'importe où »

**Files:**
- Modify: `app/src/main/java/app/wayfinder/PanelPages.kt` (dans `PanelGridRules`, à côté de `addable`)
- Test: `app/src/test/java/app/wayfinder/PanelAddAnywhereTest.kt`

**Interfaces:**
- Consumes: `PanelGridRules.firstFree(page, size, blocked)`, `add(page, cell, blocked)`, `withPage(layout, i, page)`, `blocked(layout)`, `WidgetCatalog.ALL`, `PanelLayout.all()`, `PageNames.PAGE`, `MAX_PAGES`.
- Produces: `data class AddChoice(val cell: PanelCell, val where: AddWhere)` ; `enum class AddWhere { HERE, NEW_PAGE, NO_ROOM }` ; `PanelGridRules.addableAnywhere(layout: PanelLayout, page: Int, shortcuts: List<String>): List<AddChoice>` ; `PanelGridRules.placeChoice(layout: PanelLayout, page: Int, choice: AddChoice): Pair<PanelLayout, Int>?` (nouvelle mise en page et index de la page où l'élément est posé ; null pour `NO_ROOM`).

Ordre de la liste : les widgets dans l'ordre de `WidgetCatalog.ALL`, puis les raccourcis dans l'ordre de `shortcuts`. Un widget `HERE` prend sa taille par défaut si une place libre l'accueille sur la page, sinon la plus grande de ses tailles qui tient (`firstFree`, sens de lecture). Un élément qui ne tient pas : `NEW_PAGE` à sa taille par défaut si `layout.pages.size < MAX_PAGES`, sinon `NO_ROOM`. `placeChoice(NEW_PAGE)` ajoute `PanelPage(PageNames.PAGE, …)` en fin de liste avec l'élément à la première place libre de cette page vide (`firstFree` avec `blocked(layout)`).

- [ ] **Step 1: Write the failing tests** :
  - `freeCell_shortcutHereAtFirstFree` : une page avec un raccourci en (0,0) ; le raccourci `"lock"` absent est `HERE` en (1,0).
  - `onPanel_notListed` : un widget déjà sur une autre page n'apparaît pas.
  - `widgetTooBig_newPage` : la page en vue a 1 case libre, 2 pages en tout ; un widget `S4x2` est `NEW_PAGE`.
  - `fourPages_noRoom` : 4 pages pleines ; tout est `NO_ROOM`.
  - `newPage_respectsPinnedDetails` : Détails épinglé en (0,0) `S4x1` ; `placeChoice(NEW_PAGE)` pose l'élément en (0,1) sur la nouvelle page et rend l'index `pages.size` d'avant.
  - `placeHere_returnsSamePage` : `placeChoice(HERE)` rend `page`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests app.wayfinder.PanelAddAnywhereTest` → FAIL.
- [ ] **Step 3: Implement** `AddChoice`, `AddWhere`, `addableAnywhere`, `placeChoice`.
- [ ] **Step 4: Run** → PASS ; suite complète → PASS.
- [ ] **Step 5: Commit** `Panel: add anywhere on a page, or on a new one`.

### Task 3: La liste d'ajout du (+)

**Files:**
- Modify: `app/src/main/java/app/wayfinder/PanelGrid.kt` (`PanelUi`, appel de `ArrangeSheets`, remises à zéro des feuilles)
- Modify: `app/src/main/java/app/wayfinder/PanelArrangeInPlace.kt` (`ArrangeSheets`, `AddList`)

**Interfaces:**
- Consumes: Task 2 (`addableAnywhere`, `placeChoice`, `AddChoice`, `AddWhere`).
- Produces: `PanelUi.addAnywhere: Boolean` (état Compose) ; `ArrangeSheets(…, onPage: (Int) -> Unit, …)` ; `AddList(ui, layout, page, spot: Spot?, blocked, sideArea, onAdded, onPage, draw)` où `spot == null` veut dire le (+).

- [ ] **Step 1:** Ajouter `var addAnywhere by mutableStateOf(false)` à `PanelUi` et l'inclure dans `sheetOpen`.
- [ ] **Step 2:** Partout où `ui.addAt = null` remet les feuilles à zéro dans `PanelGrid.kt` (lignes ~375, 421, 422, 563, 565, 666) et dans `AddList` (`dismiss`, `place`), remettre aussi `ui.addAnywhere = false` ; l'ouverture d'une autre feuille (`options`, `topRow`, `add = { spot -> … }`) le remet à false. Vérifier par `grep -n "addAt = null" app/src/main/java/app/wayfinder/*.kt` que chaque occurrence a sa jumelle.
- [ ] **Step 3:** `ArrangeSheets` : `spot != null -> AddList(… spot …)`, puis `ui.addAnywhere -> AddList(… spot = null …)`. Lui passer `onPage` depuis `PanelGrid` (la fonction `goPage` déjà utilisée par `PanelPageRow`).
- [ ] **Step 4:** `AddList` avec `spot == null` : choix = `addableAnywhere(layout, page, PanelShortcuts.CATALOG.keys.filter { PanelShortcuts.offered(ctx, it) })`, mêmes sections que `addSections`. Sous un choix `NEW_PAGE`, la légende devient `"${title} · On a new page"` ; un choix `NO_ROOM` est dessiné à `alpha(0.5f)` avec `"${title} · No room"` et le choisir montre `panelPill(PanelWords.NO_ROOM)`. Choisir = `placeChoice` → `PanelPages.set(ctx, nouvelle)` → `onPage(index)` si l'index diffère de `page` → `ui.focusTo = cell.id` → `onAdded()`. L'aperçu dans le trou (`ui.preview`) seulement pour un choix `HERE`.
- [ ] **Step 5: Run** `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` → compile, tout passe.
- [ ] **Step 6: Commit** `Panel: the (+) list, with new-page and no-room marks`.

### Task 4: L'en-tête : onglets toujours visibles, boutons ronds, (+)

**Files:**
- Modify: `app/src/main/java/app/wayfinder/PanelGrid.kt` (`PanelPageRow` ~898, `PageNamesRow` ~997, `PageTab`)
- Test: `app/src/test/java/app/wayfinder/PanelHeaderFitTest.kt`

**Interfaces:**
- Consumes: Task 3 (`ui.addAnywhere`).
- Produces: `object PanelHeaderFit { fun readouts(roomDp: Float, tabsDp: Float, readoutsDp: Float): Boolean; fun keyLine(roomDp: Float, tabsDp: Float, keyLineDp: Float): Boolean; fun tabsScroll(roomDp: Float, tabsDp: Float): Boolean }` dans `PanelGrid.kt` (`roomDp` = la largeur entre L1/R1 et les boutons ronds ; vrai = la chose s'affiche, ou les onglets défilent).

- [ ] **Step 1: Write the failing tests** :
```kotlin
@Test fun readouts_onlyWithRoomLeft() { assertTrue(PanelHeaderFit.readouts(600f, 200f, 250f)); assertFalse(PanelHeaderFit.readouts(400f, 200f, 250f)) }
@Test fun keyLine_yieldsToTabs() { assertFalse(PanelHeaderFit.keyLine(300f, 200f, 180f)); assertTrue(PanelHeaderFit.keyLine(500f, 200f, 180f)) }
@Test fun sideSheet_fourTabsScroll() = assertTrue(PanelHeaderFit.tabsScroll(275f, 285f))
@Test fun sideSheet_twoTabsFit() = assertFalse(PanelHeaderFit.tabsScroll(275f, 170f))
```
- [ ] **Step 2: Run** `--tests app.wayfinder.PanelHeaderFitTest` → FAIL.
- [ ] **Step 3: Implement** `PanelHeaderFit` (comparaisons simples, `tabsScroll` = `tabsDp > roomDp`).
- [ ] **Step 4:** `PageNamesRow` : toujours les onglets (`PageTab`), jamais le pavé nom + points ; dans un `Row(Modifier.horizontalScroll(state))` quand `tabsScroll`, la page en vue amenée dans la vue (`LaunchedEffect(page)`).
- [ ] **Step 5:** `PanelPageRow` : la zone du milieu dans un `BoxWithConstraints` qui mesure la place ; les relevés (`TopNumbers`, l'heure) seulement si `readouts(...)` ; en Arrange, `KeyLine` seulement si `keyLine(...)`, sans `weight` partagé avec les noms. Boutons, dans l'ordre : `IisuRoundButton(Icons.Rounded.Add, "Add") { ui.addAnywhere = true }` (aussi en Arrange) ; Arrange = `IisuRoundButton(Icons.Rounded.Edit, "Arrange", onArrange, header)` hors Arrange, la pastille texte `PanelWords.DONE` existante en Arrange (garder `focusRequester = header` et `targets[TARGET_ARRANGE]`) ; boussole et Fermer en `IisuRoundButton(Icons.Rounded.Explore, "Open Wayfinder")` et `IisuRoundButton(Icons.Rounded.Close, "Close")`, masqués en Arrange comme aujourd'hui.
- [ ] **Step 6: Run** `:app:compileDebugKotlin :app:testDebugUnitTest` → PASS.
- [ ] **Step 7: Commit** `Panel header: tabs always shown, iiSU round buttons, the (+)`.

### Task 5: Modes d'écran en trois tuiles basses iiSU

**Files:**
- Modify: `app/src/main/java/app/wayfinder/QuickPanelWindow.kt` (`ScreenModeCard`, ~750)

**Interfaces:**
- Consumes: `IisuToggleTile`, `IisuSectionTitle` (`ui/IisuPanel.kt`), l'enum `ScreenMode` (`label`, `description`, `icon`).
- Produces: `ScreenModeCard(first: FocusRequester, close: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth())` inchangée.

- [ ] **Step 1:** Remplacer le `GlassSegmentedControl` par la face de la partie 5 (bloc `CcScreenModeCard` de `scratchpad/cc_blocks.kt`, pris du commit 92b6c77) : `IisuSectionTitle(Icons.Rounded.ViewAgenda, "Screens")` puis une rangée de trois `IisuToggleTile(m.icon, m.label, mode == i, Modifier.weight(1f), height = 36.dp, description = m.description, focusRequester = first.takeIf { i == 0 })`. Garder de la 1.5 le suivi de `mode` toutes les 500 ms, `PanelShortcuts.touchBottom()` et `PanelRules.closesFirst(...)` ; le tout centré dans `Box(modifier)`.
- [ ] **Step 2: Run** `:app:compileDebugKotlin` → compile.
- [ ] **Step 3: Commit** `Screen modes: iiSU's three low tiles`.

### Task 6: Titres de section sur les widgets pleine largeur

**Files:**
- Modify: `app/src/main/java/app/wayfinder/PanelGrid.kt` (`PanelCellBody`, ~834)
- Test: `app/src/test/java/app/wayfinder/SectionTitlesTest.kt`

**Interfaces:**
- Produces: `object SectionTitles { fun shown(name: String, size: CellSize): Boolean }` et `fun sectionIcon(name: String): ImageVector` dans `PanelGrid.kt`.

Icônes : details `Memory`, perf `Speed`, battery `BatteryFull`, temps `Thermostat`, fps `ShowChart`, now `SportsEsports`, brightness `LightMode`, volume `VolumeUp`, levels `Tune`, media `MusicNote`, sound `GraphicEq`, pads `Gamepad`, pairs `ViewAgenda`, session `Timer`, storage `Storage` (toutes `Icons.Rounded`). Le titre est `WidgetCatalog.ALL[name].title`.

- [ ] **Step 1: Write the failing test** : `shown("details", S4x1)` vrai ; `shown("details", S2x1)` faux ; `shown("media", S4x2)` vrai ; `shown("screens", S4x1)` faux (sa face porte déjà son titre).
- [ ] **Step 2: Run** → FAIL.
- [ ] **Step 3: Implement** `SectionTitles.shown` = `size.w == PanelGridRules.COLS && name != "screens" && name !in TITLE_EXCEPTIONS` (`TITLE_EXCEPTIONS` vide pour l'instant : la Task 7 y met un widget qui serait rogné), et `sectionIcon`.
- [ ] **Step 4:** Dans `PanelCellBody`, pour une cellule widget où `shown` est vrai : `Column { IisuSectionTitle(sectionIcon(name), title); Box(Modifier.weight(1f)) { corps actuel } }`, avec 4 dp entre le titre et la carte.
- [ ] **Step 5: Run** `:app:compileDebugKotlin :app:testDebugUnitTest` → PASS.
- [ ] **Step 6: Commit** `Panel: iiSU section titles on full-width widgets`.

### Task 7: Essais sur la console, corrections, installation

**Files:**
- Modify (si un essai échoue) : `app/src/main/java/app/wayfinder/ui/IisuPanel.kt` (`IisuToggleTile`), `PanelGrid.kt` (`PageTab`, `SectionTitles.TITLE_EXCEPTIONS`)

- [ ] **Step 1:** `./gradlew :app:testDebugUnitTest :app:assembleRelease` → tout passe, APK `app/build/outputs/apk/release/app-release.apk`.
- [ ] **Step 2:** Vérifier `mCurrentFocus` des deux écrans (aucun jeu), puis `adb install -r` de l'APK → `Success` ; service relancé, `logcat -b crash` vide pour `app.wayfinder`.
- [ ] **Step 3:** Ouvrir le panneau (bouton AYN : `sendevent /dev/input/event0 1 194 1` / `0 0 0` / `1 194 0` / `0 0 0`), capturer l'écran du bas : onglets « Widgets » et « Shortcuts » visibles, boutons ronds (+) ✎ ◎ ✕, Modes d'écran en trois tuiles basses, Luminosité et Volume en lignes iiSU avec chevron, et en Arrange les A/B/X/Y de la ligne des touches d'une seule couleur.
- [ ] **Step 4:** Glisser horizontalement en partant d'une tuile (`input -d 4 swipe 900 200 200 200 300`) → la page change. Sinon, diagnostiquer (superpowers:systematic-debugging) et corriger dans `IisuToggleTile`, sans toucher à `pageSwipe`.
- [ ] **Step 5:** Toucher (+) → la liste s'ouvre ; un widget qui ne tient pas porte « On a new page » ; le choisir → nouvelle page affichée, focus dessus. Capture à chaque étape.
- [ ] **Step 6:** Entrer en Arrange, toucher l'onglet de l'autre page → la page change. Sinon, diagnostiquer et corriger dans `PageTab` ou sa couche.
- [ ] **Step 7:** Vérifier qu'aucun widget pleine largeur n'est rogné sous son titre (Détails, Réglages de l'appli…) ; un widget rogné va dans `TITLE_EXCEPTIONS`, puis on reconstruit et on réinstalle.
- [ ] **Step 8:** Tuile Performance = « Pulse + ClusterTune », tuile Ventilateur = « Pulse » (les deux sont installés sur la Thor).
- [ ] **Step 9:** Retirer ce que l'essai a ajouté (le widget de la nouvelle page, et la page elle-même si elle reste vide) pour rendre à Thomas son panneau d'avant les essais.
- [ ] **Step 10:** Remettre `settings put global stay_on_while_plugged_in 2` et vérifier la valeur.
- [ ] **Step 11: Commit** des corrections éventuelles (`Panel: fixes from the device pass`), puis mise à jour de la mémoire `project_wayfinder_iisu.md` (morceau 7 : fait, ce qui reste).
