# Mawqūtī — مَوْقُوتِي

Appli Android de prière : heures de salat, adhan, qibla et adhkar.
Sans publicité, sans traceur, sans service Google.

Le nom vient du verset 4:103 : *« la prière est, pour les croyants, une prescription à des temps déterminés (kitāban mawqūtā) »*.

https://github.com/user-attachments/assets/be0bd613-1bfc-4aa2-9e70-002db268d229

## Fonctions

- **Heures de prière** du jour, du lendemain et du mois entier, avec la date hégirienne (calendrier astronomique ou Umm al-Qura, ajustable).
  Méthodes de calcul courantes (UOIF, Ligue islamique mondiale, ISNA, Umm al-Qura…), ʿAṣr majorité ou ḥanafī, ajustements à la minute.
- **Alarmes** pour chaque prière : rien, notification, ou adhan en plein écran.
  Son de notification et d'adhan au choix (takbir de l'adhan, sonnerie du téléphone ou fichier personnel), volume suivant l'alarme, la sonnerie ou le multimédia.
- **Qibla** : boussole, carte du monde jusqu'à La Mecque, et plan du quartier pour s'orienter avec les rues.
- **Adhkar** du matin, du soir et de la nuit : lecteur page par page avec compteur de répétitions, traduction et bienfait de chaque dhikr.
  Notifications 20 min après Fajr, ʿAṣr et Maghrib, et rappel des jours blancs (désactivés par défaut).
- **Du'a aléatoire du jour** : une notification par jour, à une heure prise au hasard, avec des du'as du Coran (Rabbanā, Rabbī) et les siennes.
- **Widget** d'écran d'accueil, redimensionnable.
- **13 langues** : français, anglais, arabe, persan, ourdou, turc, indonésien, hindi, allemand, bosnien, vietnamien, bengali, swahili.
- Thème clair, sombre ou automatique (clair du Chourouq au Maghrib).
- Sauvegarde et import des réglages, y compris depuis un export d'al-azan.

## Vie privée

- La position sert uniquement au calcul des heures et de la qibla ; elle reste sur le téléphone, sauf pour le plan du quartier (ci-dessous).
  Elle vient du GPS, ou d'une recherche de ville dans une base hors ligne.
- Le seul accès réseau est le téléchargement, à la demande, du plan du quartier (OpenStreetMap, via l'API Overpass).
- Aucune statistique, aucun compte, aucune bibliothèque Google Play Services. Détails : `PRIVACY.md`.

Android 8.0 (API 26) ou plus récent.

## Compiler

Tout se compile dans Docker (image avec JDK 17, SDK Android 36 et Gradle 8.11), depuis ce dossier :

```
make apk        # APK de test, dans ../tmp/mawquti/mawquti.apk
make install    # installe cet APK sur le téléphone branché (adb)
make test       # tests unitaires
make release    # APK signé, dans ../release/mawquti/ (clé dans keystore/, hors dépôt)
make bundle     # AAB signé pour Google Play, au même endroit
```

Sans Docker : `cd app && ./gradlew assembleDebug` avec le SDK Android installé.

Textes et images des stores (F-Droid, Google Play) : `fastlane/metadata/android/`.

Le calcul des heures est une traduction en Kotlin d'adhan-extended et de la logique de réglages d'al-azan.
`make ref` produit des horaires de référence avec le code JavaScript d'origine, et `make test` vérifie qu'ils sont identiques à la milliseconde (303 cas sur 730 jours).

## Données générées

Certains fichiers Kotlin sont produits par les scripts de `tools/`, à relancer après modification des sources :

| Script | Produit |
|---|---|
| `tools/i18n/strings.py` | `res/values*/strings.xml` (textes de l'interface, 13 langues) |
| `tools/adhkar/gen.py` | `data/AdhkarText.kt` (adhkar, traductions dans `tools/adhkar/i18n/`) |
| `tools/quran/simple.py` | texte coranique en écriture courante, utilisé par les deux lignes suivantes |
| `tools/duas/extract.py`, `gen.py` | `data/DuaText.kt` (du'as du Coran) |
| `tools/adhkar/verses.py` | versets des adhkar dans `tools/adhkar/arabic.json` |
| `tools/geo/world.py`, `slim.py` | `assets/world.bin`, `assets/cities.txt` |

## Licence et crédits

Code sous licence **AGPL-3.0** (voir `LICENSE`).

- **al-azan** (AGPL-3.0) : logique de réglages, textes de l'interface traduits.
- **adhan-extended** / **adhan-js** (MIT) : algorithmes de calcul des heures de prière.
- **GeoNames** (CC-BY 4.0) : base des villes.
- **Natural Earth** (domaine public) : carte du monde.
- **OpenStreetMap** (ODbL) : plan du quartier, © les contributeurs d'OpenStreetMap.
- **Aaqib Azeez** : takbir de l'adhan (enregistrement dédié au domaine public, CC0).
- **Muṣḥaf de Médine** (Complexe du Roi Fahd) : texte coranique des du'as et des adhkar, converti en écriture courante par `tools/quran/simple.py`.
- Polices **Quicksand** et **Noto Naskh Arabic** (SIL Open Font License 1.1).

Les traductions des adhkar ont été rédigées pour l'appli à partir de l'anglais ; une relecture par des locuteurs natifs est la bienvenue.
