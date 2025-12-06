package io.github.rpost.temporal.devserver;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

public class TemporalCli {

    private static final System.Logger logger = System.getLogger(TemporalCli.class.getName());

    private static final Object LOCK = new Object();
    private static volatile Path temporalCliPath;

    public static Process run(String... args) throws IOException {
        synchronized (LOCK) {
            if (temporalCliPath == null) {
                temporalCliPath = prepareTemporalBinary();
            }
        }
        String[] cmdArray = new String[args.length + 1];
        cmdArray[0] = temporalCliPath.toString();
        System.arraycopy(args, 0, cmdArray, 1, args.length);
        return Runtime.getRuntime().exec(cmdArray);
    }

    static Path prepareTemporalBinary() {
        String packageName = TemporalCli.class.getPackageName();
        try {
            Path tempDirectory = Paths.get(System.getProperty("java.io.tmpdir"));
            Path lockFile = tempDirectory.resolve(packageName + ".lock");
            try (RandomAccessFile randomAccessFile = new RandomAccessFile(lockFile.toFile(), "rw");
                 FileChannel fileChannel = randomAccessFile.getChannel();
            ) {
                logger.log(System.Logger.Level.DEBUG, () -> "Trying to acquire lock on " + lockFile);
                try (FileLock lock = fileChannel.tryLock()) {
                    if (lock == null) {
                        throw new IllegalStateException("Failed to acquire lock on " + lockFile);
                    }
                    logger.log(System.Logger.Level.DEBUG, () -> "Acquired lock on " + lockFile);
                    Path temporalBinaryResourcePath = temporalBinaryResourcePath();
                    Path temporalDirectory = tempDirectory.resolve(packageName);
                    Path temporalCli = temporalDirectory.resolve(temporalBinaryResourcePath.getFileName());
                    Path readyMarker = temporalDirectory.resolve(".ready");
                    if (readyMarker.toFile().exists()) {
                        return temporalCli;
                    }
                    if (!Files.exists(temporalDirectory)) {
                        Files.createDirectory(temporalDirectory);
                    }
                    if (Files.exists(temporalCli)) {
                        Files.delete(temporalCli);
                    }
                    try (InputStream inputStream = TemporalCli.class.getResourceAsStream(temporalBinaryResourcePath.toString());
                         FileOutputStream outputStream = new FileOutputStream(temporalCli.toFile())) {
                        inputStream.transferTo(outputStream);
                        temporalCli.toFile().setExecutable(true);
                        readyMarker.toFile().createNewFile();
                    }
                    return temporalCli;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Path temporalBinaryResourcePath() {
        Properties properties = new Properties();
        try (InputStream inputStream = TemporalCli.class.getResourceAsStream("temporal-cli/version.properties")) {
            properties.load(inputStream);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String temporalCliVersion = properties.getProperty("temporalCliVersion");
        String binaryName = "temporal_" + temporalCliVersion;
        String osName = System.getProperty("os.name");
        if (osName.startsWith("Mac OS X")) {
            osName = "darwin";
        } else if (osName.startsWith("Windows")) {
            osName = "windows";
            binaryName += ".exe";
        } else if (osName.startsWith("Linux")) {
            osName = "linux";
        } else {
            throw new UnsupportedOperationException("Unsupported OS: " + osName);
        }
        String osArch = System.getProperty("os.arch"); // todo check arm
        return Paths.get("temporal-cli", osName, osArch, binaryName);
    }
}
