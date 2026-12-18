# Publication sur la Tool Library (Light Phone III)

Synthèse au 2026-12-14 : dépôt `light-sdk` 0.4.4 (README « Submitting Your Tool », `TOOL_GUIDELINES.md`, `docs/repo`, `docs/tool_metadata`), et retour d'expérience de Countdowns (publié), Subscriptions, Baby Log et To-do sur ce Mac.

## Mise à jour v1.1.1 : partage à deux (GAU-636, GAU-639)

Préparée le 2026-12-17. La v1.0.0 a été soumise depuis le tag `v1.0.0`. La v1.1.0 ajoute le partage de la liste entre deux Light Phone (spec section 6) ; elle a été taguée mais pas soumise. La v1.1.1 la remplace : STOP arrête le partage sur les deux téléphones et le code ne marche plus (GAU-639). C'est elle qu'on soumet.

### Ce qui change pour la revue Light

- **Réseau** : le tool fait désormais des requêtes, seulement quand l'utilisateur a activé le partage (désactivé par défaut). Elles vont vers un relais Cloudflare Worker dont le code est dans `relay/` du même dépôt public.
- **Vie privée** : liste chiffrée de bout en bout sur le téléphone (AES-256-GCM, `javax.crypto`), le relais ne stocke qu'un blob chiffré, un numéro de révision et le hash d'un jeton. Pas de compte, pas d'analytics, logs Workers désactivés, liste effacée du relais après 180 jours sans écriture, ou dès que l'un des deux téléphones fait STOP. Expliqué dans le README (section Privacy).
- **Permissions** déclarées dans `lighttool.toml` : `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA` (scan du code de partage avec `LightQrCodeScanner`).
- **Dépendances** : `com.google.zxing:core` (liste autorisée du SDK) pour dessiner le QR ; ktor/OkHttp et DataStore viennent du SDK.
- **Tâche de fond** : une seule tâche `LightWork` (`share-sync`), lancée uniquement quand un envoi a échoué, jamais périodique.
- **SDK** : 0.4.7 (`upstream` vérifié le 2026-12-17).
- `versionName = "1.1.1"`, `versionCode = 3`, `serverPackage = "com.lightos"`.

### Description mise à jour (moins de 1000 caractères)

```
A shopping list. What is left to buy stays at the top; tap a product to check it off and it moves down, struck through. CLEAR removes everything you bought in one tap.

Group the list by aisle or by shop with categories, if you want them. Mark the products you buy often as favorites: they are suggested as you type, and one tap adds them.

Share the list with one other Light Phone, if you want: show a code on one phone, scan it with the other, and both keep the same list, categories and favorites. The list is encrypted on the phone before it leaves; the relay it goes through can't read it. No account.

Sharing is off by default. Without it, everything stays on your phone and the tool makes no network request. No tracking.
```

**Changelog de la build** : « Share the list with one other Light Phone. End-to-end encrypted, no account, off by default. »

**Images** : garder les trois captures de la v1.0.0 ; en remplacer une par le code de partage (`captures/submit/4-share-code.png`) si Light accepte la mise à jour des images. Les autres écrans du partage sont dans `captures/s10/`.

### Checklist v1.1.1

- [x] SDK à jour avec `upstream` (0.4.7)
- [x] `lighttool.toml` : `versionName = "1.1.1"`, `versionCode = 3`, `serverPackage = "com.lightos"`
- [x] README : partage, chiffrement, Cloudflare, confidentialité
- [x] Relais déployé le 2026-12-18 sur le compte Cloudflare de Gauthier : `https://shoppinglist-relay.shoppinglist-relay.workers.dev` (`RELAY_URL` dans `share/Relay.kt`)
- [x] Test à deux sur le LP3 avec l'émulateur, via le relais déployé, validé par Gauthier le 2026-12-18 (GAU-636) : appairage par QR, synchro dans les deux sens, modif hors ligne envoyée au retour du réseau, STOP
- [x] Captures du partage dans `captures/s10/` et `captures/submit/4-share-code.png`
- [x] PR #6 à #10 fusionnées (accord Gauthier, 2026-12-18)
- [x] Tag `v1.1.0` poussé (accord Gauthier, 2026-12-18)
- [x] Relais redéployé le 2026-12-18 avec les listes effacées en 410 (GAU-639)
- [x] Test de STOP sur le LP3, validé par Gauthier le 2026-12-18 (GAU-639)
- [ ] PR #11 et #12 fusionnées (accord Gauthier)
- [ ] Tag `v1.1.1` poussé (accord Gauthier)
- [ ] Build soumise sur le dashboard, ref `v1.1.1` (Gauthier)

---

## v1.0.0

## Conditions d'acceptation (TOOL_GUIDELINES.md)

- **Intentionnalité** : objectif clair, usage volontaire. Shopping List : une liste finie, pas de notification, pas de rappel.
- **Vie privée** : aucune analytics, aucun suivi, aucune collecte. Rien ne sort de l'appareil (aucune requête réseau), dit dans le README et la description.
- **Pas de publicité.**
- **Open source** : dépôt GitHub **public** obligatoire ; Light construit et signe depuis un commit public et archive la source.
- **SDK** : Light SDK 0.4.4, dernière version (`upstream` vérifié le 2026-12-14). Aucune permission déclarée ; l'APK liste `INTERNET` à cause des dépendances du SDK, dit dans le README.
- **Design** : composants de l'UI kit LightOS, sobriété. Le clavier de l'écran d'ajout est le clavier LP3 embarqué du SDK (`LightEmbeddedLp3Keyboard`), seul moyen d'avoir les suggestions au fil de la frappe : à signaler à Light si la revue pose la question.
- **Longévité** : tout est local.
- **Légal** : pas de marque ni de logo tiers.

## Contraintes techniques du build Light

- Fichiers lus par le build server : `gradle.properties` (`sdkVersion=0.4.4`), `tool/lighttool.toml`, `tool/build.gradle.kts`, `tool/src/main/`.
- `id` : `com.gauthierhien.shoppinglist` (définitif). `label` : « Shopping List ».
- `versionName = "1.0.0"`, `versionCode = 1`.
- `serverPackage = "com.lightos"` dans le commit soumis.

## Fiche du tool sur le dashboard

**Nom** : Shopping List

**Genre** : Productivity

**Description** (texte brut, moins de 1000 caractères) :

```
A shopping list. What is left to buy stays at the top; tap a product to check it off and it moves down, struck through. CLEAR removes everything you bought in one tap.

Group the list by aisle or by shop with categories, if you want them: create, rename and reorder them, set a default one, or pick one as you add a product. Without categories, it stays a single list.

Mark the products you buy often as favorites. As you type, matching favorites are suggested with their category, and one tap adds them. Products already on the list are flagged, so nothing gets added twice.

Everything stays on your phone, in the tool's folder, included in Tool Manager backups. No account, no network access, no tracking.
```

**Images** (3 au maximum, 1080 × 1240, dans `captures/submit/`, exclu de git) :

1. `1-list.png` : la liste groupée par catégories.
2. `2-add.png` : l'écran d'ajout, suggestions de favoris pour « ba ».
3. `3-purchased.png` : la fin de la liste, produits achetés cochés et barrés.

**Changelog de la build** : « First release. »

## Démarche sur le dashboard

1. Rendre le dépôt `gauthierhien/shoppinglist-app-lightos` public (accord de Gauthier requis). `device/` et `captures/` sont exclus de git ; les branches de travail (spike, S1 à S3) deviennent visibles aussi.
2. Poser le tag `v1.0.0` sur le commit de main à soumettre et le pousser (accord de Gauthier requis).
3. [dashboard.thelightphone.com](https://dashboard.thelightphone.com/) : Manage Custom Tools → Submit New Tool : URL du dépôt ; le nom de package est lu sur la branche par défaut et ne peut plus changer.
4. Description, genre, images ci-dessus. Gauthier dépose les images lui-même.
5. Page du tool → Submit build : ref `v1.0.0`, changelog « First release. ».
6. Attendre la build ; en cas d'erreur, « view details » puis « retry build ».
7. Revue par l'équipe Light, retours par e-mail (tools@thelightphone.com).
8. Publication sur [tools.thelightphone.com](https://tools.thelightphone.com/).

## Après publication

- Le build de dev installé sur le LP3 (clé SDK) et le build signé par Light partagent l'id mais pas la signature : désinstaller la version de dev avant d'installer depuis la Tool Library (API Tool Manager, avec l'accord de Gauthier). La liste du téléphone est dans le dossier du tool : la sauvegarder d'abord via le Tool Manager.
- Quitter et relancer le Tool Manager du téléphone pour qu'il voie le dossier du tool.

## Checklist de soumission

- [x] SDK à jour avec `upstream` (0.4.4, vérifié le 2026-12-14), build release propre en local (`./gradlew :tool:assembleRelease`)
- [x] `lighttool.toml` : `versionName = "1.0.0"`, `versionCode = 1`, `serverPackage = "com.lightos"`
- [x] Test complet sur le LP3, validé par Gauthier le 2026-12-14 (GAU-606)
- [x] README public : description, données locales, aucune donnée ne sort, licence
- [x] Captures 1080 × 1240 dans `captures/submit/`
- [x] Description et genre prêts (ci-dessus)
- [ ] Dépôt public (accord Gauthier)
- [ ] Tag `v1.0.0` poussé (accord Gauthier)
- [ ] Tool créé sur le dashboard, images ajoutées, build soumise (Gauthier)
- [ ] Version approuvée et visible sur tools.thelightphone.com
