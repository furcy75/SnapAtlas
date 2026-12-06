<p align="center">
  <img src="docs/icon.png" alt="SnapAtlas Icon" width="144" />
</p>

<h1 align="center">SnapAtlas</h1>

<p align="center">
  <strong>Transformez les coordonnées GPS de vos photos en favoris Google Maps, jour après jour.</strong><br/>
  <em>Turn your photo GPS coordinates into Google Maps favorites, day by day.</em>
</p>

<p align="center">
  <a href="https://github.com/furcy75/SnapAtlas/releases/latest">
    <img src="https://img.shields.io/github/downloads/furcy75/SnapAtlas/total?style=for-the-badge&logo=android&logoColor=white&label=T%C3%A9l%C3%A9chargements&color=1B5E20" alt="Total Downloads" />
  </a>
  <a href="https://github.com/furcy75/SnapAtlas/releases/latest">
    <img src="https://img.shields.io/github/v/release/furcy75/SnapAtlas?style=for-the-badge&label=Version&color=1565C0" alt="Latest Release" />
  </a>
  <a href="https://github.com/furcy75/SnapAtlas/actions/workflows/build-apk.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/furcy75/SnapAtlas/build-apk.yml?style=for-the-badge&logo=githubactions&logoColor=white&label=Build%20APK" alt="Build APK" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/github/downloads/furcy75/SnapAtlas/latest/total?label=Derniere%20Release&color=2E7D32" alt="Latest Release Downloads" />
  <img src="https://img.shields.io/badge/Langues-10%20langues-EF6C00" alt="10 Languages" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="MIT License" />
  </a>
</p>

---

## Présentation

**SnapAtlas** est une application Android open-source qui analyse les photos prises lors d'une journée choisie dans votre galerie (en **lecture seule**, sans aucun droit d'écriture), extrait leurs coordonnées GPS (EXIF), recherche **tous les points d'intérêt (POI)** autour de chaque point dans un rayon configurable (**50 m par défaut**) — y compris **en arrière-plan écran éteint** via un Foreground Service —, les classe par catégorie et génère un **rapport Google Maps** prêt pour ajouter facilement vos lieux préférés dans les favoris de votre compte Google Maps.

Un **calendrier de suivi** permet d'identifier en un coup d'œil les journées traitées, en cours ou à faire, tout en purgeant automatiquement la base locale dès qu'une journée est validée.

---

## Télécharger l'APK

Les APK sont générés automatiquement par **GitHub Actions** à chaque mise à jour :

- **Dernière version stable (recommandé)** : rendez-vous dans [**Releases**](https://github.com/furcy75/SnapAtlas/releases/latest) et téléchargez `SnapAtlas-vX.Y.Z.apk`.
- **Builds de développement** : onglet [**Actions**](https://github.com/furcy75/SnapAtlas/actions/workflows/build-apk.yml) → dernier workflow → *Artifacts*.

### Installation sur Android
1. Téléchargez le fichier `.apk` sur votre téléphone (**Android 8.0 / API 26 ou supérieur**).
2. Ouvrez l'APK et autorisez l'installation si demandé.
3. Au premier lancement, accordez l'accès aux **photos** et à leur **localisation EXIF** (`ACCESS_MEDIA_LOCATION`).

---

## Fonctionnalités clés

### 1. Calendrier de suivi à 3 états
| État | Couleur | Comportement en base locale (Room) |
| :--- | :--- | :--- |
| **Non traitée** | Neutre *(point bleu si photos présentes)* | Aucune donnée stockée |
| **En cours / Non validée** | Orange (`⏳`) | Points GPS et POI **conservés en base** pour reprendre plus tard |
| **Traitée / Validée** | Vert (`✓`) | **Tous les points GPS et lieux détaillés sont supprimés** ; seul le statut validé reste sur le calendrier |

### 2. Extraction GPS EXIF & compteurs détaillés
- Lecture complète des tags EXIF GPS (y compris sur Android 10–15 via `MediaStore.setRequireOriginal`).
- Regroupement intelligent des photos prises à proximité (35 m par défaut, configurable).
- Tableau de bord clair par journée :
  - Nombre de **Photos** (et photos avec GPS)
  - Nombre de **Points GPS**
  - Nombre de **Points GPS résolus (`X / Y`)** avec panneau dépliable point par point
  - Nombre total de **POI trouvés**

### 3. Sources de POI ultra-rapides (sans clé API) + option Google Places
- **Rayon configurable** : **50 m par défaut** (réglable de 25 m à 5 km).
- **Photon (Komoot)** + **Wikipédia Geosearch** (+ **Overpass / Nominatim** en renfort) : 100 % gratuit, réponse ~300 ms par point GPS sans clé API.
- **Analyse automatique en arrière-plan (jour par jour, écran éteint)** : Foreground Service Android (`dataSync`) + WakeLock capable d'analyser automatiquement toutes les journées non traitées (du mois affiché ou de toute la galerie) avec notification en direct et bouton *Annuler*.
- **Vue « Par point GPS » avec miniature photo** : visualisez la miniature de la photo prise à chaque point GPS (heure, commune, coordonnées) avec ses POI candidats juste en dessous pour cocher immédiatement le bon lieu, ou basculez en vue **« Par catégorie »**.
- **Lecture seule stricte** : l'application demande uniquement la lecture des photos (`READ_MEDIA_IMAGES` / `READ_MEDIA_VISUAL_USER_SELECTED` / `ACCESS_MEDIA_LOCATION`) et bloque explicitement tout droit d'écriture (`WRITE_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` supprimés du manifeste).
- **Google Places API (New)** ou mode **Hybride** disponible en option dans les *Paramètres*.

### 4. Classement par catégorie & sélection libre
Tous les points d'intérêt nommés dans le rayon sont affichés et classés en 6 catégories avec recherche texte et filtres :
- 🏛️ **Musées & Culture**
- 🏰 **Patrimoine & Monuments**
- 🥾 **Randonnée & Nature**
- 🏘️ **Villes & Villages**
- 🍽️ **Restauration & Hébergement**
- 📍 **Loisirs & Autres POI**

Vous cochez uniquement les bons lieux pour votre rapport.

### 5. Rapport Google Maps & exports
- Bouton **« Ouvrir dans Google Maps »** sur chaque lieu pour ouvrir directement la fiche dans Google Maps et cliquer sur **Enregistrer** (avec cases à cocher et barre de progression).
- Partage / export classé par catégorie :
  - **Texte avec liens cliquables Google Maps** (Keep, Email, WhatsApp, Notes…)
  - **HTML autonome** interactif
  - **KML** structuré en dossiers par catégorie (import en 1 clic dans **Google My Maps**)

---

## Multilingue (10 langues)

SnapAtlas détecte automatiquement la langue du système et propose également un sélecteur de langue intégré dans les **Paramètres** (y compris pour les résultats Wikipédia, Nominatim et Google Places) :

| | Langue | Code | | Langue | Code |
| :---: | :--- | :---: | :---: | :--- | :---: |
| 🇫🇷 | Français | `fr` | 🇵🇹 | Português | `pt` |
| 🇬🇧 | English | `en` | 🇳🇱 | Nederlands | `nl` |
| 🇪🇸 | Español | `es` | 🇯🇵 | 日本語 | `ja` |
| 🇩🇪 | Deutsch | `de` | 🇨🇳 | 简体中文 | `zh-CN` |
| 🇮🇹 | Italiano | `it` | 🇸🇦 | العربية *(RTL)* | `ar` |

---

## Workflow de l'application

```mermaid
flowchart LR
    A[Calendrier] --> B[Choix d'un jour]
    B --> C[Extraction EXIF GPS]
    C --> D[Recherche POI<br/>OSM + Wikipédia / Google]
    D --> E[Sélection par catégorie<br/>Sauvegardé en base Room]
    E --> F[Rapport Google Maps<br/>Liens / HTML / KML]
    F -->|Valider| G[Points supprimés en base<br/>Jour marqué Vert ✓]
    F -->|Plus tard| H[Points conservés en base<br/>Jour marqué Orange ⏳]
```

---

## Stack technique

- **Kotlin 2.0** • **Jetpack Compose** • **Material 3** • **Navigation Compose**
- **Room** (transactions atomiques de sauvegarde & purge) • **DataStore Preferences**
- **MediaStore** & **AndroidX ExifInterface**
- **OkHttp** (Overpass API, Nominatim, Wikipédia Geosearch, Google Places API New)
- **GitHub Actions** (tests unitaires JUnit + compilation et publication automatique de l'APK)

---

## Compiler localement & publier une Release

Prérequis : **JDK 17** et **Android SDK (API 35)**.

```bash
# Lancer les tests unitaires
./gradlew testDebugUnitTest

# Compiler l'APK installable
./gradlew assembleDebug
```

Pour déclencher une nouvelle **GitHub Release** avec APK généré automatiquement par [build-apk.yml](.github/workflows/build-apk.yml) :

```bash
git tag v1.1.0
git push origin v1.1.0
```

---

## Licence

Distribué sous licence **MIT** — voir [LICENSE](LICENSE).
