# PDF Compressor

Desktop app to compress PDF files by recompressing embedded images according to a quality setting. Built with **Java 21**, **JavaFX**, **Gradle**, and **Apache PDFBox**.

## Requirements

To run the packaged app you only need:

- **Java 21** or newer (`java -version`)

To build from source you also need:

- **JDK 21+**
- **Gradle Wrapper** (included: `./gradlew` — no global Gradle install required)

## Build

```bash
./gradlew shadowJar
```

The fat JAR is written to:

```text
build/libs/pdf-compressor-1.0.0.jar
```

It embeds JavaFX for Windows, Linux, and macOS (x64 / ARM), so the same JAR can run on those platforms with Java 21+.

## Run

```bash
java -jar build/libs/pdf-compressor-1.0.0.jar
```

For development without packaging:

```bash
./gradlew run
```

## Usage

1. Paste the PDF path or click **Browse…**
2. Set the **Quality** slider (lower = smaller file, lower image quality)
3. Click **Compress PDF**
4. The result is saved next to the original as `name_compressed.pdf`

Use the language button (**Español** / **English**) to switch the UI. The app starts in English.
