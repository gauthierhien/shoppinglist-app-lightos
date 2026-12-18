# Shopping List pour LightOS : spec v1

Tool Light Phone III : une liste de courses unique. En haut les produits à acheter, regroupés par catégorie si l'utilisateur en a créé, en bas les produits achetés, cochés et barrés. Des favoris, proposés pendant la saisie, distinguent l'outil d'une simple liste de tâches. Interface en anglais (US), seule langue de LightOS. Id `com.gauthierhien.shoppinglist`, libellé « Shopping List » (« shoppinglist » partout en interne : dossier, dépôt, code, dossier de données).

Principe : esprit LightOS, l'essentiel bien fait, rien de superflu.

Linear : projet « Shopping List App LightOS » (P-GAU-30). Spike GAU-602, stories GAU-603 (S1 MVP liste) à GAU-607 (S5 soumission), backlog GAU-608 et GAU-609. Origine : le draft iOS `~/Projects/groceries-app` (jamais publié).

Le spike GAU-602 (branche `spike/autocomplete`, PR #1 fermée sans fusion, gardée comme référence) a tranché le 13 décembre 2026 : Gauthier retient la variante A (suggestions sous le champ) pour l'ajout et le champ `Favorite: ON / OFF` de la fiche produit pour les favoris.

## 1. Périmètre

Dans la v1 :

- Une seule liste : produits à acheter en haut, produits achetés en dessous, cochés et barrés.
- Ajouter (vue dédiée, saisie à la chaîne), renommer, cocher, décocher, supprimer un produit.
- Vider d'un coup tous les produits achetés (sans confirmation).
- Catégories optionnelles (rayon, boutique), gestion simple : créer, renommer, réordonner, supprimer. Changer la catégorie d'un produit, avec création de catégorie à la volée. Une catégorie par défaut optionnelle pour l'ajout.
- Favoris : un produit de la liste peut être marqué favori (avec sa catégorie). Les favoris sont proposés en auto-complétion pendant la saisie. Gérer les favoris (renommer, catégorie, supprimer).
- Stockage local, sauvegardé et restauré par le Tool Manager.

Hors v1 (réponses de Gauthier aux points 14, 19 et 20 du draft iOS) : réordonner les produits à la main, effacement automatique des achetés, synchronisation (arrive en v1.1, section 6), ajout de favoris en lot, quantités et unités, listes multiples, notifications, réseau. Aucune permission Android.

Backlog (nice to have) : partage de la liste en texte (GAU-608), partage par QR code entre deux Light Phone (GAU-609).

## 2. Modèle de données

Un produit (`Item`) :

| Champ | Type | Règle |
|---|---|---|
| `id` | UUID (texte) | Généré à la création. |
| `name` | texte | Obligatoire, espaces de bord et doubles espaces retirés, une ligne. |
| `categoryId` | UUID ou null | null = sans catégorie (affiché dans « Other »). Une catégorie supprimée remet ses produits à null. |
| `purchased` | booléen | `false` à la création. |
| `purchasedAt` | instant ou null | Renseigné quand le produit est coché, remis à null quand il est décoché. |

Une catégorie (`Category`) : `id`, `name` (obligatoire, unique sans tenir compte de la casse). L'ordre des catégories est celui du tableau enregistré. Réglage `defaultCategoryId` (UUID ou null), enregistré dans le même fichier.

Un favori (`Favorite`) : `id`, `name` (unique sans tenir compte de la casse), `categoryId` (ou null), `lastUsedAt` (dernier ajout à la liste depuis ce favori, ordonne les suggestions).

Comparaison des noms : sans tenir compte de la casse ni des espaces de bord. « Other » n'est pas une catégorie enregistrée : c'est le titre de la section des produits sans catégorie.

Stockage : `files/shared/shoppinglist/list.json` via `LightFileShare.writeBytes` (écriture atomique), visible et sauvegardé par le Tool Manager (dossier `shoppinglist`). Un seul fichier pour les trois collections, avec un champ `version: 1`. Un fichier illisible est renommé `list.json.bad` et le tool repart vide, comme To-do et Subscriptions. Après une restauration, `onToolManagerDataUpdate` recharge les données.

## 3. Règles

- **Ajout** : le produit va à la fin des produits à acheter (de sa section). Un nom vide est refusé.
- **Pas de doublon** : ajouter un nom déjà présent parmi les produits à acheter ne fait rien (message « X is already on the list »). Ajouter un nom présent parmi les achetés le décoche et le remet à la fin des produits à acheter (« X is back on the list »).
- **Catégorie à l'ajout** : celle choisie sur l'écran d'ajout, sinon celle du favori de même nom, sinon la catégorie par défaut si elle est réglée, sinon aucune (« Other »).
- **Favori utilisé** : ajouter un produit qui a un favori de même nom met à jour `lastUsedAt`, et le nom du produit reprend la graphie du favori.
- **Cocher** : le produit passe en tête des achetés (le dernier acheté en premier). Les achetés ne sont pas regroupés par catégorie.
- **Décocher** : le produit revient à la fin des produits à acheter de sa section.
- **Renommer** : le nom est remplacé ; un nom vide est refusé et l'ancien gardé.
- **Supprimer** : le produit disparaît, après confirmation.
- **Vider les achetés** : tous les achetés disparaissent d'un toucher, sans confirmation (point 10 validé par Gauthier, comme le draft iOS). Les favoris ne sont jamais touchés.
- **Sections** : tant qu'aucune catégorie n'existe, la liste est simple, sans en-tête. Dès qu'une catégorie existe, les produits à acheter sont regroupés par catégorie dans l'ordre des catégories, les produits sans catégorie dans « Other » en dernier. Une catégorie sans produit à acheter n'affiche pas de section.
- **Favori ON / OFF** : marquer un produit favori crée un favori de même nom avec la catégorie du produit. Le démarquer supprime ce favori, sans toucher au produit.
- **Supprimer une catégorie** : après confirmation, ses produits et ses favoris passent sans catégorie.

## 4. Écrans

Composants natifs du SDK en priorité (`LightTopBar`, `LightBottomBar`, `LightText`, `LightIcon`, `LightScrollView`, `LightTextField`), libellés de barre en CAPITALES, pas d'appui long ni de balayage, pas d'animation, molette laissée au système. LightOS n'a pas de boîte de dialogue : les confirmations sont des écrans à part (`ConfirmScreen` de To-do). BACK en haut à gauche et glissement vers la droite pour revenir.

### 4.1 Liste (écran initial)

- `LightTopBar` : titre « Shopping List ».
- Ligne : à gauche `SELECT_OFF` (à acheter) ou `SELECT_ON` (acheté), toucher l'icône coche ou décoche. À droite le nom ; un acheté est en `strikethrough = true, lighten = true`. Toucher le nom ouvre la fiche produit.
- En-têtes de section en petites capitales grisées (nom de catégorie, « OTHER », « PURCHASED »).
- `LightBottomBar`, disposition choisie par Gauthier : à gauche l'engrenage (icône `SETTINGS`, réglages : catégories et favoris), au centre `CLEAR` (seulement s'il y a des achetés), à droite `+` (icône `ADD`).
- Vide : « Nothing to buy. » puis « You are fulfilled. » en gris sur la ligne suivante, repris du draft iOS (point 13).

### 4.2 Ajout

- Vue dédiée, pas de feuille : titre « Add Product », champ en haut, clavier ouvert d'emblée.
- Retour (touche Entrée) ou `ADD` ajoute le produit, vide le champ et garde le clavier pour le suivant. Une ligne de message confirme (« Added Milk to Dairy »). `DONE` revient à la liste.
- « Category: … » sous le champ ouvre le sélecteur de catégorie (« Automatic » par défaut : règle de la section 3).
- Clavier : `editText` confie la saisie à l'app clavier LightOS, qui ne rend le texte qu'à la validation ; le tool ne voit pas la frappe. L'auto-complétion impose donc le clavier LP3 embarqué du SDK (`LightEmbeddedLp3Keyboard`). Rendu et haptique à vérifier sur le LP3 (S4). Décision de Gauthier le 14 décembre 2026, après essai sur le LP3 : on garde le clavier embarqué et la disposition actuelle (`DONE` à gauche, `ADD` à droite). Le clavier système, avec Back en haut à gauche et `ADD` en haut à droite, est écarté parce qu'il ne transmet pas le texte au fil de la frappe.

### 4.3 Fiche produit et catégories

- Fiche produit : titre « Product », champs `Name` (ouvre `editText`), `Category` (ouvre le sélecteur), `Favorite: ON / OFF` (toucher bascule). Barre : `CHECK` / `UNCHECK` et `TRASH` (confirmation « Delete this product? »).
- Sélecteur de catégorie : « Other » (ou « Automatic » depuis l'ajout), les catégories, puis « New Category » qui ouvre `editText` et choisit la catégorie créée.
- Écran Categories, volontairement simple : liste des catégories, `+` pour en créer une, toucher pour renommer ou supprimer, mode réorganisation avec flèches `UP` / `DOWN`. En tête, le champ `Default category` (« None » par défaut) : catégorie appliquée à l'ajout quand ni l'écran d'ajout ni un favori n'en donnent une. Supprimer cette catégorie remet le réglage à « None ».

### 4.4 Confirmations

- Supprimer un produit : « Delete this product? », barre `CANCEL` / `DELETE`.
- Supprimer une catégorie : « Delete this category? Its products move to Other. », barre `CANCEL` / `DELETE`.

### 4.5 Favoris

- Écran Favorites : liste des favoris par nom, toucher ouvre la fiche du favori (`Name`, `Category`, `TRASH`). Pas d'ajout en lot : on crée un favori depuis la fiche d'un produit.

### 4.6 Auto-complétion

- Variante A, retenue par Gauthier : jusqu'à 4 suggestions sous le champ, mises à jour à chaque touche. Pas de complétion inline ni de liste des favoris avant la saisie (variantes B et C écartées).
- Règles communes : correspondance sans casse, les noms qui commencent par la saisie d'abord, puis ceux qui la contiennent, puis par usage récent. Les favoris déjà parmi les produits à acheter ne sont pas proposés ; les produits déjà dans la liste qui correspondent sont signalés en grisé « on the list ». Toucher une suggestion ajoute le produit aussitôt.

## 5. Critères d'acceptation

- Un produit ajouté apparaît à la fin de sa section ; un nom blanc n'ajoute rien ; un doublon ne crée rien et l'écran le signale.
- Un produit acheté ressaisi revient dans les produits à acheter.
- Cocher un produit le place en tête des achetés, coché et barré ; le décocher le remet dans sa section.
- Dès qu'une catégorie existe, les produits sans catégorie apparaissent sous « Other ».
- `CLEAR` n'apparaît que s'il y a des achetés et ne supprime qu'eux, sans confirmation.
- Taper le début d'un favori le propose ; le toucher l'ajoute avec la catégorie du favori.
- `Favorite: ON` sur une fiche produit fait apparaître ce produit dans les suggestions ; `OFF` le retire.
- Les données survivent à la fermeture du tool et à une sauvegarde puis restauration par le Tool Manager.
- Un `list.json` illisible est renommé `.bad` et le tool démarre vide.
- Le tool fonctionne en mode avion et ne demande aucune permission.
- Aucun tiret cadratin dans l'interface, la doc ou le code.

## 6. Partage à deux (v1.1, stories GAU-632 à GAU-636)

Décision de Gauthier du 17 décembre 2026 : deux Light Phone partagent la même liste par un relais gratuit sur Cloudflare (Worker et Durable Object SQLite, plan Workers Free sans carte bancaire), la liste est chiffrée de bout en bout (AES-256-GCM), l'appairage se fait par QR code, sans compte. Le partage est désactivé par défaut ; sans appairage, le tool ne fait aucune requête réseau et la liste locale marche toujours.

### 6.1 Données synchronisables (S6, GAU-632)

Le fichier passe en `version: 2`. Une liste v1 (Shopping List 1.0.0) est migrée au chargement sans perte, dans le même ordre, et réécrite en v2 à la première modification. Une app 1.0.0 relit un fichier v2 (champs inconnus ignorés).

- Horloges en millisecondes depuis 1970, issues d'une horloge hybride : chaque modification prend `max(maintenant, plus grande horloge vue + 1)`, si bien qu'une modification faite après avoir reçu celle de l'autre téléphone gagne même si les deux horloges sont décalées. `clock` garde la plus grande valeur vue.
- Produit : `nameAt`, `categoryAt`, `stateAt` (coché ou non) et `listedAt` (moment où il est passé en fin des produits à acheter, ce qui donne leur ordre). Les achetés sont rangés par `stateAt` décroissant. Son `updatedAt` est la plus grande de ces valeurs.
- Catégorie et favori : `updatedAt` (nom, et catégorie pour un favori). `lastUsedAt` d'un favori prend la plus récente des deux valeurs.
- Ordre des catégories : `categoriesOrderAt`, daté quand une catégorie est déplacée (pas à la création).
- Suppressions : `deleted`, liste de `{id, deletedAt}` commune aux produits, catégories et favoris (identifiants UUID), purgée après 30 jours.
- `defaultCategoryId` reste propre à chaque téléphone et n'est jamais partagé.

Les objets de logique ne savent rien de la synchro : le dépôt date la différence entre l'état avant et après chaque modification locale (`Sync.stamp`).

Fusion (`Sync.merge`, fonction pure, même résultat quel que soit le côté) :

- Produits : le dernier écrit gagne champ par champ (nom, catégorie, coché, position). Un nom renommé sur un téléphone et coché sur l'autre garde les deux changements.
- Catégories et favoris : le dernier écrit gagne élément par élément. L'ordre des catégories est celui du téléphone qui en a déplacé une en dernier, suivi des catégories qu'il ne connaît pas encore.
- Suppression : elle l'emporte sur les modifications antérieures et perd face aux modifications postérieures (le produit revient, modifié).
- Doublons créés en même temps sur les deux téléphones : un seul produit à acheter par nom (celui listé en premier), une seule catégorie par nom (les références de l'autre la suivent), un seul favori par nom.
- Un produit ou un favori rangé dans une catégorie supprimée sur l'autre téléphone passe dans « Other ».
- Une restauration par le Tool Manager pendant un partage est fusionnée comme une modification ancienne : l'état partagé l'emporte sur ce qui a changé depuis.

### 6.2 Relais (S7, GAU-633)

Dossier `relay/` : Worker Cloudflare en TypeScript, un Durable Object SQLite par liste partagée, plan Workers Free. Le relais garde pour chaque liste un blob opaque (la liste chiffrée), un numéro de révision, le hash SHA-256 du jeton d'accès et la date de dernière écriture. Rien d'autre, et aucun log.

- `GET /v1/lists/{listId}` renvoie `{rev, blob}`. `PUT` avec `If-Match: rev` (ou `If-None-Match: *` pour créer) renvoie la nouvelle `rev`, ou une 409 avec la liste actuelle quand la rev est obsolète : le téléphone fusionne et réessaie sans requête de plus. `DELETE` supprime la liste et laisse pendant 180 jours une trace sans contenu : `GET` et `PUT` répondent alors 410, même pour recréer la liste (S11, GAU-639). 404 veut dire liste expirée : le téléphone la recrée.
- Jeton `Authorization: Bearer`, dérivé de la clé partagée par HMAC sur le téléphone ; le relais n'en garde que le hash, fixé à la création.
- Limites : blob de 64 Kio, 60 requêtes par minute et 2 000 par jour et par liste, liste supprimée après 180 jours sans écriture.
- Détail de l'API, tests et déploiement : `relay/README.md`.


### 6.3 Appairage et chiffrement (S8, GAU-634)

- Un code de partage contient l'identifiant de la liste (16 octets aléatoires) et une clé AES-256 (32 octets aléatoires), sous la forme `shoppinglist://v1?id=…&k=…` en base64url. Il est affiché en QR (zxing core) et lu avec `LightQrCodeScanner`. Pas de compte, pas d'e-mail, pas de numéro.
- Le jeton envoyé au relais est un HMAC-SHA256 de la clé : le relais ne voit jamais la clé.
- La liste partagée est sérialisée en JSON compact sans la catégorie par défaut (propre à chaque téléphone), compressée en gzip, puis chiffrée en AES-256-GCM (nonce aléatoire de 12 octets, identifiant de liste en données associées). Format : octet de version 1, nonce, texte chiffré avec son tag de 128 bits.
- Settings affiche « Sharing: Off » par défaut. L'écran Sharing propose, dans la barre du bas, SHOW CODE (crée la liste sur le relais au premier affichage) et SCAN (scan du code). Le téléphone qui scanne fusionne sa liste avec la liste partagée : rien n'est perdu de part et d'autre.
- Partage actif : l'écran Sharing montre l'état (« Up to date, 10:17 PM », « Offline, changes kept », « Unavailable right now », « Not found on the relay »), et dans la barre du bas SHOW CODE pour un nouvel appairage et STOP, avec confirmation. STOP (« Stop sharing on both phones? Each phone keeps its copy, and the code stops working. ») efface la liste du relais puis oublie le code : le partage s'arrête sur les deux téléphones, chacun garde sa copie, et le code ne marche plus, même s'il a fuité. Il demande le réseau ; hors ligne, le partage continue et « Sharing needs a connection. » s'affiche. L'autre téléphone reçoit 410 à sa prochaine synchro : il ne recrée jamais la liste, oublie le code et repasse tout seul à « Sharing: Off », avec sa copie. La liste affiche « Sharing was stopped on the other phone. » pendant cette visite seulement (la ligne disparaît dès qu'on quitte le tool), et l'écran Sharing le rappelle au-dessus de SHOW CODE et SCAN (S11, GAU-639, demande de Gauthier : pas de ligne qui reste indéfiniment).
- Un code illisible, d'une autre app ou dont la liste n'existe plus sur le relais est refusé avec un message, sans toucher à la liste locale. Le QR porte un avertissement : quiconque le scanne peut voir et modifier la liste.
- Permissions ajoutées : `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA`. Aucune requête réseau tant que le partage est désactivé.

### 6.4 Synchronisation (S9, GAU-635)

- Quand le tool parle au relais : à l'ouverture de la liste et à chaque retour au premier plan (une seule lecture par tranche de 30 s, pour ne pas relire en passant d'un écran à l'autre), environ 2 s après la dernière modification (les modifications rapprochées partent en une requête), et au retour du réseau quand des modifications attendent. Jamais de polling.
- Cycle : après une modification, envoi direct avec `If-Match` (une requête si personne d'autre n'a écrit) ; en cas de 409, fusion avec la copie renvoyée et nouvel essai, une fois. À l'ouverture : lecture, fusion, envoi seulement si la fusion apporte quelque chose au relais. Ordre de grandeur : une lecture par ouverture et une écriture par série de modifications, soit bien moins de 30 requêtes par jour et par téléphone.
- Hors ligne ou relais indisponible : les modifications restent marquées en attente et une seule tâche `LightWork` (`share-sync`) les envoie. Elle vérifie le réseau elle-même (`LightWork` n'expose pas de contrainte réseau) et demande à être relancée, avec un délai croissant, tant qu'elles n'ont pas pu partir. Elle s'arrête dès que rien n'attend.
- États discrets, en une ligne grise en haut de la liste et seulement en cas de problème : « Offline. Your changes will be shared later. », « Offline. The list may not be up to date. », « Sharing is unavailable right now. », « Sharing stopped working. See Settings. », et une seule fois « Sharing was stopped on the other phone. ». L'écran Sharing donne le détail.
- Sans partage, aucune de ces étapes ne fait de requête. La liste locale marche toujours, réseau ou pas.
