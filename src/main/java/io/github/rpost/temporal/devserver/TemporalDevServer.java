package io.github.rpost.temporal.devserver;

import java.io.*;
import java.net.ServerSocket;
import java.util.concurrent.*;

public class TemporalDevServer implements AutoCloseable {

    private static final System.Logger log = System.getLogger(TemporalDevServer.class.getName());
    private static final System.Logger stdoutLog = System.getLogger(TemporalDevServer.class.getName() + ".stdout");
    private static final System.Logger stderrLog = System.getLogger(TemporalDevServer.class.getName() + ".stderr");

    private int port;
    private Process process;
    private Thread stdoutThread;
    private Thread stderrThread;

    public static TemporalDevServer startWithDefaultPort() {
        return start(7233);
    }

    public static TemporalDevServer startWithRandomPort() {
        return start(0);
    }

    public static TemporalDevServer start(int port) {
        if (port == 0) {
            port = getRandomFreePort();
        }
        TemporalDevServer temporalDevServer = new TemporalDevServer();
        temporalDevServer.port = port;
        log.log(System.Logger.Level.TRACE, "Starting Temporal Dev Server on port " + temporalDevServer.port);
        try {
            temporalDevServer.process = TemporalCli.run(
                    "server",
                    "start-dev",
                    "--headless",
                    "--port",
                    String.valueOf(temporalDevServer.port)
            );
            temporalDevServer.stdoutThread = Thread.ofVirtual()
                    .name(TemporalDevServer.class.getSimpleName() + "-stdout-reader")
                    .start(() -> redirectStreamToLogger(temporalDevServer.process::getInputStream, stdoutLog));
            temporalDevServer.stderrThread = Thread.ofVirtual()
                    .name(TemporalDevServer.class.getSimpleName() + "-stdout-reader")
                    .start(() -> redirectStreamToLogger(temporalDevServer.process::getInputStream, stderrLog));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        log.log(System.Logger.Level.DEBUG, "Temporal Dev Server started on port " + temporalDevServer.port);
        return temporalDevServer;
    }

    public void stop() {
        log.log(System.Logger.Level.TRACE, "Stopping Temporal Dev Server");
        process.destroy();
        try {
            process.onExit().get(5, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            throw new RuntimeException(e);
        } catch (TimeoutException e) {
            process.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        try {
            stdoutThread.join();
            stderrThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        log.log(System.Logger.Level.DEBUG, "Temporal Dev Server stopped");
    }

    @Override
    public void close() {
        stop();
    }

    public int getPort() {
        return port;
    }

    private static int getRandomFreePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void redirectStreamToLogger(Callable<InputStream> inputStreamSupplier, System.Logger streamLog) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStreamSupplier.call()))) {
            reader.lines().forEach(s -> streamLog.log(System.Logger.Level.DEBUG, () -> s));
        } catch (Exception e) {
            boolean isStreamClosed = e.getMessage() != null && e.getMessage().contains("Stream closed");
            if (!isStreamClosed) {
                log.log(System.Logger.Level.ERROR, "Error reading stderr", e);
            }
        }
    }

}
