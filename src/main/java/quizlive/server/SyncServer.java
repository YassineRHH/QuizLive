package quizlive.server;

import quizlive.common.Config;
import quizlive.common.SyncProtocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Serveur TCP multi-threads de synchronisation des joueurs.
 *
 * Chaque joueur garde une connexion TCP ouverte pendant toute la partie.
 * Elle sert à :
 *  - savoir qui est réellement présent (battement de cœur PING / PONG,
 *    détection des déconnexions par timeout) ;
 *  - gérer le lobby (joueurs prêts) ;
 *  - envoyer à tous le même compte à rebours et le chrono officiel (TICK),
 *    pour que tous les joueurs soient synchronisés sur l'horloge du serveur.
 */
public class SyncServer implements Runnable {

    /** Callback vers le moteur de jeu. */
    public interface Ecouteur {
        void joueurConnecte(String pseudo);
        void joueurDeconnecte(String pseudo);
        void joueurPret(String pseudo);
    }

    private final PlayerRegistry registre;
    private final Ecouteur ecouteur;
    private final List<Session> sessions = new CopyOnWriteArrayList<>();
    private ServerSocket serverSocket;
    private volatile boolean actif = true;

    public SyncServer(PlayerRegistry registre, Ecouteur ecouteur) {
        this.registre = registre;
        this.ecouteur = ecouteur;
    }

    @Override
    public void run() {
        try (ServerSocket ss = new ServerSocket(Config.SYNC_PORT)) {
            serverSocket = ss;
            Log.info("TCP", "Serveur de synchronisation en écoute sur le port " + Config.SYNC_PORT);
            while (actif) {
                Socket socket = ss.accept();
                Session s = new Session(socket);
                Thread t = new Thread(s, "tcp-" + socket.getPort());
                t.setDaemon(true);
                t.start();
            }
        } catch (IOException e) {
            if (actif) {
                Log.erreur("TCP", "serveur de synchronisation arrêté", e);
            }
        }
    }

    /** Envoie une ligne à tous les joueurs connectés. */
    public void diffuser(String ligne) {
        for (Session s : sessions) {
            s.envoyer(ligne);
        }
    }

    public void diffuserLobby() {
        diffuser(SyncProtocol.LOBBY + " " + registre.nbPrets() + " " + registre.nbConnectes());
    }

    public void arreter() {
        actif = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // fermeture
        }
    }

    /** Une session TCP = un joueur, traité dans son propre thread. */
    private final class Session implements Runnable {

        private final Socket socket;
        private PrintWriter out;
        private String pseudo;

        Session(Socket socket) {
            this.socket = socket;
        }

        synchronized void envoyer(String ligne) {
            if (out != null) {
                out.println(ligne);
            }
        }

        @Override
        public void run() {
            String adresse = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
            try (socket;
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter w = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {

                synchronized (this) {
                    out = w;
                }
                // Sans PING pendant TIMEOUT_MS, readLine() lève SocketTimeoutException
                socket.setSoTimeout(SyncProtocol.TIMEOUT_MS);

                // 1. Poignée de main : HELLO pseudo
                String ligne = in.readLine();
                if (ligne == null || !ligne.startsWith(SyncProtocol.HELLO + " ")) {
                    envoyer(SyncProtocol.ERROR + " Commande HELLO attendue");
                    return;
                }
                String p = ligne.substring(SyncProtocol.HELLO.length() + 1).trim();
                if (!registre.estInscrit(p)) {
                    envoyer(SyncProtocol.ERROR + " Pseudo non inscrit : passez d'abord par l'inscription RMI");
                    return;
                }
                if (registre.estConnecte(p)) {
                    envoyer(SyncProtocol.ERROR + " Ce joueur est déjà connecté");
                    return;
                }
                pseudo = p;
                registre.setConnecte(pseudo, true);
                sessions.add(this);
                envoyer(SyncProtocol.WELCOME + " " + pseudo);
                Log.info("TCP", pseudo + " connecté depuis " + adresse
                        + " (" + registre.nbConnectes() + " joueur(s) en ligne)");
                ecouteur.joueurConnecte(pseudo);
                diffuserLobby();

                // 2. Boucle de lecture des commandes du joueur
                while ((ligne = in.readLine()) != null) {
                    if (ligne.equals(SyncProtocol.PING)) {
                        envoyer(SyncProtocol.PONG);
                    } else if (ligne.equals(SyncProtocol.READY)) {
                        registre.setPret(pseudo);
                        Log.info("TCP", pseudo + " est prêt");
                        ecouteur.joueurPret(pseudo);
                        diffuserLobby();
                    } else if (ligne.equals(SyncProtocol.BYE)) {
                        break;
                    }
                }
            } catch (SocketTimeoutException e) {
                Log.info("TCP", (pseudo != null ? pseudo : adresse) + " ne répond plus (timeout)");
            } catch (IOException e) {
                Log.info("TCP", (pseudo != null ? pseudo : adresse) + " : connexion perdue");
            } finally {
                synchronized (this) {
                    out = null;
                }
                if (pseudo != null) {
                    sessions.remove(this);
                    registre.setConnecte(pseudo, false);
                    Log.info("TCP", pseudo + " déconnecté (" + registre.nbConnectes() + " joueur(s) en ligne)");
                    ecouteur.joueurDeconnecte(pseudo);
                    diffuserLobby();
                }
            }
        }
    }
}
