package com.pdfcompressor;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Arranca la app cargando el JavaFX correcto para el SO/arquitectura actuales.
 * Los JARs de JavaFX viajan embebidos en {@code /embedded-javafx/&lt;plataforma&gt;/}.
 */
public final class Launcher {

    private static final String EMBEDDED_ROOT = "embedded-javafx/";
    private static final String CACHE_VERSION = "23.0.2";

    private Launcher() {
    }

    public static void main(String[] args) throws Exception {
        String platform = detectPlatform();
        Path javafxDir = materializeJavaFx(platform);
        URL[] classpath = buildClasspath(javafxDir);

        URLClassLoader loader = new URLClassLoader(classpath, ClassLoader.getPlatformClassLoader());
        Thread.currentThread().setContextClassLoader(loader);
        Class<?> applicationClass = loader.loadClass("javafx.application.Application");
        Class<?> appClass = loader.loadClass("com.pdfcompressor.PdfCompressorApp");
        Method launch = applicationClass.getMethod("launch", Class.class, String[].class);
        launch.invoke(null, appClass, args);
    }

    private static String detectPlatform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean arm = arch.contains("aarch64") || arch.contains("arm64");

        if (os.contains("win")) {
            return "win";
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return arm ? "mac-aarch64" : "mac";
        }
        if (os.contains("nux") || os.contains("linux")) {
            return arm ? "linux-aarch64" : "linux";
        }
        throw new IllegalStateException(
                "Sistema no soportado: os.name=" + os + ", os.arch=" + arch);
    }

    private static Path materializeJavaFx(String platform) throws IOException {
        Path cacheDir = Path.of(System.getProperty("user.home"), ".pdf-compressor", "javafx", CACHE_VERSION, platform);
        Files.createDirectories(cacheDir);

        ClassLoader cl = Launcher.class.getClassLoader();
        String prefix = EMBEDDED_ROOT + platform + "/";
        List<String> modules = List.of("javafx-base", "javafx-graphics", "javafx-controls");

        for (String module : modules) {
            String embeddedName = module + "-" + CACHE_VERSION + "-" + platform + ".jxjar";
            Path target = cacheDir.resolve(module + "-" + CACHE_VERSION + "-" + platform + ".jar");
            if (Files.isRegularFile(target) && Files.size(target) > 0) {
                continue;
            }
            String resource = prefix + embeddedName;
            try (InputStream in = cl.getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IOException(
                            "No se encontró JavaFX embebido para '" + platform + "': " + resource
                                    + ". Reconstruye el fat JAR con ./gradlew shadowJar");
                }
                Path temp = Files.createTempFile(cacheDir, "fx-", ".part");
                Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException ignored) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        return cacheDir;
    }

    private static URL[] buildClasspath(Path javafxDir) throws IOException {
        List<URL> urls = new ArrayList<>();
        try (Stream<Path> stream = Files.list(javafxDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".jar"))
                    .sorted()
                    .forEach(p -> {
                        try {
                            urls.add(p.toUri().toURL());
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    });
        }

        URL appLocation = Launcher.class.getProtectionDomain().getCodeSource().getLocation();
        urls.add(appLocation);
        return urls.toArray(URL[]::new);
    }
}
