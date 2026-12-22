<p align="center"><img src="icone.png" width="96" alt="Icône d'Ensaia"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>Séparez n'importe quel morceau en pistes et répétez par-dessus.</b></p>
<p align="center">
<a href="../README.md">Português</a> ·
<a href="README.en.md">English</a> ·
<a href="README.es.md">Español</a> ·
<b>Français</b> ·
<a href="README.de.md">Deutsch</a> ·
<a href="README.it.md">Italiano</a> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.zh-CN.md">中文</a>
</p>

---

**Ensaia** (« répète » en portugais du Brésil) est une application pour musiciens, sur Android et Windows. Elle prend n'importe quel morceau et place chaque instrument sur sa propre piste : voix, batterie, basse, guitare, claviers. Coupez votre instrument et jouez par-dessus le reste, comme avec le groupe.

Tout tourne sur vos propres appareils. Pas d'abonnement, pas de compte, et votre musique n'est jamais envoyée sur des serveurs tiers.

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ Télécharger pour Windows et Android</b></a></p>

> **Version de test.** Ensaia est testé par un petit groupe de musiciens. Si quelque chose ne va pas, [dites-le ici](https://github.com/littlerogger/ensaia/issues/new/choose). L'application est en portugais, anglais et espagnol.

<p align="center"><img src="pc-player.jpg" alt="Lecteur Ensaia sous Windows avec 6 pistes séparées"></p>

## Points forts

- 🎚️ **7 pistes sur le PC :** voix principale, chœurs, batterie, basse, guitare, piano/claviers et autres. 4 pistes sur le téléphone, sans PC.
- 🎸 **Un mode pour votre instrument :** chant, batterie, basse, guitare ou claviers. Chaque morceau s'ouvre sans votre partie.
- 🥁 **Métronome intelligent :** il détecte le BPM et les temps du morceau lui-même et les marque, avec un décompte de 4 ou 8 temps.
- 🐢 **Tempo et tonalité indépendants :** ralentissez un solo sans changer la tonalité, ou changez la tonalité sans changer la vitesse.
- 🔁 **Boucle de passages** pour répéter la même partie autant de fois que nécessaire.
- 📋 **Setlists et mode scène :** préparez le répertoire du concert et jouez-le dans l'ordre, avec un plein écran pensé pour le live.
- 💾 **Chaque morceau garde vos réglages :** volumes, sourdines, métronome, tonalité, vitesse et boucle.
- 🔎 **Recherche sur YouTube Music**, y compris des albums entiers (un album devient une setlist).
- 🔄 **PC et téléphone synchronisés** par le Wi-Fi de la maison.
- 📤 **Export** en WAV, FLAC ou MP3, ou glissez une piste directement dans votre DAW.

## Application Windows

L'application PC ressemble à un studio : une piste par instrument avec sa forme d'onde en couleur, et une règle de mesures construite à partir des temps détectés.

**Lecteur façon DAW**
- Chaque piste a un volume, **M** (muet), **S** (solo), un **panoramique** et un vumètre.
- Cliquez sur la forme d'onde ou la règle pour y aller. Glissez sur la règle pour poser une boucle.
- La barre du bas contient lecture, morceau précédent et suivant, boucle, métronome, tonalité, vitesse et volume général.
- Choisissez la sortie audio dans les Réglages, avec un bouton **Tester** qui y joue un bip.

**Bibliothèque, recherche et file d'attente**

<p align="center"><img src="pc-biblioteca.jpg" alt="Bibliothèque d'Ensaia sous Windows"></p>

- **Bibliothèque** en liste, avec BPM, nombre de pistes, durée et filtre.
- **Recherche** de Morceaux, Albums ou Vidéos. Un clic télécharge et sépare le morceau.
- **Ajout de fichiers** depuis l'ordinateur : MP3, M4A, WAV, FLAC, OGG, MP4 et d'autres.
- **File d'attente** avec l'avancement de chaque séparation. Les morceaux sont séparés un par un, sur la carte graphique (NVIDIA, ou AMD/Intel en qualité Turbo) ou sur le processeur.

**Exporter**

<p align="center"><img src="pc-exportar.jpg" width="420" alt="Fenêtre d'export"></p>

- **Pistes séparées** (un fichier par piste, vous choisissez lesquelles) ou **Mix actuel** (un fichier avec ce que vous entendez).
- **WAV** et **FLAC** en 24 bits, **MP3** en 320 kbit/s. Si vous avez changé la tonalité ou la vitesse, vous pouvez l'appliquer au fichier.
- Glissez la poignée **⋮⋮** d'une piste pour la déposer directement dans Reaper, FL Studio, Ableton ou un dossier.

**Mode scène**

<p align="center"><img src="pc-palco.jpg" alt="Mode scène en plein écran"></p>

Un plein écran pour jouer en live, avec :
- le titre du morceau en grand ;
- le BPM (ajusté à la vitesse) et le temps restant ;
- une lumière qui clignote à chaque temps, plus forte sur le premier temps de la mesure, avec les chiffres du décompte ;
- toute la setlist sur le côté, avec le morceau en cours mis en évidence.

Les flèches changent de morceau et Échap quitte.

**Toujours à portée de main :** Ensaia démarre avec Windows, réduit en icône près de l'horloge. Fermer la fenêtre ne fait que la masquer : l'application continue de séparer des morceaux et de servir le téléphone. Pour la quitter vraiment, utilisez **Sair** (Quitter) sur l'icône.

**Raccourcis clavier**

| Touche | Action |
|---|---|
| Espace | Lecture / pause |
| ← / → | Reculer / avancer de 5 secondes |
| Début | Revenir au début |
| 1 à 7 | Couper la piste correspondante |
| M | Activer / désactiver le métronome |
| L | Boucle de 4 mesures / retirer la boucle |
| ↑ / ↓ | Volume général |
| Pg préc / Pg suiv | Morceau précédent / suivant de la setlist |
| P | Mode scène (Échap quitte) |
| Ctrl+E | Exporter |

## Application Android

<p align="center">
  <img src="celular-player.png" width="250" alt="Lecteur Ensaia sur le téléphone">
  <img src="celular-palco.png" width="250" alt="Mode scène sur le téléphone">
  <img src="celular-biblioteca.png" width="250" alt="Bibliothèque sur le téléphone">
</p>

- Table de mixage avec faders, vumètres, **M** et **S** par piste. Avec plus de 4 pistes, la table défile sur le côté.
- Métronome intelligent, décompte, vitesse, tonalité, boucle et export en WAV.
- Bibliothèque, setlists réorganisables par glisser-déposer, file d'attente et recherche sur YouTube Music.
- **Sépare sur le téléphone lui-même**, même sans PC à proximité. Compter quelques minutes par morceau, en 4 pistes.
- En portugais, anglais et espagnol, selon la langue du téléphone (modifiable dans les Réglages).

## Comment le PC et le téléphone communiquent

Avec les deux sur le même Wi-Fi et Ensaia ouvert sur le PC :

1. Le téléphone trouve le PC tout seul. La première fois, touchez **« Se connecter au PC »** en haut de la bibliothèque : le PC affiche une fenêtre avec un code à 4 chiffres, le même que sur le téléphone, et vous choisissez **Autoriser** ou **Refuser**. Seuls les téléphones autorisés se synchronisent, et vous pouvez en retirer un dans les Réglages.
2. Les morceaux du PC apparaissent sur le téléphone avec **« Sur l'ordinateur · touchez pour télécharger »**. Téléchargez seulement ceux que vous voulez. Dans une setlist, un bouton les télécharge tous, pratique avant un concert.
3. Les **setlists** et les **réglages de chaque morceau** restent identiques sur les deux. Si vous modifiez sur les deux appareils, la modification la plus récente l'emporte.
4. En mode **Ordinateur** (Réglages du téléphone), les morceaux ajoutés sur le téléphone vont dans la file du PC, qui les sépare en 7 pistes et les renvoie.

## Comment fonctionne la séparation

| Où | Modèles | Pistes |
|---|---|---|
| PC (GPU NVIDIA) | BS-Roformer sépare la voix → Mel-Roformer sépare voix principale et chœurs → HT-Demucs 6 sépare les instruments | 7, en FLAC 16 bits |
| Téléphone | HT-Demucs en ONNX, sur le processeur du téléphone | 4 |

Sur une RTX 3060, un morceau de 3 à 5 minutes prend 1 à 2 minutes. Le BPM et les temps sont détectés à partir des pistes elles-mêmes, surtout la batterie et la basse.

La qualité **Turbo** prend environ 12 secondes pour un morceau de 4 minutes, en 6 pistes et avec un peu plus de son qui déborde de l'une à l'autre. Sans carte NVIDIA, c'est le réglage par défaut : Ensaia essaie la carte graphique du PC (AMD, Intel ou autre, via DirectX 12) et l'utilise si elle est plus rapide ; sinon il utilise le processeur, en environ 3 minutes (mesuré sur un Ryzen 5 5600X). La prise en charge d'AMD et d'Intel est nouvelle et n'a pas encore été testée sur une de ces cartes.

## Installer

Téléchargez la dernière version sur la page [Releases](https://github.com/littlerogger/ensaia/releases/latest).

**Windows**

Il faut Windows 10 ou 11 en 64 bits et environ 6 Go libres. Une carte graphique NVIDIA est recommandée mais pas obligatoire : sans elle, la qualité Turbo prend environ 3 minutes par morceau sur un Ryzen 5 5600X.

1. Téléchargez `Ensaia-Setup-x.y.z.exe` et ouvrez-le.
2. Windows affichera sans doute l'avertissement bleu **« Windows a protégé votre ordinateur »**, car l'installateur n'a pas de signature numérique payante. Cliquez sur **Informations complémentaires** puis sur **Exécuter quand même**.
3. Ensaia s'installe uniquement pour votre utilisateur, sans demander de droits administrateur. Pour le désinstaller, passez par Paramètres > Applications de Windows.
4. Lors de la première séparation, l'application télécharge le moteur (Python et bibliothèques, environ 3 Go) et les modèles (1,6 Go). La progression s'affiche dans la file d'attente.

**Android**

Il faut Android 8 ou plus récent, avec un processeur 64 bits.

1. Sur le téléphone, téléchargez `Ensaia-Android-x.y.z.apk` et ouvrez le fichier.
2. Si Android le demande, autorisez le navigateur ou le gestionnaire de fichiers à **installer des applications inconnues**.
3. Pour mettre à jour, installez la nouvelle version par-dessus. Vos morceaux restent sur le téléphone.

**Mises à jour :** à l'ouverture, l'application vérifie sur GitHub s'il existe une nouvelle version et affiche un avis avec le lien de téléchargement.

## Compiler

Prérequis : JDK 21, Android SDK (API 36), [uv](https://github.com/astral-sh/uv) et [Inno Setup 6](https://jrsoftware.org/isinfo.php) pour l'installeur Windows, et Python 3.14 avec une carte NVIDIA pour travailler sur le moteur du PC.

| Dossier | Contenu |
|---|---|
| `android/` | Application Android (Kotlin, Jetpack Compose, ONNX Runtime) |
| `desktop/` | Application Windows (Kotlin, Compose for Desktop) et serveur de synchronisation |
| `engine/` | Moteur de séparation et convertisseur d'export (Python, PyTorch, audio-separator) |
| `cloud/` | Expérience en pause de séparation dans le cloud |

**Android**
1. Téléchargez le modèle HT-Demucs en ONNX (`htdemucs_fp16weights.onnx`, licence MIT) et enregistrez-le sous `android/app/src/main/assets/htdemucs.onnx`.
2. `cd android && ./gradlew assembleDebug`

**Moteur du PC :** l'application installée télécharge le moteur toute seule. Pour le développement, créez l'environnement avec les commandes en haut de [`engine/requirements.txt`](../engine/requirements.txt) dans `.tools/pyenv-sep` ; l'application lancée depuis le projet l'utilise, avec les modèles dans `.tools/sep-models`.

**Application Windows**
1. Placez `uv.exe` dans `.tools/uv/` et Inno Setup dans `.tools/innosetup/` (le JDK va dans `.tools/jdk-21.0.13+9`).
2. Lancez `desktop/Gerar instalador.ps1 -Version x.y.z`. Il génère l'application et l'installeur dans `desktop/build/installer/` ; avec `-Install`, il l'installe aussi sur ce PC.
3. Après avoir modifié des textes de l'application, lancez `python desktop/check-strings.py` pour vérifier que tout est traduit.

## Un problème ?

Ensaia est encore en test, chaque retour compte.

1. Dans l'application, ouvrez **Settings > About and support** et touchez **Copy support info**. Cela copie la version, l'appareil et les dernières erreurs de l'application, sans morceaux ni données personnelles.
2. Touchez **Report a problem** (ou ouvrez les [Issues](https://github.com/littlerogger/ensaia/issues/new/choose)), décrivez ce qui s'est passé et collez les infos. Il faut un compte GitHub gratuit ; sinon, envoyez le retour à la personne qui vous a partagé l'application.

Sur le PC, le journal des erreurs se trouve dans `%USERPROFILE%\Ensaia\ensaia.log`.

> L'interface n'existe pas en français : les noms des menus ci-dessus sont ceux de la version anglaise.

## Questions fréquentes

**Faut-il une carte graphique ?** Non. Avec une carte NVIDIA, le PC sépare un morceau en 1 à 2 minutes, ou environ 12 secondes en Turbo ; sans elle, Turbo prend environ 3 minutes sur le processeur. Le téléphone sépare tout seul, plus lentement et en 4 pistes.

**Ça marche avec une interface audio ?** Oui. Choisissez la sortie dans les Réglages. Ensaia utilise l'audio normal de Windows (pas l'ASIO).

**Peut-il séparer guitare rythmique et guitare solo ?** Pas encore. Il n'existe pas de modèle ouvert fiable pour cela, la guitare sort donc sur une seule piste.

**Ma musique part-elle sur un serveur ?** Non. La séparation se fait sur votre PC ou votre téléphone, et la synchronisation passe directement entre les deux par votre réseau.

## Remarques

- Ensaia est un outil de **travail musical**. Respectez les droits des morceaux et les conditions des services d'où ils viennent.
- Le serveur de synchronisation ne fonctionne que sur votre réseau local et **ne répond qu'aux téléphones que vous avez autorisés**. Les fichiers envoyés depuis le téléphone sont limités à 300 Mo.
- À l'ouverture, l'application demande à GitHub s'il existe une nouvelle version. Aucune de vos données n'est envoyée.

## Licence

[GPL-3.0](../LICENSE). Ensaia utilise notamment [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), [audio-separator](https://github.com/nomadkaraoke/python-audio-separator) (MIT), [Demucs](https://github.com/facebookresearch/demucs) (MIT), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [PyTorch](https://github.com/pytorch/pytorch) (BSD) et [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0), [IBM Plex Sans](https://github.com/IBM/plex) (OFL-1.1).
