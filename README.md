# LecNote

Appli Android d'entraînement à la lecture musicale au piano (Kotlin, Jetpack Compose).

- **Lecture de notes** : clés de Sol, de Fa, d'Ut 3e, grande portée ; armures ; intervalles, accords, mélodies ;
  nombre fixe, contre la montre, progression guidée, révision des erreurs. Réponse sur un clavier affiché,
  un piano MIDI (USB/Bluetooth) ou au micro.
- **Rythme** : taper le rythme après le décompte, rythme et notes au clavier, dictée rythmique
  (rondes à doubles croches, silences, pointées, triolets).
- **Accords** : leçons, jouer un accord nommé, nommer un accord lu, reconnaître à l'oreille (4 niveaux).
- **Statistiques**, objectif quotidien et graphiques. Notation Do-Ré-Mi ou C-D-E.

Version navigateur : [lecnote-web](https://github.com/chaminaud/lecnote-web).

## Construire et installer

```
./gradlew testDebugUnitTest
./gradlew assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Le chemin du SDK Android se met dans `local.properties` (`sdk.dir=…`), non versionné.

Symboles musicaux : police Bravura (Steinberg), licence SIL OFL 1.1 (`app/src/main/assets/Bravura-OFL.txt`).
