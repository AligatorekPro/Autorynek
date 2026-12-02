# AutoRynek 0.2 (Fabric 1.21.4, tylko klient)

Automatyczne kupowanie i wystawianie na rynku (/ah) na anarchia.gg.

## Budowanie przez GitHub
1. Zaloz repo i wrzuc WSZYSTKIE pliki z tego folderu (z folderem `.github`).
2. Actions -> **build** -> po zielonym ptaszku w Artifacts pobierz `autorynek`.
3. Wrzuc `autorynek-0.2.0.jar` (BEZ `-sources`) do `mods` razem z Fabric API.
4. Gdy build sie wywali: skopiuj linie z `error:` z czerwonego przebiegu i wyslij.

## Sterowanie
- **G** wlacza/wylacza bota, **Prawy Shift** (albo `/ar gui`) otwiera GUI, **F8** w oknie (rynek, Twoje oferty) = zrzut do `autorynek_dump.txt`.
- `/ar gui|on|off|status|stats|reset|reload|dump|log`

## GUI
- **Ogolne**: min. stan konta, podatek, sloty, odswiezanie, skan stron, webhook, auto-reconnect, HUD, zdejmowanie ofert.
- **Reguly**: lista kategorii (+ Nowa / Kopiuj / Usun). Dla kazdej: przedmioty, wymagane i zakazane enchanty, zakresy obrazen, kupno, sprzedaz.
  - Przedmioty: `*_boots`, `*_sword`, `minecraft:ender_pearl`
  - Zakresy obrazen: `0-15=50k; 30-44=500k; 45-60=20%` (liczba = max cena/szt., % = tanszy od rynku)
- **Statystyki**: zarobek, konto start/teraz, kupione/sprzedane, ile jeszcze moze wpasc, co sprzedaje sie najszybciej.

## Pierwszy test
1. `/ah` + **F8** -> `autorynek_dump.txt`; `/ar log`, kup i wystaw 1 rzecz recznie, `/ar log` -> `autorynek_chat.log`. Wyslij oba pliki.
2. Regula musi miec wlaczone "Regula wlaczona" - domyslnie wszystkie sa WYLACZONE, a ceny w przykladach sa wymyslone.
3. Zdejmowanie ofert: wejdz w okno swoich ofert, nacisnij F8, wpisz komende tego okna w GUI (Ogolne -> Komenda moich ofert).

## Bezpieczenstwo
- OFF = zero komend i klikniec, takze wystawiania.
- Wystawia tylko to, co sam kupil, i tylko gdy regula ma "Wystawiaj".
- Nie kupuje bez odczytanego stanu konta i gdy stan spadlby ponizej minimum.
- Zakup liczy sie dopiero, gdy przedmiot jest w ekwipunku.
- Auto-reconnect wlacza bota z powrotem tylko jesli byl wlaczony w chwili rozlaczenia (max 5 prob/h).
