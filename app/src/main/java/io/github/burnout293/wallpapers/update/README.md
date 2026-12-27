# Mises à jour depuis GitHub

Ce dossier ne connaît pas l'appli où il se trouve. Pour le reprendre ailleurs :

1. Copier le dossier et changer la ligne `package` de chaque fichier.
2. L'application implémente `UpdateHost`, construit `Updates` avec son `UpdateSetup` et appelle
   `updates.start()` dans `onCreate`.
3. Manifeste : les autorisations `INTERNET`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`,
   `REQUEST_INSTALL_PACKAGES` et `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, le service `UpdateWork`, le
   récepteur `UpdateReceiver`.
4. Les réglages affichent `updates.state` et appellent `choose`, `useMobile`, `checkNow` et `installNow`.
   Avant `installNow`, et quand *Automatique* est choisi, vérifier `updates.allowed`.

Il lui faut AndroidX Core et les coroutines de Kotlin, rien d'autre.
