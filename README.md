# Sindry Wallpapers

Des vidéos, des GIF, des images et des scènes animées en fond d'écran, sur n'importe quel
téléphone Android 8.0 ou plus récent. Tout se passe sur le téléphone : aucun PC, aucun compte,
aucune publicité.

*Le nom est provisoire. L'application n'est liée ni à Wallpaper Engine, ni aux autres projets
Sindry.*

<p>
  <img src="docs/accueil-pluie.webp" width="24%" alt="Écran d'accueil avec la scène Pluie sur vitre">
  <img src="docs/accueil-aurore.webp" width="24%" alt="Écran d'accueil avec la scène Aurore">
  <img src="docs/studio.webp" width="24%" alt="Écran principal de l'application">
  <img src="docs/scene.webp" width="24%" alt="Réglages d'une scène">
</p>

## Ce qu'elle fait

| | |
|---|---|
| **Vidéos** | MP4, WebM, MKV… en boucle : vitesse, volume (muet par défaut), extrait à garder |
| **GIF et images** | GIF animés, JPEG, PNG, WebP, HEIC et AVIF selon le téléphone |
| **Scènes animées** | *Pluie sur vitre* et *Aurore*, calculées en direct, quatre palettes chacune |
| **Cadrage** | remplir ou tout voir, zoom, déplacement au doigt, rotation, miroir |
| **Image** | luminosité, contraste, saturation |
| **Import** | galerie, fichiers, bouton « Partager » d'une autre application, lien direct |
| **Double appui** sur l'accueil | fond suivant, pause, ou rien |
| **Listes** | favoris et playlists, pour choisir les fonds que « suivant » fait défiler |
| **Tuiles rapides** | quatre boutons dans le volet d'Android : action, nom et icône au choix |
| **Batterie faible** | figer, ralentir ou ne rien changer, sous un seuil réglable |
| **Mises à jour** | depuis la page GitHub : automatiques, annoncées, ou jamais |
| **Apparence** | verre flouté, encre ou couleurs du fond, comme dans Sindry Launcher |

Le fond se met en pause dès qu'il n'est plus visible, et rend le décodeur vidéo aux autres
applications au bout de 8 secondes.

## Installer

1. Télécharge le fichier `.apk` depuis la page **Releases**, sur le téléphone.
2. Ouvre-le. Android demande une fois d'autoriser l'installation depuis cette source.
3. Dans l'application, choisis un fond, puis **Mettre en fond d'écran**. Android affiche son
   propre aperçu : c'est là qu'on choisit « Accueil » ou « Accueil et verrouillage ».

Ensuite, changer de fond dans l'application suffit : Android ne redemande rien.

### Selon le téléphone

- **Écran de verrouillage** : Android laisse chaque marque décider. Certaines, surtout avant
  Android 14, n'autorisent les fonds animés que sur l'accueil.
- **Double appui** : si le téléphone éteint l'écran au double appui (réglage courant chez
  Samsung), désactive ce geste dans les réglages de l'écran d'accueil.
- **Xiaomi, Oppo, Vivo, Huawei…** : si le fond redevient fixe tout seul, retire l'application
  des restrictions de batterie (*Paramètres > Applications > Sindry Wallpapers > Batterie*).

## Tuiles rapides

*Réglages > Tuiles rapides* : touche une tuile pour choisir son action, son nom et son icône,
puis **Ajouter**. Avant Android 13, c'est à la main : ouvre le volet, touche le crayon et glisse la
tuile. Au départ : fond suivant, fond économe, son du fond, et une quatrième désactivée.

Un appui long sur une tuile mène à l'écran qui lui correspond. Dans la liste d'Android, une tuile
pas encore ajoutée garde son nom d'origine, même si tu l'as changée.

## Mises à jour

*Réglages > Mises à jour* propose trois comportements :

- **Prévenir** (au départ) : une fois par jour, l'application regarde la dernière version publiée ici
  et l'annonce par une notification.
- **Automatique** : elle la télécharge, en Wi-Fi sauf si tu acceptes les données mobiles, puis
  l'installe quand l'écran est éteint, jamais pendant un import ou une découpe. Avant Android 12,
  Android demande toujours de confirmer.
- **Ne rien faire** : rien n'est demandé à GitHub, sauf avec « Vérifier maintenant ».

Android demande une fois d'autoriser l'application à installer ses mises à jour. Un fichier qui ne
vient pas de ce dépôt, qui a été modifié ou qui n'est pas signé avec la même clé est refusé.

Une mise à jour coupe le fond quelques secondes, puis Android le relance. Sur un téléphone très lent
(plus de 10 secondes), Android peut remettre son propre fond. L'application ne peut pas le reprendre
seule : une minute après la mise à jour, elle te le dit et ouvre la page pour le remettre.

## Sauvegarde

*Réglages > Sauvegarde* écrit les réglages, les favoris et les playlists dans un fichier, et les reprend.
Les vidéos, les images et le cadrage de chaque fond n'y sont pas. Un fond qui n'est pas sur le téléphone est
laissé de côté, et le fond en place ne change pas.

## Avec Sindry Core

Sindry Core est facultative : sans elle, rien ne change. Quand elle est installée et signée avec la même
clé, elle peut s'occuper des mises à jour, donner son style à l'interface (jamais au fond d'écran) et
sauvegarder les réglages. Les choix faits ici sont gardés et reviennent dès qu'elle ne s'en occupe plus.

## Limites connues

- Les fichiers importés sont **copiés** dans l'application : ils prennent de la place, mais le
  fond survit à la suppression de l'original.
- Le téléchargement par lien veut l'adresse **du fichier**. Une page YouTube, par exemple, n'en
  est pas une.
- Un WebP animé s'affiche comme une image fixe.
- Limiter les images par seconde allège l'affichage, pas le décodage de la vidéo. Pour
  économiser vraiment la batterie, une vidéo en 1080p à 30 images/s suffit.

## Prévu ensuite

- Changement automatique (au déverrouillage, toutes les X minutes, chaque jour)
- Un fond différent pour l'accueil et le verrouillage
- D'autres scènes

## Construire

Il faut un JDK 17 ou plus récent et le SDK Android (Android Studio l'installe).

```bash
./gradlew assembleDebug          # APK d'essai, dans app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # tests unitaires
./gradlew lintDebug              # analyse statique
./gradlew connectedDebugAndroidTest  # mises à jour et lien avec Sindry Core, sur un émulateur
```

### Publier une version

Android n'accepte une mise à jour que si elle est signée avec **la même clé** que la version
installée. Garde donc précieusement le fichier de clé et son mot de passe : perdus, ils obligent
chacun à désinstaller l'application.

- **Sur ta machine** : copie la clé à la racine et décris-la dans `keystore.properties` (ces deux
  fichiers sont ignorés par git), puis `./gradlew assembleRelease`.

  ```properties
  storeFile=release.jks
  storePassword=…
  keyAlias=…
  keyPassword=…
  ```

### Publier avec GitHub

Une seule fois : enregistre le secret `SIGNATURE_ZIP` (le fichier de la clé, en base64) dans
*Settings > Secrets and variables > Actions*. Un secret est chiffré et n'est montré à personne ; la clé,
elle, ne va jamais dans les fichiers du dépôt ni dans une version publiée.

Ensuite, à chaque version : onglet *Actions*, *Publier*, *Run workflow*. GitHub teste, signe, contrôle
et publie la version écrite dans `app/build.gradle.kts`, avec le texte de `nouveautes/<version>.md` s'il
existe. Il garde les 3 derniers correctifs, la dernière version de la mineure précédente et celle de la
majeure précédente. Une version déjà publiée n'est jamais remplacée.

## Le code

| Fichier | Rôle |
|---|---|
| `engine/LiveWallpaperService.kt` | le fond d'écran vu par Android : visibilité, gestes, batterie, couleurs |
| `engine/WallpaperRenderer.kt` | le fil de rendu OpenGL, commun au fond d'écran et à l'aperçu |
| `engine/VideoSource.kt`, `Sources.kt` | les sources : vidéo (Media3), GIF, image, scène |
| `engine/Compositor.kt`, `FrameMath.kt` | couleurs, vidéo HDR vers écran standard, cadrage |
| `res/raw/scene_*.frag` | les scènes, en GLSL |
| `data/` | bibliothèque (un fichier JSON), import, reconnaissance des formats |
| `tiles/` | les quatre tuiles du volet d'Android : ce qu'elles montrent, ce qu'elles font |
| `update/` | les mises à jour depuis GitHub, communes aux applications Sindry |
| `link/`, `CoreLink.kt`, `SharedLook.kt` | le lien avec Sindry Core ; `link/` est commun aux applications Sindry |
| `data/Backup.kt`, `Backups.kt` | la sauvegarde des réglages, des favoris et des playlists |
| `ui/SettingsPage.kt`, `SettingsTopics.kt`, `Finding.kt` | les réglages : la liste, les pages, la recherche |
| `ui/Studio.kt` | l'écran principal ; panneaux et pages à côté |
| `ui/Look.kt`, `Theme.kt`, `Controls.kt` | le style commun aux applications Sindry : couleurs, textes, boutons |
| `ui/Backdrop.kt` | le verre : une copie minuscule et floutée de l'aperçu, posée derrière les panneaux |

**Changer le nom** : `app_name` dans `res/values/strings.xml`. Garde l'identifiant
`io.github.burnout293.wallpapers` dans `app/build.gradle.kts` : pour Android, un autre
identifiant est une autre application.

**Ajouter une scène** : un shader dans `res/raw/`, son identifiant dans `Library.SCENES`, son
choix dans `SceneSource`, son titre et ses vignettes.

## Licence

[MIT](LICENSE). Composants tiers : [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
