# Pleur Bébé

Application Android gratuite, hors-ligne, qui écoute le micro, détecte les pleurs d'un bébé et propose une cause probable parmi :

- `hungry` — Faim
- `tired` — Fatigue
- `belly_pain` — Douleur / ventre
- `burping` — Rot
- `discomfort` — Inconfort
- `no_cry` — Pas de pleurs

**Avertissement médical :** aide indicative, ne remplace pas un avis médical. Si le bébé semble souffrir, a de la fièvre ou pleure de façon inhabituelle, consultez un professionnel de santé.

**Code source :** https://github.com/noelchristi/baby-cry-classifier

## Version 1.2 — IA locale et analyse en 6 secondes

- L'application utilise une **IA locale** qui capture **6 secondes** de son, agrège plusieurs fenêtres, puis affiche un résultat unique. L'écoute s'arrête ensuite.
- Les **conditions d'utilisation** doivent être lues et acceptées au premier lancement. Elles rappellent explicitement que l'application ne remplace pas un avis médical.
- Nouveau design éditorial : **ivoire, vert armée, doré, noir**, titres en serif, cartes sobres. Les notices rouges ont été retirées.
- Bouton **Soutenir et découvrir d'autres projets** : il ouvre une page externe (aucun audio transmis). La page de soutien est prête à accueillir plusieurs projets via `projects.json`.
- Version Android : `versionCode 4`, `versionName 1.2.0`.

## État du projet

| Élément | État |
|---|---|
| Notebook d'entraînement | `etape1_colab.ipynb` |
| Projet Android complet | oui |
| Modèle `.tflite` | inclus dans les assets : `baby_cry_classifier.tflite` (4,58 Mo) |
| Code d'inférence | MediaPipe `AudioClassifier` + `AudioRecord` |
| Service avant-plan micro | oui |
| Interface Compose Material 3 | oui |
| Tests unitaires | lissage temporel, mapping des seuils, fenêtrage |
| Aucune donnée audio persistée | oui |

Sans le fichier `baby_cry_classifier.tflite`, l'application compile et se lance, mais affiche un état d'erreur explicite au démarrage de l'écoute. Aucune prédiction factice n'est produite.

## 0. Chemin Windows sans accents (important)

AGP 9.5 sur Windows échoue sur les chemins contenant des caractères non-ASCII (`pleur_bébé`). Le projet validé est dans :

```text
C:\wamp64\www\pleur_bebe
```

Utilisez cette copie ASCII, ou renommez le dossier d'origine sans accent. Le build de validation, les tests unitaires et l'APK debug ont été produits dans cette copie.

## 1. Produire le modèle

1. Ouvrir `etape1_colab.ipynb` dans Google Colab.
2. Exécuter les cellules 1 à 16.
3. Télécharger `baby_cry_classifier.tflite` et le bundle.
4. Copier le modèle ici :

```text
app/src/main/assets/baby_cry_classifier.tflite
```

5. Remplacer si possible `app/src/main/assets/model_config.json` par celui du bundle : il contient les seuils calibrés (`cry_threshold`, `cause_threshold`), la température et la normalisation réellement utilisées à l'entraînement.

Le fichier `labels.txt` est fourni pour référence. Les labels sont aussi embarqués dans les métadonnées TFLite.

Script utilitaire Windows :

```powershell
.\scripts\install-model.ps1 -ModelPath "C:\chemin\baby_cry_classifier.tflite" -ConfigPath "C:\chemin\model_config.json"
```

## 2. Versions utilisées

- AGP 9.5.3, Gradle 9.6.0, JDK 17 minimum (JBR Android Studio utilisé)
- Kotlin 2.4.21, Compose BOM 2026.11.01, Material 3 1.5.0
- `compileSdk = 37` + `compileSdkMinor = 2` (Android 17.2), `targetSdk = 37`, `minSdk = 26`
- `versionCode = 4`, `versionName = 1.2.0`
- MediaPipe `com.google.mediapipe:tasks-audio:1.2.3`
- TensorFlow 2.21.0 / tf-keras 2.21.0 / MediaPipe Python 1.2.3 pour l'entraînement

AGP 9.5 utilise le support Kotlin intégré : le plugin `org.jetbrains.kotlin.android` n'est **pas** appliqué. Le plugin Compose `org.jetbrains.kotlin.plugin.compose` 2.4.21 aligne automatiquement KGP sur la version souhaitée.

## 3. Compiler et installer

Prérequis :

- Android Studio récent avec le SDK 37 et les Build Tools 36.0.0.
- JDK 17 (le JBR d'Android Studio convient).
- Un téléphone Android 8.0+ (API 26) avec micro.

Commandes :

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

Ou ouvrir le dossier dans Android Studio et lancer la configuration `app`.

Le build avertit si le modèle est absent, mais ne bloque pas la compilation. Ce comportement est volontaire pour permettre de lancer l'interface et de diagnostiquer l'absence du binaire.

### Build validé dans cet environnement

- `.\gradlew.bat :app:testDebugUnitTest` : **15 tests, 0 échec** (6 lissage, 4 mapping, 3 session, 2 fenêtrage).
- `.\gradlew.bat :app:assembleRelease` : **BUILD SUCCESSFUL**.
- APK release signé : `C:\wamp64\www\pleur_bebe\app\build\outputs\apk\release\app-release-signed.apk` (**157 Mo**, toutes ABI, non minifié), `versionCode 4`, `versionName 1.2.0`.
- Testé sur un émulateur **Android 17 / API 37** : conditions d'utilisation, accueil, progression d'analyse et états d'erreur. Le micro de l'émulateur a renvoyé une erreur de lecture ; le résultat final de la session de 6 s doit être vérifié sur un téléphone physique.
- Permissions vérifiées dans l'APK : `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`. Les permissions réseau ajoutées par des dépendances ont été retirées via `tools:node="remove"` : l'APK ne contient **ni INTERNET ni ACCESS_NETWORK_STATE**.
- Modèle final : quantification **dynamic**, **4,58 Mo**. Test : F1 macro 6 classes **0,314**, F1 macro 5 causes **0,221**, F1 détection des pleurs **0,909** (précision 0,902 / rappel 0,915). Seuils calibrés : cry **0,748**, cause **0,300**. Latence CPU VPS : **25,5 ms** de moyenne, 30,1 ms p95 par fenêtre.
- Hébergement : `https://ip-185-170-214-51-161347.vps.hosted-by-mvps.net/pleur-bebe/` — APK 157 Mo, SHA-256 `9db5f2340194e9338be6f8502ddc5234c99298de90ba58cf62f4bf327613abf6`.
- Page de soutien : `https://ip-185-170-214-51-161347.vps.hosted-by-mvps.net/pleur-bebe/soutenir/` — elle lit `projects.json` et peut afficher plusieurs projets. Conditions en ligne : `.../conditions/`.

La minification R8 est désactivée dans la variante release : MediaPipe utilise l'inspection de pile et JNI, et R8 provoquait `no caller found on the stack for: ...` à l'initialisation de `Graph`. L'APK reste signé avec une clé release dédiée ; cette clé est conservée localement dans `keystore/` (non versionnée).

## 4. Architecture

```text
app/src/main/java/com/pleurbebe/app/
├── MainActivity.kt
├── audio/
│   ├── AudioConfig.kt
│   ├── BabyCryClassifierHelper.kt   # MediaPipe AudioClassifier
│   ├── ModelConfig.kt               # modèle pur, testable JVM
│   ├── ModelConfigLoader.kt         # lecture de model_config.json
│   ├── OverlapWindowAssembler.kt    # fenêtres 0,975 s / hop 0,5 s
│   ├── PeakNormalizer.kt            # normalisation du pic à 0,95
│   ├── PredictionMapper.kt          # softmax -> cry + cause
│   └── TemporalSmoother.kt          # 2 fenêtres sur 3
├── data/
│   └── ListeningRepository.kt       # StateFlow + historique mémoire
├── model/
│   ├── Cause.kt
│   └── ListeningModels.kt
├── service/
│   └── ListeningService.kt          # foreground service microphone
├── ui/
│   ├── CauseUi.kt
│   ├── PleurBebeRoute.kt            # permissions + cycle de vie
│   ├── PleurBebeScreen.kt
│   ├── components/
│   │   ├── CauseCard.kt
│   │   ├── HistoryCard.kt
│   │   ├── InfoCards.kt
│   │   ├── InfoDialog.kt
│   │   ├── MedicalFooter.kt
│   │   ├── ScoresCard.kt
│   │   └── StatusCard.kt
│   └── theme/
│       ├── Color.kt
│       ├── Theme.kt
│       └── Type.kt
├── util/
│   ├── PermissionUtils.kt
│   └── TimeFormat.kt
└── viewmodel/
    └── MainViewModel.kt
```

Flux d'exécution :

1. L'utilisateur appuie sur **Démarrer**.
2. `MainViewModel.startListening()` vérifie la présence du modèle, puis démarre `ListeningService` en avant-plan.
3. Le service ouvre `AudioRecord` à 16 kHz mono PCM16, assemble des fenêtres de 15 600 échantillons avec un hop de 8 000, normalise le pic et appelle `BabyCryClassifierHelper`.
4. MediaPipe exécute le TFLite hors du thread principal.
5. `PredictionMapper` calcule `p(pleurs) = 1 - p(no_cry)` et renormalise la cause sur les 5 classes.
6. `TemporalSmoother` valide une détection sur 2 fenêtres parmi les 3 dernières.
7. `ListeningRepository` publie un `StateFlow` immuable, consommé par le `ViewModel` et Compose.
8. Le service s'arrête proprement depuis le bouton, la notification ou `onDestroy`.

## 5. Confidentialité

- Aucune permission `INTERNET`.
- Aucune permission de stockage.
- Aucun fichier audio créé.
- Les fenêtres audio vivent uniquement en mémoire et sont écrasées.
- L'historique ne contient que la cause, la confiance et l'horodatage, limité à 6 entrées, en mémoire.
- `android:allowBackup="false"`.
- `android:stopWithTask="true"` : le service s'arrête quand la tâche est retirée.
- La notification indique explicitement qu'aucune donnée audio n'est enregistrée.

## 6. Procédure de test sur appareil

### 6.1 Installation et permission micro

1. Installer l'APK debug.
2. Au premier lancement, appuyer sur **Démarrer l'écoute**.
3. Vérifier la demande de permission micro.
4. Refuser une première fois : la carte « Micro requis » doit apparaître, avec « Autoriser le micro ».
5. Refuser définitivement (deux refus ou « Ne plus demander ») : la carte « Micro bloqué » doit proposer « Ouvrir les paramètres ».
6. Autoriser le micro dans les paramètres, revenir : l'état doit passer à autorisé, et l'écoute doit pouvoir démarrer.
7. Sur Android 13+, vérifier la demande de notifications et l'avertissement si elles sont refusées.

### 6.2 Écoute et détection

1. Démarrer l'écoute. La notification « Pleur Bébé écoute » doit apparaître.
2. Vérifier que l'état affiche « Écoute en cours » puis « Calme » après environ 1,5 s (3 fenêtres).
3. Jouer un enregistrement de pleur depuis un autre téléphone, à 30–50 cm.
4. Vérifier que l'état passe à « Pleurs détectés », qu'une cause et une barre de confiance s'affichent, et que les scores récents sont cohérents.
5. Arrêter le son : après 2 fenêtres sur 3 sans pleurs, l'état doit revenir à « Calme ».
6. Vérifier l'historique : au maximum 6 détections, avec heure et confiance.
7. Tourner l'écran : l'état et l'historique doivent rester cohérents.
8. Tester le mode sombre et le mode clair.
9. Activer TalkBack : l'état doit être annoncé (live region), les boutons doivent avoir des libellés, les barres de confiance doivent être décrites.

### 6.3 Arrêt et cycle de vie

1. Appuyer sur **Arrêter l'écoute** : la notification disparaît, l'état revient à « Arrêté ».
2. Redémarrer puis appuyer sur l'action **Arrêter** de la notification : même comportement.
3. Mettre l'application en arrière-plan : le service continue et la notification reste visible.
4. Retirer la tâche de la liste récente : le service doit s'arrêter (`stopWithTask=true`).
5. Verrouiller l'écran pendant l'écoute : le service doit continuer (foreground service). Vérifier la consommation batterie.
6. Révoquer la permission micro dans les paramètres pendant l'écoute : l'application doit s'arrêter proprement avec l'erreur « Micro non autorisé », sans crash.

### 6.4 Micro occupé et erreurs

1. Lancer une autre application qui utilise le micro (enregistreur, appel).
2. Démarrer Pleur Bébé : l'état doit afficher « Micro indisponible » avec « Réessayer », sans crash.
3. Libérer le micro, appuyer sur « Réessayer » : l'écoute doit démarrer.
4. Supprimer temporairement le modèle des assets et reconstruire : l'application doit afficher « Modèle IA introuvable », sans crash.
5. Corrompre volontairement le modèle (fichier vide) : l'état doit afficher « Impossible de charger le modèle ».

### 6.5 Mode avion et absence de réseau

1. Activer le mode avion.
2. Démarrer l'écoute et vérifier que la détection fonctionne.
3. Vérifier qu'aucune requête réseau n'est effectuée (aucune permission INTERNET).
4. Vérifier qu'aucun fichier audio n'est créé dans le stockage de l'application.

### 6.6 Critères de réussite

- Modèle final < 10 Mo dans `app/src/main/assets/`.
- Latence d'inférence < 100 ms par fenêtre sur l'appareil cible (mesurer avec les logs debug `Inférence ... ms` ou Android Studio Profiler).
- Aucun crash sans permission micro.
- Aucune donnée audio persistée.
- Application fonctionnelle en mode avion.
- F1 macro et rappel par classe rapportés par le notebook de l'ÉTAPE 1 ; ne pas présenter ces métriques comme une validation clinique.

## 7. Tests unitaires

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Tests fournis :

- `TemporalSmootherTest` : 2/3, 1/3, majorité de cause, absence de majorité, reset.
- `PredictionMapperTest` : formule `p(pleurs)`, renormalisation de la cause, seuils, top-k.
- `OverlapWindowAssemblerTest` : fenêtres et chevauchement.

Ces tests sont des tests JVM purs et ne nécessitent ni téléphone ni modèle.

## 8. Dépannage

| Symptôme | Cause probable | Correction |
|---|---|---|
| `Modèle IA introuvable` | `.tflite` absent des assets | Copier le modèle, reconstruire |
| `Impossible de charger le modèle` | métadonnées manquantes, modèle corrompu, config incompatible | Réexporter depuis le notebook, vérifier `model_config.json` |
| `UnsatisfiedLinkError` MediaPipe | bibliothèques natives non extraites | Ajouter `packaging { jniLibs { useLegacyPackaging = true } }` et reconstruire |
| `Micro indisponible` | micro utilisé par une autre app | Fermer l'autre app, réessayer |
| Notification absente sur Android 13+ | `POST_NOTIFICATIONS` refusée | Autoriser les notifications ; l'écoute continue |
| `ForegroundServiceStartNotAllowedException` | démarrage depuis l'arrière-plan | Démarrer depuis l'activité visible |
| Build sans JDK 17 | mauvais JDK | Utiliser le JBR d'Android Studio ou un JDK 17 |
| Erreur SDK 37 | SDK non installé | Installer l'API 37 et Build Tools 36.0.0 |

## 9. Limites

- Donate-a-Cry est petit (457 fichiers) et auto-annoté ; les causes sont expérimentales.
- Les performances réelles dépendent du notebook de l'ÉTAPE 1 et du téléphone.
- Le modèle n'est pas un dispositif médical.
- Le seuil de cause et le lissage sont configurables dans `model_config.json`, mais doivent rester cohérents avec la calibration du notebook.
