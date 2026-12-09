# Create: Train Couplings

Prototypical train couplers and buffers for [Create](https://github.com/Creators-of-Create/Create) 6 trains (Minecraft 1.20.1, Forge) – and they actually work: couple and uncouple trains in any direction by key, wrench or train schedule, just like real multiple units.

*Deutsch weiter unten.*

## Features
- **Couplers:** Scharfenberg, UIC screw coupling, SA-3, Digital Automatic Coupler (DAC), Shibata, Tomlinson, Albert (tram), close coupler
- **Side buffers:** round and square, flat or convex plate
- **Variants per right-click** (cap, contacts, hoses, lever, coupling bar, convex plate) and **5 height steps** with Create's wrench
- **Coupling** with **K** in the driver's seat – front–front, rear–rear and rear–front; only matching coupler types
- **Uncoupling** with **K** (look at the joint) or the **Coupling Wrench**
- **Train schedules:** wait conditions *Couple* (lead / follow) and *Uncouple* (keep first N units); every unit keeps its own schedule and name

See [docs/curseforge.md](docs/curseforge.md) for the full description.

## Requirements
- Minecraft 1.20.1, Forge 47+
- Create 6.0.x (tested with 6.0.8)

## Building
```
./gradlew build
```
The jar ends up in `build/libs/`. Java 17 is required (Gradle downloads it automatically if missing).

## Self-tests (development only)
The `src/debug` source set is not part of the jar. It contains automated tests that build real Create trains on a dev server:
```
./gradlew runServer                      # coupling in all directions, uncoupling, driving
./gradlew runServer -Pscenario=schedule  # couple at a station, run together, split, each unit continues
```
The log ends with `ALLE TESTS BESTANDEN` (all tests passed) or lists the failures.

## Project layout
| Path | Content |
|---|---|
| `src/main/java/.../block` | Coupler and buffer blocks (decoration, variants, height) |
| `src/main/java/.../coupling` | Coupling / uncoupling, turning trains, unit and schedule bookkeeping |
| `src/main/java/.../schedule` | Schedule conditions *Couple* and *Uncouple* |
| `src/main/java/.../network`, `client` | Key binding and client sync |
| `tools/gen_assets.py` | Generates block models, textures, blockstates, lang, recipes (`python3 tools/gen_assets.py .`, needs Pillow) |

## License
MIT, see [LICENSE](LICENSE). Uses Create's API (MIT). No code from Steam 'n' Rails.

---

## Deutsch

Vorbildnahe Zugkupplungen und Puffer für Create-6-Züge (Minecraft 1.20.1, Forge), die auch funktionieren: Züge in jeder Richtung per Taste, Kupplungsschlüssel oder Fahrplan kuppeln und trennen – wie echte Triebzüge.

- **Kuppeln:** Im Führerstand **K** drücken, wenn die Kupplungen (gleicher Typ) höchstens 3 Blöcke auseinander stehen.
- **Trennen:** Zur gekuppelten Stelle schauen und **K** drücken, oder mit dem Kupplungsschlüssel rechtsklicken.
- **Fahrplan:** Bedingungen *Kuppeln* (Führen/Mitfahren) und *Trennen* (vordere N Einheiten behalten). Jede Einheit behält ihren eigenen Fahrplan und Namen.
- **Höhe:** Mit dem Create-Schraubenschlüssel oben/unten anklicken (5 Stufen).

Bauen mit `./gradlew build`, Lizenz MIT.
