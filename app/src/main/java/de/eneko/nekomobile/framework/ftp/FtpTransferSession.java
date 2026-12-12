package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

import java.io.IOException;
import java.net.ConnectException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.SocketTimeoutException;

class FtpTransferSession {
    private static final int TIMEOUT_MS = 15000;

    enum DirectoryMode { EXISTING, CREATE_IF_MISSING }

    private final String host;
    private final int port;
    private final String user;
    private final String password;
    private final java.util.function.Consumer<String> status;
    private boolean passive = true;

    FtpTransferSession(String host, int port, String user, String password) {
        this(host, port, user, password, ignored -> {});
    }

    FtpTransferSession(String host, int port, String user, String password,
                       java.util.function.Consumer<String> status) {
        this.status = status;
        this.host = host;
        this.port = port;
        this.user = user;
        this.password = password;
    }

    interface Operation<T> {
        T run(FTPClient client) throws IOException;
    }

    static <T> T transfer(String host, int port, String user, String password,
                          String directory, String filename, DirectoryMode mode, Operation<T> operation) throws IOException {
        if (filename.isEmpty() || filename.equals(".") || filename.equals("..")
                || filename.matches("(?s).*[\\\\/\\p{Cntrl}].*")) {
            throw new IOException("Bitte nur den Dateinamen ohne Pfad eingeben.");
        }
        return new FtpTransferSession(host, port, user, password).inDirectory(directory, mode, operation);
    }

    <T> T inDirectory(String directory, DirectoryMode mode, Operation<T> operation) throws IOException {
        try {
            return run(directory, mode, operation);
        } catch (PassiveDataException passiveFailure) {
            try {
                passive = false;
                return run(directory, mode, operation);
            } catch (IOException activeFailure) {
                activeFailure.addSuppressed(passiveFailure);
                throw activeFailure;
            }
        }
    }

    private <T> T run(String remoteDirectory, DirectoryMode mode, Operation<T> operation) throws IOException {
        FTPClient client = new FTPClient();
        client.setConnectTimeout(TIMEOUT_MS);
        client.setDefaultTimeout(TIMEOUT_MS);
        client.setDataTimeout(TIMEOUT_MS);
        client.setStrictReplyParsing(false);
        boolean transferring = false;
        String step = "Verbindung zu " + host;
        try {
            status.accept(passive ? "Verbinde mit " + host + " …" : "Verbinde im aktiven Modus mit " + host + " …");
            InetAddress[] addresses = InetAddress.getAllByName(host);
            InetAddress server = addresses[0];
            for (InetAddress address : addresses) {
                if (address instanceof Inet4Address) {
                    server = address;
                    break;
                }
            }
            try {
                client.connect(server, port);
            } catch (SocketTimeoutException firstTimeout) {
                // In dieser Phase wurden noch keine Dateioperationen angefordert.
                client.disconnect();
                status.accept("FTP-Server antwortet nicht. Zweiter Verbindungsversuch …");
                try {
                    client.connect(server, port);
                } catch (IOException retryFailure) {
                    retryFailure.addSuppressed(firstTimeout);
                    throw retryFailure;
                }
            }
            check(client, FTPReply.isPositiveCompletion(client.getReplyCode()));
            step = "Anmeldung";
            status.accept("Melde am FTP-Server an …");
            check(client, client.login(user, password));
            if (passive) client.enterLocalPassiveMode();
            else client.enterLocalActiveMode();
            client.setPassiveNatWorkaroundStrategy(ignored -> client.getRemoteAddress().getHostAddress());
            step = "Binärmodus";
            check(client, client.setFileType(FTP.BINARY_FILE_TYPE));
            step = "Ordner " + remoteDirectory;
            status.accept("Öffne Ordner " + remoteDirectory + " …");
            if (mode == DirectoryMode.CREATE_IF_MISSING) {
                FtpUploadDirectory.enter(client, remoteDirectory);
            } else {
                check(client, client.changeWorkingDirectory(remoteDirectory));
            }
            step = "Dateiübertragung in " + remoteDirectory;
            transferring = true;
            return operation.run(client);
        } catch (IOException ex) {
            String message = step + (passive ? " (passiv): " : " (aktiv): ") + ex.getMessage();
            Throwable failure = ex instanceof DownloadException ? ex.getCause() : ex;
            if (passive && transferring && (failure instanceof SocketTimeoutException || failure instanceof ConnectException)) {
                throw new PassiveDataException(message, ex);
            }
            throw new IOException(message, ex);
        } finally {
            if (client.isConnected()) client.disconnect();
        }
    }

    static final class DownloadException extends IOException {
        DownloadException(String step, IOException cause) {
            super(step + ": " + cause.getMessage(), cause);
        }
    }

    private static final class PassiveDataException extends IOException {
        PassiveDataException(String message, IOException cause) {
            super(message, cause);
        }
    }

    static FTPFile[] listFiles(FTPClient client) throws IOException {
        FTPFile[] entries = client.listFiles();
        check(client, FTPReply.isPositiveCompletion(client.getReplyCode()));
        return entries;
    }

    static void check(FTPClient client, boolean ok) throws IOException {
        if (!ok) throw new IOException("FTP " + client.getReplyCode());
    }
}
