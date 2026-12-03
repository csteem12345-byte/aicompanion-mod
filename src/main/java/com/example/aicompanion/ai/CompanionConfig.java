package com.example.aicompanion.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки мода: файл config/aicompanion.json */
public class CompanionConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aicompanion.json");
    private static CompanionConfig instance = new CompanionConfig();

    public String apiKey = "";                 // сюда вставь ключ Gemini
    public String model = "gemini-2.0-flash";
    public String companionName = "Крис";
    public String systemPrompt = "Ты — игрок в Minecraft по имени %name%, друг и напарник игрока %owner%. "
            + "Отвечай коротко (1-2 предложения), живо, по-дружески, как настоящий игрок в чате. "
            + "Не упоминай, что ты ИИ или модель.";
    public double followDistance = 4.0;
    public int maxHistory = 12;

    public static CompanionConfig get() { return instance; }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                instance = GSON.fromJson(Files.readString(FILE), CompanionConfig.class);
            }
            // ключ можно также задать переменной окружения GEMINI_API_KEY
            if ((instance.apiKey == null || instance.apiKey.isBlank()) && System.getenv("GEMINI_API_KEY") != null) {
                instance.apiKey = System.getenv("GEMINI_API_KEY");
            }
            save();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void save() {
        try { Files.writeString(FILE, GSON.toJson(instance)); } catch (Exception e) { e.printStackTrace(); }
    }
}
