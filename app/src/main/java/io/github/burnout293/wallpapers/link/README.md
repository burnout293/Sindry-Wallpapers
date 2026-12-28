# Le lien avec Sindry Core

Le contrat est dans `docs/CONTRAT.md`. Ce dossier ne connaît pas l'appli où il se trouve. Pour le reprendre :

1. Copier le dossier et changer la ligne `package` de chaque fichier. Il lui faut AndroidX Core, rien d'autre.
2. Premier appel de `Application.onCreate` : `Crashes.watch(this, BuildConfig.VERSION_NAME)`.
3. Une classe `CoreLink : AppLink()` dit ce qui est en cours, l'état, et lit ou écrit les réglages. Elle est appelée
   hors du fil principal, parfois avant qu'un écran n'ait existé. `restore` vérifie tout avant de remplacer d'un coup.
4. Manifeste :

```xml
<queries><package android:name="io.github.burnout293.core" /></queries>
<!-- Ouvert à toutes, mais seules les applis signées avec la même clé ont une réponse. -->
<provider android:name=".CoreLink" android:authorities="${applicationId}.core" android:exported="true"
    tools:ignore="ExportedContentProvider" />
```

5. Mises à jour : `Hub.relays(context)` avant chaque recherche, annonce ou installation automatique, hors du fil principal.
   `Hub.relayed(context)` donne la dernière réponse tout de suite, pour les écrans.
6. Style : `Hub.looked(context)` pour le premier dessin, `Hub.look(context)` au démarrage et à chaque retour à l'écran, `Hub.watch(context)` pour suivre un changement.

Le message d'une erreur n'est jamais gardé : il peut contenir un nom de fichier ou une adresse.
