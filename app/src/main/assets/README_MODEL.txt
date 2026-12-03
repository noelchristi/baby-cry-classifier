MODELE IA INCLUS
================

Ce dossier contient le modèle final :

    baby_cry_classifier.tflite   (4,58 Mo, quantification dynamic)
    model_config.json            (seuils, température, normalisation)
    labels.txt                   (ordre des 6 classes)

Le modèle a été entraîné avec etape1_colab.ipynb sur Donate-a-Cry
et des négatifs ESC-50. Il est exécuté localement par MediaPipe ;
aucun audio n'est envoyé sur Internet.

Pour remplacer le modèle par une nouvelle version :

1. Exécuter etape1_colab.ipynb.
2. Copier baby_cry_classifier.tflite dans ce dossier.
3. Copier model_config.json à côté.
4. Reconstruire l'application :

    .\gradlew.bat :app:assembleRelease

Vérifications :
- modèle < 10 Mo ;
- métadonnées AudioProperties 16 kHz / mono ;
- labels : hungry, tired, belly_pain, burping, discomfort, no_cry.
