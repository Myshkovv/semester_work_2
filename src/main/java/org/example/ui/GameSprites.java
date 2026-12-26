package org.example.ui;

import org.example.game.enums.FighterType;
import org.example.game.enums.TowerType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

final class GameSprites {
    private static final Map<TowerType, BufferedImage> TOWERS = Map.of(
            TowerType.BASIC, load("tower.png"),
            TowerType.WATCH, load("watch-tower.png"));
    private static final Map<FighterType, BufferedImage> FIGHTERS = Map.of(
            FighterType.BASIC, load("fighter.png"),
            FighterType.HEAVY, load("heavy-fighter.png"));

    private GameSprites() {
    }

    static BufferedImage tower(TowerType type) {
        return TOWERS.get(type);
    }

    static BufferedImage fighter(FighterType type) {
        return FIGHTERS.get(type);
    }

    static BufferedImage load(String fileName) {
        String path = "/sprites/" + fileName;
        try (InputStream input = GameSprites.class.getResourceAsStream(path)) {
            if (input != null) {
                BufferedImage image = ImageIO.read(input);
                if (image != null) {
                    return image;
                }
            }
            throw new IllegalStateException("Не удалось загрузить спрайт " + path);
        } catch (IOException exception) {
            throw new IllegalStateException("Ошибка чтения спрайта " + path, exception);
        }
    }
}
