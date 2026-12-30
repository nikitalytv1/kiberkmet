package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;

public final class MapFonts {
    private MapFonts() {}

    public static BitmapFont create(int size) {
        for (String path : new String[]{"C:/Windows/Fonts/segoeui.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/System/Library/Fonts/Supplemental/Arial.ttf"}) {
            FileHandle file = Gdx.files.absolute(path);
            if (!file.exists()) continue;
            FreeTypeFontGenerator generator = new FreeTypeFontGenerator(file);
            try {
                FreeTypeFontGenerator.FreeTypeFontParameter params = new FreeTypeFontGenerator.FreeTypeFontParameter();
                // Večja tekstura ohrani tudi tanke poteze pod osnovnico.
                params.size = size * 2;
                params.padBottom = 2;
                params.padTop = 2;
                params.spaceY = 4;
                params.minFilter = Texture.TextureFilter.Linear;
                params.magFilter = Texture.TextureFilter.Linear;
                params.characters += "čšžćđČŠŽĆĐ°²";
                BitmapFont font = generator.generateFont(params);
                font.getData().setScale(0.5f);
                font.setUseIntegerPositions(false);
                return font;
            } finally { generator.dispose(); }
        }
        return new BitmapFont();
    }
}
