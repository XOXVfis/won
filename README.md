# AZ Drewno (Fabric 1.21.4)

Bot na anarchia.gg: sciana drzewa w zaznaczonym obszarze, zbiera drop, sadzi sadzonki, odklada drewno do skrzynki.

## Uzycie
1. Stan w jednym rogu farmy (na poziomie gdzie stoja sadzonki) -> klawisz **X**.
2. Stan w przeciwleglym rogu -> klawisz **Y**.
3. `/az gui` -> spojrz na skrzynke -> "Ustaw skrzynke".
4. **START** w GUI albo `/az start`. Zatrzymanie: **STOP** albo `/az stop`.
Dodatkowo: `/az pos1`, `/az pos2`, `/az chest`.
Klawisze zmienisz w Ustawienia -> Sterowanie -> "AZ Drewno".

Bot ma miec w ekwipunku: siekiere (opcjonalnie) i sadzonki. Zatrzymuje sie przy HP <= 3 serca, pelnej skrzynce lub braku drogi.
Ustawienia (odstep sadzonek `spacing`, wysokosc `treeHeight`) sa w `config/az-drewno.json`.

## Budowanie
Wymagane: JDK 21.
Najlatwiej: wygeneruj pusty projekt na https://fabricmc.net/develop/template (Minecraft 1.21.4),
podmien w nim `src/` i `fabric.mod.json` na te z tego folderu (usun przykladowa klase moda), potem:
    ./gradlew build
Gotowy plik: `build/libs/az-drewno-1.0.0.jar` -> do folderu `mods` razem z Fabric API.
(Ten folder ma tez swoje build.gradle; wtedy wystarczy `gradle wrapper --gradle-version 8.12` i `./gradlew build`.)
