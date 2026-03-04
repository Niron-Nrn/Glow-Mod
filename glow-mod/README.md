# GlowMod – Client-Side Fabric Mod

Gives specific players a glow (outline) effect **only for you** – nothing is sent to the server.

## Voraussetzungen
- Minecraft **1.21.1**
- Fabric Loader **≥ 0.16.5**
- Fabric API

## Befehle (im Chat eingeben)

| Befehl | Beschreibung |
|---|---|
| `/glow <Spielername>` | Glow ein-/ausschalten für diesen Spieler |
| `/glowlist` | Alle aktuell leuchtenden Spieler anzeigen |
| `/glowclear` | Glow bei allen Spielern entfernen |

> **Hinweis:** Diese Befehle werden **nicht** an den Server gesendet – sie sind rein clientseitig.

## Bauen

```bash
# Voraussetzung: Java 21 + Gradle installiert
./gradlew build
```

Die fertige `.jar` liegt dann unter:
```
build/libs/glow-mod-1.0.0.jar
```

## Installieren

1. Fabric Loader für 1.21.1 installieren
2. Fabric API `.jar` in den `mods/`-Ordner legen
3. `glow-mod-1.0.0.jar` in den `mods/`-Ordner legen
4. Minecraft starten

## Projektstruktur

```
src/main/java/com/glowmod/
├── GlowMod.java                          ← Hauptklasse, verarbeitet /glow Befehl
└── mixin/
    └── LivingEntityRendererMixin.java    ← Injiziert Glow-Effekt ins Rendering
```
