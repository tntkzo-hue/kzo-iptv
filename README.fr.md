<p align="center">
  <img src="logo/out/kzo-banner-1280x720.png" alt="Kzo IPTV" width="640">
</p>

# Kzo IPTV

Un petit lecteur IPTV, sans dépendance, pour **Android TV** (conçu et testé sur une NVIDIA SHIELD) et pour **téléphones Android**.
Il dialogue avec une API compatible [Xtream Codes](https://xtream-ui.org/) (ou lit une **liste M3U**) et affiche films, séries, chaînes en direct et guide des programmes,
avec une mise en page qui s'adapte à l'appareil : une grille à la télécommande sur TV, une liste tactile sur téléphone.

> English: [README.md](README.md)

## Important : c'est un lecteur, pas un service

Kzo IPTV **ne fournit, n'héberge, ne vend ni ne référence aucune chaîne, liste, film ou abonnement.** C'est un lecteur vide :
tu y saisis l'adresse et les identifiants d'un service **que tu as légalement le droit d'utiliser**. L'auteur n'est lié à aucun
fournisseur IPTV et n'encourage pas l'usage de flux non autorisés. Tu es responsable de ce que tu regardes.

## Fonctionnalités

- Onglets **Films, Séries, En direct** : catégories, recherche, tri (défaut, A–Z, ajout récent, date de sortie), grille d'affiches.
- **Guide des programmes (EPG)** en 4e onglet : grille horaire sur TV (flèches, OK pour regarder, OK long pour mettre la chaîne en favori),
  liste « en ce moment / ensuite » avec progression sur téléphone. Les données qui se chevauchent chez les fournisseurs (coupures pub, émissions découpées) sont fusionnées en une frise propre.
- **Zapping en direct** : Haut/Bas change de chaîne dans le lecteur intégré (balayage sur téléphone) ; les erreurs et les chaînes muettes restent affichées au lieu de tout fermer.
- **Favoris**, liste **Reprendre**, **épisodes vus** (appui long pour basculer ; la liste s'ouvre après le dernier vu).
- **Fiches** : affiche, synopsis, note, durée ; synopsis français, distribution et dates de sortie via [TMDB](https://www.themoviedb.org/) si tu fournis un jeton.
- **Préférences**
  - plusieurs **comptes**, un seul actif, avec un **diagnostic** qui distingue un problème de réseau, de serveur ou de compte ;
  - **filtres** : afficher toutes les catégories du fournisseur, filtrer par langue et catégorie par catégorie ;
  - **contrôle parental** : un code à 4 chiffres qui verrouille l'écran Préférences.
- **Lecture** : films et séries s'ouvrent dans [VLC](https://www.videolan.org/vlc/) (tampon, avance rapide, sous-titres, pistes audio) ; le direct utilise le lecteur intégré avec repli sur VLC.
- **Interface adaptative** : un seul APK choisit la mise en page TV (appareils « leanback ») ou téléphone (petits écrans tactiles), en portrait et en paysage.
- Ni publicité, ni statistiques, ni bibliothèque tierce, ni Gradle.

## Captures

Maquette du guide (données d'exemple ; ouvre [`docs/epg-guide-mockup.html`](docs/epg-guide-mockup.html) dans un navigateur pour l'essayer) :

<p align="center">
  <img src="docs/images/epg-guide-tv-mockup.png" alt="Maquette du guide TV" width="720"><br>
  <img src="docs/images/epg-guide-phone-mockup.png" alt="Maquette du guide téléphone" width="260">
</p>

## Prérequis

- Android 11 (API 30) ou plus récent.
- [VLC pour Android](https://play.google.com/store/apps/details?id=org.videolan.vlc) pour les films et séries.
- Ton propre compte Xtream Codes (adresse du serveur, identifiant, mot de passe) **ou** l'adresse d'une liste M3U.

## Téléchargement

Un APK propre, prêt à installer (sans compte ni réglage), est joint à chaque
[release](https://github.com/tntkzo-hue/kzo-iptv/releases/latest). Il est signé avec une clé de debug : une version signée avec une autre clé ne pourra pas le mettre à jour sur place.

## Compilation

Pas de Gradle : l'appli se compile avec les outils en ligne de commande du SDK Android.

1. Installe un **JDK 11+** (`javac`, `jar` et `keytool` dans le `PATH`) et le **SDK Android** (build-tools et une plateforme).
2. Dans PowerShell sous Windows :

   ```powershell
   ./build.ps1
   ```

   Le script prend les build-tools et la plateforme les plus récents (définis `ANDROID_HOME` si le SDK n'est pas à l'emplacement par défaut),
   crée un `debug.keystore` local au premier lancement (ignoré par git) et produit `iptv.apk`.
3. Installe-le : `adb install -r iptv.apk`

Garde le même `debug.keystore` d'une compilation à l'autre, sinon Android refusera de mettre à jour une copie déjà installée.

## Premier lancement

L'appli demande une adresse de serveur, un identifiant et un mot de passe, ou à la place une **adresse M3U** (et, facultativement, un jeton TMDB).
Avec une liste M3U, les catégories viennent de `group-title` ; les entrées sont classées en films, séries (regroupées par `SxxExx` ou une URL `/series/`) et chaînes en direct ; il n'y a pas de guide des programmes.
Le bouton **Tester** vérifie le compte avant l'enregistrement. Les identifiants restent sur l'appareil (voir [Confidentialité](#confidentialité)).

## Jeton TMDB (facultatif)

Kzo IPTV peut récupérer des synopsis en français, la distribution, les réalisateurs et les dates de sortie exactes auprès de [TMDB](https://www.themoviedb.org/).
Aucune clé n'est incluse dans l'appli : chaque utilisateur apporte la sienne, gratuite pour un usage personnel et non commercial.

1. Crée un compte gratuit sur [themoviedb.org](https://www.themoviedb.org/) et demande une clé d'API (**Paramètres, API**).
2. Copie le **jeton d'accès en lecture à l'API** (« API Read Access Token ») : le long, pas la petite *clé d'API*.
3. Colle-le dans le champ *Jeton TMDB* de l'écran de compte (**Préférences, Comptes**). Il est commun à tous tes comptes.

Sans jeton, tout fonctionne : l'appli se rabat sur l'année du titre et sur le résumé du fournisseur.
Le jeton reste sur ton appareil et n'est envoyé qu'à TMDB. Ne le publie jamais.

## Commandes

| | Télécommande (TV) | Tactile (téléphone) |
|---|---|---|
| Se déplacer | Croix directionnelle | Défilement |
| Ouvrir / lire | OK | Toucher |
| Favori | OK maintenu sur une affiche | Appui long |
| Zapper en direct | Haut / Bas dans le lecteur | Balayage haut / bas |
| Direct vers VLC | Menu | Appui long |
| Guide | Gauche / Droite : programme, Haut / Bas : chaîne, OK : regarder, OK long : chaîne favorite | Toucher une chaîne pour sa journée |

## Organisation du projet

```
src/local/shieldbox/iptv/   toute l'appli (framework Android, Java 11)
  MainActivity, DetailActivity, PlayerActivity   navigation, fiches, lecteur direct
  GuideActivity, GuideGrid, Epg                  guide (grille canvas sur TV, liste sur téléphone)
  PrefsActivity, Accounts, Filters, Parental     préférences
  Api, M3u, Dates, Info                          clients Xtream, M3U et TMDB
res/                        icône et bannière TV
logo/                       le logo, dessiné avec React et exporté en SVG/PNG
docs/                       maquettes de conception
build.ps1                   script de compilation sans Gradle
```

Le paquet Java s'appelle encore `local.shieldbox.iptv`, un nom historique conservé pour que les installations existantes gardent leurs données.

## Confidentialité

- Les identifiants, favoris, historique et réglages sont stockés **sur ton appareil**. Rien n'est envoyé ailleurs qu'au fournisseur
  que tu configures et, si tu ajoutes un jeton, à TMDB.
- Le compte est enregistré en clair dans `config.json`, dans le dossier externe de l'appli
  (`Android/data/local.shieldbox.iptv/files/`), lisible par quiconque a un accès USB à l'appareil déverrouillé. N'utilise pas un appareil partagé.
- Le code parental ne protège que l'écran Préférences ; ce n'est pas une barrière de sécurité.

## Pas encore fait

- Replay des programmes passés : les données existent (`has_archive`), l'adresse de lecture reste à tester.
- Guides XMLTV hors API Xtream (donc pas de guide avec une liste M3U).
- Une fiche Play Store : l'appli cible l'API 30 et est signée avec une clé de debug, ce que le Store refuse.

## Crédits

Ce produit utilise l'API TMDB mais n'est ni approuvé ni certifié par TMDB.
La lecture s'appuie sur VLC pour Android. Les polices de la maquette viennent de Google Fonts (Roboto).

## Licence

[MIT](LICENSE). Voir [CONTRIBUTING.md](CONTRIBUTING.md) et [SECURITY.md](SECURITY.md).
