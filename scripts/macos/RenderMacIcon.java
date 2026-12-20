import com.formdev.flatlaf.extras.FlatSVGIcon;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Renders the shared vector artwork at each macOS icon resolution. */
public final class RenderMacIcon {
    public static void main(String[] args) throws Exception {
        FlatSVGIcon source = new FlatSVGIcon(new File(args[0]));
        if (!source.hasFound()) {
            throw new IllegalStateException("Cannot load the shared application icon");
        }
        Path output = Path.of(args[1]);
        for (int size : new int[]{16, 32, 128, 256, 512}) {
            for (int scale : new int[]{1, 2}) {
                int pixels = size * scale;
                BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
                var graphics = image.createGraphics();
                try {
                    source.derive(pixels, pixels).paintIcon(null, graphics, 0, 0);
                } finally {
                    graphics.dispose();
                }
                String name = "icon_" + size + "x" + size + (scale == 2 ? "@2x" : "") + ".png";
                ImageIO.write(image, "png", output.resolve(name).toFile());
            }
        }
    }
}
