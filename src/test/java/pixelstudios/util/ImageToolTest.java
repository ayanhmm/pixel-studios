package pixelstudios.util;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: the ImageIO way of reading and shrinking pictures, used where macOS's sips is missing. Run on every
 *  computer (the Mac too), so both ways are checked there. */
public final class ImageToolTest {
    private ImageToolTest() {}

    public static void run(Path tmp) throws IOException {
        Path dir = Files.createTempDirectory(tmp, "image-tool-");
        BufferedImage wide = new BufferedImage(400, 100, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 200; x++) for (int y = 0; y < 100; y++) wide.setRGB(x, y, 0xFFFF0000);   // left half red, right half see-through
        Path png = dir.resolve("wide.png");
        check(ImageIO.write(wide, "png", png.toFile()), "test picture written");

        int[] wh = ImageTool.size(png);
        eq(wh[0], 400);
        eq(wh[1], 100);

        // shrunk to 200 on its longest side, the same proportions, the see-through half kept in a PNG
        Path small = dir.resolve("small.png");
        check(ImageTool.write(ImageTool.shrink(ImageTool.read(png), true, 200), small, true), "PNG written");
        BufferedImage s = ImageIO.read(small.toFile());
        eq(s.getWidth(), 200);
        eq(s.getHeight(), 50);
        eq(s.getRGB(190, 25) >>> 24, 0);   // still see-through

        // a JPEG: never enlarged, see-through parts become white
        Path jpg = dir.resolve("same.jpg");
        check(ImageTool.write(ImageTool.shrink(ImageTool.read(png), false, 1000), jpg, false), "JPEG written");
        BufferedImage j = ImageIO.read(jpg.toFile());
        eq(j.getWidth(), 400);
        eq(j.getHeight(), 100);
        check((j.getRGB(390, 50) & 0xFFFFFF) > 0xF0F0F0, "white where it was see-through", Integer.toHexString(j.getRGB(390, 50)));

        // not a picture: nothing read, nothing measured
        Path text = Files.writeString(dir.resolve("note.png"), "not a picture");
        check(ImageTool.read(text) == null, "text read as a picture");
        eq(ImageTool.size(text)[0], 0);
    }
}
