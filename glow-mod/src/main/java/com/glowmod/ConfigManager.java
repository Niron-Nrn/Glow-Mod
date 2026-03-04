package com.glowmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ConfigManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // Haupt-Config (bleibt über alle Server gleich)
    private static final Path CONFIG_FILE = FabricLoader.getInstance()
        .getConfigDir().resolve("glowmod.json");

    // ── Serialisierbare Datenklasse ───────────────────────────────────────────
    private static class Config {
        boolean glowAll           = false;
        boolean nametagsEnabled   = false;
        boolean minimapEnabled    = false;
        Set<String> glowingPlayers  = new HashSet<>();
        Set<String> glowingBlocks   = new HashSet<>();
        String      globalColor     = "";
        Map<String, String> playerColors = new HashMap<>();

        // Master-Toggle Snapshot: gespeicherter Zustand vor dem Ausschalten
        boolean snapshot_glowAll        = false;
        boolean snapshot_nametagsEnabled = false;
        boolean snapshot_minimapEnabled  = false;
        Set<String> snapshot_glowingPlayers = new HashSet<>();
        Set<String> snapshot_glowingBlocks  = new HashSet<>();
        boolean masterOff = false; // war Master-Toggle zuletzt aus?
    }

    // ── Speichern ─────────────────────────────────────────────────────────────
    public static void save() {
        Config cfg = new Config();
        cfg.glowAll         = GlowMod.glowAll;
        cfg.nametagsEnabled = GlowMod.nametagsEnabled;
        cfg.minimapEnabled  = GlowMod.minimapEnabled;
        cfg.glowingPlayers  = new HashSet<>(GlowMod.glowingPlayers);
        cfg.glowingBlocks   = new HashSet<>(GlowMod.glowingBlocks);
        cfg.globalColor     = GlowMod.globalColor;
        cfg.playerColors    = new HashMap<>(GlowMod.playerColors);

        // Master-Toggle Snapshot mitspeichern
        cfg.snapshot_glowAll         = GlowMod.snapshot_glowAll;
        cfg.snapshot_nametagsEnabled = GlowMod.snapshot_nametagsEnabled;
        cfg.snapshot_minimapEnabled  = GlowMod.snapshot_minimapEnabled;
        cfg.snapshot_glowingPlayers  = new HashSet<>(GlowMod.snapshot_glowingPlayers);
        cfg.snapshot_glowingBlocks   = new HashSet<>(GlowMod.snapshot_glowingBlocks);
        cfg.masterOff                = GlowMod.masterOff;

        try (Writer w = new FileWriter(CONFIG_FILE.toFile())) {
            GSON.toJson(cfg, w);
        } catch (IOException e) {
            System.err.println("[GlowMod] Fehler beim Speichern: " + e.getMessage());
        }
    }

    // ── Laden ─────────────────────────────────────────────────────────────────
    public static void load() {
        if (!CONFIG_FILE.toFile().exists()) return;

        try (Reader r = new FileReader(CONFIG_FILE.toFile())) {
            Config cfg = GSON.fromJson(r, Config.class);
            if (cfg == null) return;

            GlowMod.glowAll         = cfg.glowAll;
            GlowMod.nametagsEnabled = cfg.nametagsEnabled;
            GlowMod.minimapEnabled  = cfg.minimapEnabled;
            if (cfg.glowingPlayers != null) GlowMod.glowingPlayers.addAll(cfg.glowingPlayers);
            if (cfg.glowingBlocks  != null) GlowMod.glowingBlocks.addAll(cfg.glowingBlocks);
            GlowMod.globalColor     = cfg.globalColor != null ? cfg.globalColor : "";
            if (cfg.playerColors   != null) GlowMod.playerColors.putAll(cfg.playerColors);

            // Snapshot laden
            GlowMod.snapshot_glowAll         = cfg.snapshot_glowAll;
            GlowMod.snapshot_nametagsEnabled = cfg.snapshot_nametagsEnabled;
            GlowMod.snapshot_minimapEnabled  = cfg.snapshot_minimapEnabled;
            if (cfg.snapshot_glowingPlayers != null) GlowMod.snapshot_glowingPlayers.addAll(cfg.snapshot_glowingPlayers);
            if (cfg.snapshot_glowingBlocks  != null) GlowMod.snapshot_glowingBlocks.addAll(cfg.snapshot_glowingBlocks);
            GlowMod.masterOff = cfg.masterOff;

        } catch (IOException e) {
            System.err.println("[GlowMod] Fehler beim Laden: " + e.getMessage());
        }
    }
}
