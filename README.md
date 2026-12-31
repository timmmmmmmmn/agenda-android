# Agenda · Android-app

De agenda van [agenda.timvanbergen.nl](https://agenda.timvanbergen.nl) als Android-app.
Volledig native: Kotlin en Jetpack Compose, zonder WebView. De app praat rechtstreeks met
dezelfde server als de website.

- Planning, dag, week en maand; afspraken slepen, herhalen, delen en zoeken
- Tik in het rooster voor een nieuwe afspraak, of typ "Kapper morgen 14:30"
- Op tablets en breed scherm staan planning en agenda naast elkaar
- Widgets (lijst, en een pil met je volgende afspraak), herinneringen op de minuut en automatische updates
- Het app-icoon toont de datum van vandaag (uit te zetten bij Instellingen → Weergave)

## Downloaden

De nieuwste APK staat altijd bij **Releases** (Agenda.apk). Bij elke push naar
`main` bouwt GitHub Actions automatisch een nieuwe, ondertekende versie.

Op een Samsung: open de link naar `Agenda.apk` op je telefoon, sta "onbekende apps"
toe voor je browser of Mijn bestanden, en installeer. Nieuwe versies installeer
je gewoon over de oude heen.

## Ondertekening

De APK wordt ondertekend met een vaste sleutel (`agenda-release.jks`). Die staat
**niet** in deze repo, maar naast het project op de Mac en als geheime
instelling in GitHub (`AGENDA_KEYSTORE_BASE64`, `AGENDA_KEYSTORE_PASSWORD`,
`AGENDA_KEY_ALIAS`, `AGENDA_KEY_PASSWORD`). Kwijt = geen updates meer mogelijk,
dus bewaar een back-up.

## Lokaal bouwen

```sh
./gradlew assembleRelease   # gebruikt ../agenda-release.properties
./gradlew assembleDebug
```

Testen tegen een server op je eigen computer kan met een testversie:
`./gradlew assembleDebug -Pserver=http://localhost:8788` en `adb reverse tcp:8788 tcp:8788`.

## Vormgeving

De zwevende balk onderin komt uit Dartscheme (`ui/Balk.kt`): een doorschijnende pil met een
lens die naar het gekozen tabblad schuift. De uitklapmenu's zijn op Android 13+ van glas
(`glass/`); op oudere toestellen zijn het gewone menu's. De verlopen (`ui/Verloop.kt`) volgen de kleur van
de agenda en van de maand. Het lettertype is Google Sans Flex (OFL, zie `licenties/`).

De menu's zijn overgenomen uit
[expo-glass-custom-menu](https://github.com/rit3zh/expo-glass-custom-menu) (MIT, zie
`glass/LICENSE`), zonder Expo en React Native. Het lettertype Inter valt onder de OFL
(`assets/fonts/Inter-OFL.txt`).

## Icoon met de datum

`Dagicoon.kt` zet elke nacht één van 31 ingangen (`.Dag1` t/m `.Dag31` in het manifest) aan.
De iconen zelf maakt `iconen/maak.py` (vectoren, ook die van Notities).
