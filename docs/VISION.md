# LH GO — Le Havre, en direct

> The one screen a Havrais opens every morning, and the first thing a
> visitor installs when the ship docks.

## The problem

Living in or visiting Le Havre today means juggling six apps and websites:
LiA for buses, a weather app, a tide app, the tourist office agenda, the
city website for services, Google Maps for everything else. None of them
talks about *Le Havre* — they talk about "a city".

## The idea

**LH GO is the live pulse of the city, in one glance.** Real data, refreshed
every hour (and transit in real time), wrapped in a voice that sounds like
someone from here.

It answers the questions people actually ask:

| Question | Answer in LH GO |
|---|---|
| *"Je prends le tram ou je marche ?"* | Live departures at the stops around you |
| *"On va à la plage ?"* | The **Indice Plage** — a 0–10 score with a verdict |
| *"Il y a quoi ce soir ?"* | Tonight's events, free ones first |
| *"C'est à quelle heure la marée haute ?"* | Next tides, plus the famous *tenue du plein* |
| *"Où je fais le plein le moins cher ?"* | Cheapest stations, updated every hour |
| *"Il y a des toilettes / un défibrillateur près d'ici ?"* | Nearest one, one tap to walk there |
| *"J'ai 6 heures avant le départ du bateau."* | **Mode Escale**: a timed plan for cruise passengers |

## The five tabs

1. **Maintenant** — the city pulse. Weather, sea, tides, sunset over the
   beach, air quality, tonight's events, network alerts, the Indice Plage.
2. **Bouger** — live LiA departures nearby, Voi bikes and scooters, fuel
   prices, EV chargers, car parks with capacity, ferries to Portsmouth.
3. **Sortir** — the full agenda (concerts, expos, festivals, shows,
   flea markets, nautical events) and the city's heritage trails through
   Perret's UNESCO-listed centre.
4. **Havrais** — community stories and photos (the original Firebase
   feature, kept and modernised).
5. **Pratique** — the nearest toilets, defibrillators, parks, playgrounds,
   recycling centres; emergency numbers; language switch.

## Signature features (the "buzz")

- **Indice Plage** — a daily, shareable 0–10 verdict combining feels-like
  temperature, wind, rain risk, UV, sea temperature, waves and daylight.
  *"7/10 — Galets, serviette, et coupe-vent quand même."*
- **Coucher de soleil sur la digue** — Le Havre's beach faces west; the app
  counts down to sunset and golden hour.
- **Mode Escale** — Le Havre receives hundreds of thousands of cruise
  passengers a year. Set your all-aboard time; get a plan that fits.
- **Live transit** — straight from LiA's GTFS-Realtime feed, not a timetable.

## Data — real, open, free

| Source | What | Refresh |
|---|---|---|
| LiA GTFS-RT (`opendata.transports-lia.fr`) | Live departures, alerts | Real time (app) / hourly (alerts) |
| LiA GTFS | Stops, lines, colours | Daily |
| Voi GBFS | Bikes & scooters available | Real time (app) |
| Brittany Ferries GTFS | Le Havre ↔ Portsmouth sailings | Daily |
| Open-Meteo (forecast, marine, air) | Weather, waves, sea temp, tides, AQI, pollen | Hourly |
| prix-carburants (data.economie.gouv.fr) | Fuel prices per station | Hourly |
| Le Havre Seine Métropole open data | Toilets, AEDs, parks, playgrounds, car parks, EV chargers, heritage trails, recycling | Daily |
| Office de Tourisme agenda | Events | Every 6 h |

All of it is published by a GitHub Actions pipeline to the `data` branch
of this repo, and served to the app through GitHub's CDN. No server to run,
no bill to pay.

## Design

- Jetpack Compose + Material 3, light and dark.
- Palette from the city: **Manche** blue (the sea), **Perret** concrete
  grey, **Escale** orange (container cranes and the lighthouse).
- French first, English for visitors.
- Glanceable: every card answers one question in one line, details on tap.
