package app.turkcinema;

import static org.junit.Assert.*;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import org.junit.Test;

import java.io.File;

public class GuideTest {
    /** The picture is drawn once and packaged, so a new address must not leave the old code behind. */
    @Test public void packagedCodeOpensTheGuide() throws Exception {
        File file = new File("src/main/res/drawable-nodpi/help_qr.png");
        if (!file.isFile()) file = new File("app", file.getPath());
        // Android has no ImageIO to compile against, while the host JVM that runs this test does.
        Object image = Class.forName("javax.imageio.ImageIO").getMethod("read", File.class).invoke(null, file);
        Class<?> type = Class.forName("java.awt.image.BufferedImage");
        int width = (int) type.getMethod("getWidth").invoke(image);
        int height = (int) type.getMethod("getHeight").invoke(image);
        int[] pixels = (int[]) type.getMethod("getRGB", int.class, int.class, int.class, int.class,
                int[].class, int.class, int.class).invoke(image, 0, 0, width, height, null, 0, width);
        var bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)));
        assertEquals(Guide.HOME, new QRCodeReader().decode(bitmap).getText());
    }

    @Test public void opensInTheLanguageOfTheApp() {
        assertEquals(Guide.HOME + "ru/#guide", Guide.page("ru"));
        assertEquals(Guide.HOME + "en/#guide", Guide.page("en"));
        assertEquals("ivanshift.github.io/TurkCinema", Guide.address());
    }

    @Test public void staysInsideTheGuide() {
        assertTrue(Guide.contains(Guide.page("ru")));
        assertTrue(Guide.contains(Guide.HOME + "en/favorites/#lists-and-sorting"));
        for (String other : new String[]{null, "", "https://ivanshift.github.io/", "http://ivanshift.github.io/TurkCinema/",
                "https://ivanshift.github.io/TurkCinemaCopy/", "https://ivanshift.github.io.example/TurkCinema/",
                "https://github.com/IvanShift/TurkCinema/"}) assertFalse(String.valueOf(other), Guide.contains(other));
    }
}
