package org.example.ui;

import org.example.game.Fighter;
import org.example.game.Tower;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

final class GameSprites {
    private static final Map<Tower.Type, BufferedImage> TOWERS = Map.of(
            Tower.Type.BASIC, load("tower.png"),
            Tower.Type.WATCH, load("watch-tower.png"));
    private static final Map<Fighter.Type, BufferedImage> FIGHTERS = Map.of(
            Fighter.Type.BASIC, load("fighter.png"),
            Fighter.Type.HEAVY, load("heavy-fighter.png"));

    private GameSprites() {
    }

    static BufferedImage tower(Tower.Type type) {
        return TOWERS.get(type);
    }

    static BufferedImage fighter(Fighter.Type type) {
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
